package com.company.diary.listener;

import com.company.diary.crypto.CryptoException;
import com.company.diary.entity.EmotionTag;
import com.company.diary.entity.MoodCheckIn;
import com.company.diary.entity.User;
import com.company.diary.mood.MoodInvalidException;
import com.company.diary.test_support.DiaryTestUsers;
import com.company.diary.vault.VaultLockedException;
import com.company.diary.vault.VaultService;
import io.jmix.core.UnconstrainedDataManager;
import io.jmix.core.security.SystemAuthenticator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class MoodListenerTest {

    static final String PREFIX = "mood-listen-";

    @Autowired
    UnconstrainedDataManager dataManager;
    @Autowired
    VaultService vaultService;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    DiaryTestUsers users;
    @Autowired
    JdbcTemplate jdbc;

    String username;
    User user;

    @BeforeEach
    void setUp() {
        username = PREFIX + System.nanoTime();
        user = users.create(username, "diary-user", "diary-own-rows");
        as(() -> {
            vaultService.setup("pw".toCharArray());
            vaultService.lock();
            return null;
        });
    }

    @AfterEach
    void tearDown() {
        as(() -> {
            vaultService.lock();
            return null;
        });
        String owners = "(select ID from USER_ where USERNAME like ?)";
        jdbc.update("delete from MOOD_CHECK_IN where OWNER_ID in " + owners, PREFIX + "%");
        jdbc.update("delete from EMOTION_TAG where OWNER_ID in " + owners, PREFIX + "%");
        jdbc.update("delete from USER_VAULT where USER_ID in " + owners, PREFIX + "%");
        users.removeAll(PREFIX);
    }

    private <T> T as(SystemAuthenticator.AuthenticatedOperation<T> op) {
        return authenticator.withUser(username, op);
    }

    private void run(Runnable r) {
        as(() -> {
            r.run();
            return null;
        });
    }

    private MoodCheckIn newCheckIn(int score) {
        MoodCheckIn c = dataManager.create(MoodCheckIn.class);
        c.setAt(OffsetDateTime.now());
        c.setScore(score);
        return c;
    }

    private MoodCheckIn lockedCheckIn(String text) {
        MoodCheckIn c = newCheckIn(3);
        c.getNote().setLocked(true);
        c.getNote().setPlain(text);
        return c;
    }

    @Test
    void lockedNoteStoredAsCiphertextOnly() {
        run(() -> {
            vaultService.unlock("pw".toCharArray());
            MoodCheckIn c = lockedCheckIn("секрет настроения");
            dataManager.save(c);
            Map<String, Object> row = jdbc.queryForMap(
                    "select NOTE_PLAIN, NOTE_CIPHER, OWNER_ID from MOOD_CHECK_IN where ID = ?", c.getId());
            assertThat(row.get("NOTE_PLAIN")).isNull();
            assertThat(new String((byte[]) row.get("NOTE_CIPHER"), StandardCharsets.UTF_8)).doesNotContain("секрет");
            assertThat(row.get("OWNER_ID")).isEqualTo(user.getId());
            MoodCheckIn loaded = dataManager.load(MoodCheckIn.class).id(c.getId()).one();
            assertThat(vaultService.reveal(loaded.getNote(), vaultService.moodAad(loaded)))
                    .isEqualTo("секрет настроения");
        });
    }

    @Test
    void lockedNoteWithClosedVaultRejected() {
        run(() -> {
            MoodCheckIn c = lockedCheckIn("x");
            assertThatThrownBy(() -> dataManager.save(c)).isInstanceOf(VaultLockedException.class);
            assertThat(jdbc.queryForObject("select count(*) from MOOD_CHECK_IN where ID = ?", Integer.class,
                    c.getId())).isZero();
        });
    }

    @Test
    void noteCiphertextMovedToAnotherCheckInDoesNotDecrypt() {
        run(() -> {
            vaultService.unlock("pw".toCharArray());
            MoodCheckIn a = lockedCheckIn("моё");
            MoodCheckIn b = lockedCheckIn("другое");
            dataManager.save(a, b);
            jdbc.update("""
                    update MOOD_CHECK_IN set NOTE_CIPHER = (select NOTE_CIPHER from MOOD_CHECK_IN where ID = ?),
                    NOTE_NONCE = (select NOTE_NONCE from MOOD_CHECK_IN where ID = ?) where ID = ?""",
                    a.getId(), a.getId(), b.getId());
            MoodCheckIn moved = dataManager.load(MoodCheckIn.class).id(b.getId()).one();
            assertThatThrownBy(() -> vaultService.reveal(moved.getNote(), vaultService.moodAad(moved)))
                    .isInstanceOf(CryptoException.class);
        });
    }

    @Test
    void scoreOutsideOneToFiveRejected() {
        run(() -> {
            assertThatThrownBy(() -> dataManager.save(newCheckIn(0))).isInstanceOf(MoodInvalidException.class);
            assertThatThrownBy(() -> dataManager.save(newCheckIn(6))).isInstanceOf(MoodInvalidException.class);
        });
    }

    @Test
    void blankOrLongTagNameRejected() {
        run(() -> {
            EmotionTag blank = dataManager.create(EmotionTag.class);
            blank.setName("   ");
            assertThatThrownBy(() -> dataManager.save(blank)).isInstanceOf(MoodInvalidException.class);
            EmotionTag tooLong = dataManager.create(EmotionTag.class);
            tooLong.setName("x".repeat(65));
            assertThatThrownBy(() -> dataManager.save(tooLong)).isInstanceOf(MoodInvalidException.class);
            EmotionTag ok = dataManager.create(EmotionTag.class);
            ok.setName("  Скука ");
            dataManager.save(ok);
            assertThat(jdbc.queryForMap("select NAME, OWNER_ID from EMOTION_TAG where ID = ?", ok.getId()))
                    .containsEntry("NAME", "Скука").containsEntry("OWNER_ID", user.getId());
        });
    }

    @Test
    void ownerCannotChange() {
        User admin = dataManager.load(User.class).query("e.username = 'admin'").one();
        run(() -> {
            MoodCheckIn c = dataManager.save(newCheckIn(3));
            c.setOwner(admin);
            assertThatThrownBy(() -> dataManager.save(c)).isInstanceOf(RuntimeException.class);
            assertThat(jdbc.queryForObject("select OWNER_ID from MOOD_CHECK_IN where ID = ?", UUID.class, c.getId()))
                    .isEqualTo(user.getId());
        });
    }

    @Test
    void resetMarksMoodNotesLost() {
        run(() -> {
            vaultService.unlock("pw".toCharArray());
            MoodCheckIn locked = lockedCheckIn("закрыто");
            locked.setScore(2);
            MoodCheckIn open = newCheckIn(4);
            open.getNote().setPlain("открыто");
            dataManager.save(locked, open);
            vaultService.reset();
            assertThat(jdbc.queryForMap("select NOTE_LOST, NOTE_CIPHER, SCORE from MOOD_CHECK_IN where ID = ?",
                    locked.getId()))
                    .containsEntry("NOTE_LOST", true).containsEntry("NOTE_CIPHER", null).containsEntry("SCORE", 2);
            assertThat(jdbc.queryForObject("select NOTE_PLAIN from MOOD_CHECK_IN where ID = ?", String.class,
                    open.getId())).isEqualTo("открыто");
        });
    }
}
