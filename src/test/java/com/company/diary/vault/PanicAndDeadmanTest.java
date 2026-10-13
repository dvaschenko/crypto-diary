package com.company.diary.vault;

import com.company.diary.doc.DocumentService;
import com.company.diary.doc.TagDoc;
import com.company.diary.security.DiaryOwnRowsRole;
import com.company.diary.security.DiaryUserRole;
import com.company.diary.test_support.DiaryTestUsers;
import io.jmix.core.security.SystemAuthenticator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.OffsetDateTime;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class PanicAndDeadmanTest {

    static final String USER = "panic-u";

    @Autowired
    VaultService vaultService;
    @Autowired
    DeadmanSwitch deadmanSwitch;
    @Autowired
    DocumentService documents;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    DiaryTestUsers users;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        users.create(USER, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
        as(() -> {
            vaultService.setup("real".toCharArray());
            TagDoc t = new TagDoc();
            t.setName("тайна");
            documents.save(t);
            return null;
        });
    }

    @AfterEach
    void tearDown() {
        as(() -> {
            vaultService.lock();
            return null;
        });
        String owner = "(select ID from USER_ where USERNAME = ?)";
        jdbc.update("delete from SEALED_DOCUMENT where OWNER_ID in " + owner, USER);
        jdbc.update("delete from USER_KEYS where USER_ID in " + owner, USER);
        users.removeAll(USER);
    }

    private <T> T as(Supplier<T> op) {
        return authenticator.withUser(USER, op::get);
    }

    private int docs() {
        return jdbc.queryForObject("select count(*) from SEALED_DOCUMENT d join USER_ u on u.ID = d.OWNER_ID "
                + "where u.USERNAME = ?", Integer.class, USER);
    }

    @Test
    void panicPasswordErasesAndOpensAnEmptyDiary() {
        as(() -> {
            vaultService.setPanicPassword("real".toCharArray(), "panic".toCharArray());
            assertThat(vaultService.hasPanicPassword()).isTrue();
            vaultService.lock();
            vaultService.unlock("panic".toCharArray());
            assertThat(vaultService.isUnlocked()).isTrue();
            assertThat(docs()).isZero();
            assertThat(vaultService.hasPanicPassword()).isFalse(); // the new diary has no panic password
            vaultService.lock();
            assertThatThrownBy(() -> vaultService.unlock("real".toCharArray()))
                    .isInstanceOf(WrongVaultPasswordException.class);
            vaultService.unlock("panic".toCharArray()); // it now opens the empty diary like a normal password
            assertThat(vaultService.isUnlocked()).isTrue();
            return null;
        });
    }

    @Test
    void panicPasswordNeedsTheRealOneAndMustDiffer() {
        as(() -> {
            assertThatThrownBy(() -> vaultService.setPanicPassword("wrong".toCharArray(), "panic".toCharArray()))
                    .isInstanceOf(WrongVaultPasswordException.class);
            assertThatThrownBy(() -> vaultService.setPanicPassword("real".toCharArray(), "real".toCharArray()))
                    .isInstanceOf(IllegalArgumentException.class);
            vaultService.lock();
            assertThatThrownBy(() -> vaultService.unlock("other".toCharArray()))
                    .isInstanceOf(WrongVaultPasswordException.class);
            assertThat(docs()).isEqualTo(1);
            return null;
        });
    }

    @Test
    void deadmanSwitchErasesAfterTheSetDaysWithoutLogin() {
        as(() -> {
            vaultService.setDeadmanDays(7, "real".toCharArray());
            vaultService.markSeen();
            return null;
        });
        deadmanSwitch.check();
        assertThat(docs()).isEqualTo(1);
        jdbc.update("update USER_KEYS set LAST_SEEN = ? where USER_ID = (select ID from USER_ where USERNAME = ?)",
                OffsetDateTime.now().minusDays(6), USER);
        assertThat(as(() -> vaultService.deadmanDaysLeft())).hasValue(1L);
        jdbc.update("update USER_KEYS set LAST_SEEN = ? where USER_ID = (select ID from USER_ where USERNAME = ?)",
                OffsetDateTime.now().minusDays(8), USER);
        deadmanSwitch.check();
        assertThat(docs()).isZero();
        assertThat(as(() -> vaultService.hasVault())).isFalse();
    }

    @Test
    void deadmanSwitchOffByDefault() {
        jdbc.update("update USER_KEYS set LAST_SEEN = ? where USER_ID = (select ID from USER_ where USERNAME = ?)",
                OffsetDateTime.now().minusDays(400), USER);
        deadmanSwitch.check();
        assertThat(docs()).isEqualTo(1);
    }

    @Test
    void disarmingNeedsTheSecretPasswordAndTheSecretCannotBecomeThePanic() {
        as(() -> {
            vaultService.setPanicPassword("real".toCharArray(), "panic".toCharArray());
            assertThatThrownBy(() -> vaultService.removePanicPassword("guess".toCharArray()))
                    .isInstanceOf(WrongVaultPasswordException.class);
            assertThatThrownBy(() -> vaultService.setDeadmanDays(null, "guess".toCharArray()))
                    .isInstanceOf(WrongVaultPasswordException.class);
            assertThat(vaultService.hasPanicPassword()).isTrue();
            assertThatThrownBy(() -> vaultService.changePassword("real".toCharArray(), "panic".toCharArray()))
                    .isInstanceOf(IllegalArgumentException.class);
            vaultService.removePanicPassword("real".toCharArray());
            assertThat(vaultService.hasPanicPassword()).isFalse();
            return null;
        });
    }

    @Test
    void panicWorksDuringThePauseAfterWrongAttempts() {
        as(() -> {
            vaultService.setPanicPassword("real".toCharArray(), "panic".toCharArray());
            vaultService.lock();
            for (int i = 0; i < 5; i++) {
                assertThatThrownBy(() -> vaultService.unlock("wrong".toCharArray()))
                        .isInstanceOf(WrongVaultPasswordException.class);
            }
            assertThatThrownBy(() -> vaultService.unlock("real".toCharArray()))
                    .isInstanceOf(VaultThrottledException.class);
            vaultService.unlock("panic".toCharArray());
            assertThat(vaultService.isUnlocked()).isTrue();
            assertThat(docs()).isZero();
            return null;
        });
    }

    @Test
    void replacedPublicKeyIsDetectedAndRestoredAtOpen() {
        as(() -> {
            byte[] real = vaultService.publicKey();
            vaultService.lock();
            jdbc.update("update USER_KEYS set PUBLIC_KEY = ? where USER_ID = (select ID from USER_ where USERNAME = ?)",
                    new byte[32], USER);
            vaultService.unlock("real".toCharArray());
            assertThat(vaultService.takeKeyAlarm()).isTrue();
            assertThat(vaultService.takeKeyAlarm()).isFalse();
            assertThat(jdbc.queryForObject("select PUBLIC_KEY from USER_KEYS where USER_ID = "
                    + "(select ID from USER_ where USERNAME = ?)", byte[].class, USER)).isEqualTo(real);
            return null;
        });
    }
}
