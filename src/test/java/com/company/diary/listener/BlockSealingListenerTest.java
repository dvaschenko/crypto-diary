package com.company.diary.listener;

import com.company.diary.crypto.CryptoException;
import com.company.diary.entity.Block;
import com.company.diary.entity.Entry;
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
import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class BlockSealingListenerTest {

    static final String PREFIX = "seal-test-";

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

    @BeforeEach
    void setUp() {
        username = PREFIX + System.nanoTime();
        users.create(username, "diary-user", "diary-own-rows");
        as(() -> {
            vaultService.setup("pw".toCharArray());
            return null;
        });
    }

    @AfterEach
    void tearDown() {
        as(() -> {
            vaultService.lock();
            return null;
        });
        jdbc.update("delete from ENTRY where OWNER_ID in (select ID from USER_ where USERNAME like ?)", PREFIX + "%");
        jdbc.update("delete from USER_VAULT where USER_ID in (select ID from USER_ where USERNAME like ?)", PREFIX + "%");
        users.removeAll(PREFIX);
    }

    private <T> T as(SystemAuthenticator.AuthenticatedOperation<T> op) {
        return authenticator.withUser(username, op);
    }

    private Block newBlock(String text, boolean locked) {
        Entry entry = dataManager.create(Entry.class);
        entry.setEntryDate(LocalDate.now());
        Block block = dataManager.create(Block.class);
        block.setEntry(entry);
        block.setPosition(0);
        block.getContent().setPlain(text);
        block.getContent().setLocked(locked);
        dataManager.save(entry, block);
        return block;
    }

    private Map<String, Object> row(Block block) {
        return jdbc.queryForMap("select CONTENT_PLAIN, CONTENT_CIPHER from BLOCK where ID = ?", block.getId());
    }

    @Test
    void lockingOpenBlockStoresOnlyCipher() {
        as(() -> {
            Block block = newBlock("моя тайна", true);
            Map<String, Object> row = row(block);
            assertThat(row.get("CONTENT_PLAIN")).isNull();
            assertThat(new String((byte[]) row.get("CONTENT_CIPHER"), StandardCharsets.UTF_8))
                    .doesNotContain("тайна");
            Block loaded = dataManager.load(Block.class).id(block.getId()).one();
            assertThat(vaultService.reveal(loaded.getContent(), vaultService.blockAad(loaded)))
                    .isEqualTo("моя тайна");
            return null;
        });
    }

    @Test
    void lockEmptyBlock() {
        as(() -> {
            Block block = newBlock("", true);
            Block loaded = dataManager.load(Block.class).id(block.getId()).one();
            assertThat(vaultService.reveal(loaded.getContent(), vaultService.blockAad(loaded))).isEmpty();
            return null;
        });
    }

    @Test
    void savingLockedPlainWithClosedVaultFails() {
        as(() -> {
            vaultService.lock();
            assertThatThrownBy(() -> newBlock("секрет", true))
                    .satisfies(e -> assertThat(e).isInstanceOfAny(VaultLockedException.class)
                            .hasStackTraceContaining("VaultLockedException"));
            assertThat(jdbc.queryForObject(
                    "select count(*) from BLOCK where CONTENT_PLAIN = 'секрет'", Integer.class)).isZero();
            return null;
        });
    }

    @Test
    void relockAfterUnlockStoresOnlyCipher() {
        as(() -> {
            Block block = newBlock("раз", true);
            Block loaded = dataManager.load(Block.class).id(block.getId()).one();
            vaultService.unlockBlockText(loaded.getContent(), vaultService.blockAad(loaded));
            loaded = dataManager.save(loaded);
            assertThat(row(loaded).get("CONTENT_PLAIN")).isEqualTo("раз");

            loaded.getContent().setLocked(true);
            loaded = dataManager.save(loaded);
            assertThat(row(loaded).get("CONTENT_PLAIN")).isNull();
            assertThat(row(loaded).get("CONTENT_CIPHER")).isNotNull();
            return null;
        });
    }

    @Test
    void cipherMovedToAnotherBlockDoesNotDecrypt() {
        as(() -> {
            Block a = newBlock("A", true);
            Block b = newBlock("B", true);
            jdbc.update("update BLOCK set CONTENT_CIPHER = (select CONTENT_CIPHER from BLOCK where ID = ?), "
                            + "CONTENT_NONCE = (select CONTENT_NONCE from BLOCK where ID = ?) where ID = ?",
                    a.getId(), a.getId(), b.getId());
            Block loadedB = dataManager.load(Block.class).id(b.getId()).one();
            assertThatThrownBy(() -> vaultService.reveal(loadedB.getContent(), vaultService.blockAad(loadedB)))
                    .isInstanceOf(CryptoException.class);
            return null;
        });
    }

    @Test
    void resetMarksLockedTextsLost() {
        as(() -> {
            Block locked = newBlock("x", true);
            Block open = newBlock("y", false);
            vaultService.reset();
            assertThat(vaultService.hasVault()).isFalse();
            Block l = dataManager.load(Block.class).id(locked.getId()).one();
            Block o = dataManager.load(Block.class).id(open.getId()).one();
            assertThat(l.getContent().getLost()).isTrue();
            assertThat(l.getContent().getCipher()).isNull();
            assertThat(o.getContent().getPlain()).isEqualTo("y");
            return null;
        });
    }
}
