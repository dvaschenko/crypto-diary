package com.company.diary.vault;

import com.company.diary.crypto.CryptoService;
import com.company.diary.entity.UserKeys;
import com.company.diary.test_support.DiaryTestUsers;
import io.jmix.core.UnconstrainedDataManager;
import io.jmix.core.security.SystemAuthenticator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class VaultServiceTest {

    static final String PREFIX = "vault-test-";

    @Autowired
    VaultService vaultService;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    DiaryTestUsers users;
    @Autowired
    CryptoService crypto;
    @Autowired
    UnconstrainedDataManager dataManager;

    String username;

    @BeforeEach
    void setUp() {
        username = PREFIX + System.nanoTime();
        users.create(username, "diary-user", "diary-own-rows");
    }

    @AfterEach
    void tearDown() {
        authenticator.withUser(username, () -> {
            vaultService.lock();
            return null;
        });
        authenticator.runWithSystem(() -> dataManager.load(UserKeys.class)
                .query("e.user.username like ?1", PREFIX + "%").list()
                .forEach(dataManager::remove));
        users.removeAll(PREFIX);
    }

    private <T> T as(SystemAuthenticator.AuthenticatedOperation<T> op) {
        return authenticator.withUser(username, op);
    }

    @Test
    void setupThenUnlockWithSamePassword() {
        as(() -> {
            assertThat(vaultService.hasVault()).isFalse();
            vaultService.setup("пароль".toCharArray());
            assertThat(vaultService.isUnlocked()).isTrue();

            byte[] privateKey = vaultService.privateKey();
            assertThat(crypto.publicKeyOf(privateKey)).isEqualTo(vaultService.publicKey());
            vaultService.lock();
            assertThat(vaultService.isUnlocked()).isFalse();

            vaultService.unlock("пароль".toCharArray());
            assertThat(vaultService.privateKey()).isEqualTo(privateKey);
            return null;
        });
    }

    @Test
    void cyrillicPasswordRoundTrip() {
        as(() -> {
            vaultService.setup("Ёлка-ёжик №1".toCharArray());
            vaultService.lock();
            vaultService.unlock("Ёлка-ёжик №1".toCharArray());
            assertThat(vaultService.isUnlocked()).isTrue();
            return null;
        });
    }

    @Test
    void unicodeNormalizationDoesNotChangeKey() {
        as(() -> {
            String nfc = java.text.Normalizer.normalize("мой ёжик", java.text.Normalizer.Form.NFC);
            String nfd = java.text.Normalizer.normalize("мой ёжик", java.text.Normalizer.Form.NFD);
            assertThat(nfc).isNotEqualTo(nfd);
            vaultService.setup(nfc.toCharArray());
            vaultService.lock();
            vaultService.unlock(nfd.toCharArray());
            assertThat(vaultService.isUnlocked()).isTrue();
            return null;
        });
    }

    @Test
    void wrongPasswordRejected() {
        as(() -> {
            vaultService.setup("right".toCharArray());
            vaultService.lock();
            assertThatThrownBy(() -> vaultService.unlock("wrong".toCharArray()))
                    .isInstanceOf(WrongVaultPasswordException.class);
            assertThat(vaultService.isUnlocked()).isFalse();
            return null;
        });
    }

    @Test
    void throttlesAfterFiveFailures() {
        as(() -> {
            vaultService.setup("right".toCharArray());
            vaultService.lock();
            for (int i = 0; i < 5; i++) {
                assertThatThrownBy(() -> vaultService.unlock("wrong".toCharArray()))
                        .isInstanceOf(WrongVaultPasswordException.class);
            }
            assertThatThrownBy(() -> vaultService.unlock("right".toCharArray()))
                    .isInstanceOf(VaultThrottledException.class);
            return null;
        });
    }

    @Test
    void privateKeyWhenLockedThrowsButPublicKeyIsAvailable() {
        as(() -> {
            vaultService.setup("p".toCharArray());
            vaultService.lock();
            assertThatThrownBy(() -> vaultService.privateKey()).isInstanceOf(VaultLockedException.class);
            assertThat(vaultService.publicKey()).hasSize(32);
            return null;
        });
    }

    @Test
    void changePasswordKeepsOldCiphertextReadable() {
        as(() -> {
            vaultService.setup("old".toCharArray());
            byte[] privateKey = vaultService.privateKey();
            vaultService.changePassword("old".toCharArray(), "new".toCharArray());
            vaultService.lock();

            assertThatThrownBy(() -> vaultService.unlock("old".toCharArray()))
                    .isInstanceOf(WrongVaultPasswordException.class);
            vaultService.unlock("new".toCharArray());
            assertThat(vaultService.privateKey()).isEqualTo(privateKey);
            return null;
        });
    }

    @Test
    void changePasswordWithWrongOldPasswordKeepsVault() {
        as(() -> {
            vaultService.setup("old".toCharArray());
            assertThatThrownBy(() -> vaultService.changePassword("bad".toCharArray(), "new".toCharArray()))
                    .isInstanceOf(WrongVaultPasswordException.class);
            vaultService.lock();
            vaultService.unlock("old".toCharArray());
            assertThat(vaultService.isUnlocked()).isTrue();
            return null;
        });
    }

    @Test
    void eraseRemovesKeysAndLocks() {
        as(() -> {
            vaultService.setup("p".toCharArray());
            vaultService.erase();
            assertThat(vaultService.hasVault()).isFalse();
            assertThat(vaultService.isUnlocked()).isFalse();
            vaultService.setup("new".toCharArray());
            assertThat(vaultService.isUnlocked()).isTrue();
            return null;
        });
    }

    @Test
    void setupTwiceRejected() {
        as(() -> {
            vaultService.setup("p".toCharArray());
            assertThatThrownBy(() -> vaultService.setup("q".toCharArray()))
                    .isInstanceOf(IllegalStateException.class);
            return null;
        });
    }
}
