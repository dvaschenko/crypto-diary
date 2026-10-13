package com.company.diary.doc;

import com.company.diary.entity.BlockType;
import com.company.diary.entity.SealedDocument;
import com.company.diary.security.DiaryOwnRowsRole;
import com.company.diary.security.DiaryUserRole;
import com.company.diary.test_support.DiaryTestUsers;
import com.company.diary.vault.VaultLockedException;
import com.company.diary.vault.VaultService;
import io.jmix.core.DataManager;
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
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class DocumentServiceTest {

    static final String PREFIX = "docs-";
    static final String ALICE = PREFIX + "alice";
    static final String BOB = PREFIX + "bob";

    @Autowired
    DocumentService documents;
    @Autowired
    DiaryCache cache;
    @Autowired
    VaultService vaultService;
    @Autowired
    DataManager dataManager;
    @Autowired
    UnconstrainedDataManager unconstrained;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    DiaryTestUsers users;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        users.create(ALICE, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
        users.create(BOB, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
        as(ALICE, () -> {
            vaultService.setup("alice-pw".toCharArray());
            return null;
        });
        as(BOB, () -> {
            vaultService.setup("bob-pw".toCharArray());
            return null;
        });
    }

    @AfterEach
    void tearDown() {
        as(ALICE, () -> {
            vaultService.lock();
            return null;
        });
        as(BOB, () -> {
            vaultService.lock();
            return null;
        });
        String owners = "(select ID from USER_ where USERNAME like ?)";
        jdbc.update("delete from SEALED_DOCUMENT where OWNER_ID in " + owners, PREFIX + "%");
        jdbc.update("delete from USER_KEYS where USER_ID in " + owners, PREFIX + "%");
        users.removeAll(PREFIX);
    }

    private <T> T as(String user, Supplier<T> op) {
        return authenticator.withUser(user, op::get);
    }

    private EntryDoc entry(String title, String text) {
        EntryDoc e = new EntryDoc();
        e.setDate(LocalDate.of(2026, 10, 13));
        e.setTitle(title);
        e.getBlocks().add(BlockDoc.of(BlockType.PARAGRAPH, text));
        return e;
    }

    private static boolean contains(byte[] haystack, String needle) {
        return new String(haystack, StandardCharsets.ISO_8859_1)
                .contains(new String(needle.getBytes(StandardCharsets.UTF_8), StandardCharsets.ISO_8859_1));
    }

    @Test
    void sealedRowLeaksNothing() {
        EntryDoc saved = as(ALICE, () -> documents.save(entry("Секретный-заголовок", "сокровенная мысль")));
        Map<String, Object> row = jdbc.queryForMap("select * from SEALED_DOCUMENT where ID = ?", saved.getId());
        assertThat(row.keySet()).map(String::toUpperCase)
                .containsExactlyInAnyOrder("ID", "VERSION", "OWNER_ID", "EPHEMERAL_KEY", "NONCE", "CIPHER");
        byte[] cipher = (byte[]) row.get("CIPHER");
        assertThat(contains(cipher, "Секретный")).isFalse();
        assertThat(contains(cipher, "сокровенная")).isFalse();
        assertThat(contains(cipher, "2026-10-13")).isFalse();
        assertThat(contains(cipher, "ENTRY")).isFalse();
        assertThat(cipher.length % DocumentCodec.PAD).isEqualTo(16); // padded plaintext + GCM tag
    }

    @Test
    void blindWriteWorksWhileHiddenAndShowsUpAfterOpening() {
        as(ALICE, () -> {
            vaultService.lock();
            EntryDoc saved = documents.save(entry("вслепую", "написано при закрытом дневнике"));
            assertThatThrownBy(() -> documents.loadAll()).isInstanceOf(VaultLockedException.class);
            assertThat(documents.count()).isEqualTo(1);
            vaultService.unlock("alice-pw".toCharArray());
            LoadedDocs loaded = documents.loadAll();
            assertThat(loaded.docs()).singleElement().isInstanceOfSatisfying(EntryDoc.class, e -> {
                assertThat(e.getId()).isEqualTo(saved.getId());
                assertThat(e.getTitle()).isEqualTo("вслепую");
                assertThat(e.getBlocks().get(0).getText()).isEqualTo("написано при закрытом дневнике");
                assertThat(e.getCreatedAt()).isNotNull();
            });
            return null;
        });
    }

    @Test
    void savingAgainUpdatesTheSameRow() {
        as(ALICE, () -> {
            EntryDoc e = documents.save(entry("one", "a"));
            e.setTitle("two");
            documents.save(e);
            assertThat(documents.count()).isEqualTo(1);
            assertThat(documents.loadAll().docs()).singleElement()
                    .extracting(d -> ((EntryDoc) d).getTitle()).isEqualTo("two");
            return null;
        });
    }

    @Test
    void otherUsersSeeAndChangeNothing() {
        EntryDoc saved = as(ALICE, () -> documents.save(entry("alice", "alice text")));
        as(BOB, () -> {
            assertThat(documents.count()).isZero();
            assertThat(documents.loadAll().docs()).isEmpty();
            assertThat(dataManager.load(SealedDocument.class).all().list()).isEmpty();
            return null;
        });
        SealedDocument row = unconstrained.load(SealedDocument.class).id(saved.getId()).one();
        row.setCipher(new byte[]{1, 2, 3});
        assertThatThrownBy(() -> as(BOB, () -> dataManager.save(row)));
        assertThatThrownBy(() -> as(BOB, () -> {
            dataManager.remove(row);
            return null;
        }));
        assertThatThrownBy(() -> as(BOB, () -> {
            documents.delete(saved.getId());
            return null;
        }));
        assertThat(jdbc.queryForObject("select count(*) from SEALED_DOCUMENT where ID = ?", Integer.class,
                saved.getId())).isEqualTo(1);
    }

    @Test
    void tamperedOrMovedCiphertextIsReportedBrokenNotFatal() {
        as(ALICE, () -> {
            EntryDoc a = documents.save(entry("a", "first"));
            EntryDoc b = documents.save(entry("b", "second"));
            EntryDoc c = documents.save(entry("c", "third"));
            jdbc.update("""
                    update SEALED_DOCUMENT set CIPHER = (select CIPHER from SEALED_DOCUMENT where ID = ?),
                    NONCE = (select NONCE from SEALED_DOCUMENT where ID = ?),
                    EPHEMERAL_KEY = (select EPHEMERAL_KEY from SEALED_DOCUMENT where ID = ?) where ID = ?""",
                    a.getId(), a.getId(), a.getId(), b.getId());
            jdbc.update("update SEALED_DOCUMENT set CIPHER = ? where ID = ?", new byte[]{9, 9, 9}, c.getId());
            LoadedDocs loaded = documents.loadAll();
            assertThat(loaded.docs()).extracting(DiaryDoc::getId).containsExactly(a.getId());
            assertThat(loaded.broken()).containsExactlyInAnyOrder(b.getId(), c.getId());
            return null;
        });
    }

    @Test
    void cacheFollowsOpenAndHide() {
        as(ALICE, () -> {
            documents.save(entry("cached", "x"));
            TagDoc tag = new TagDoc();
            tag.setName("скука");
            cache.save(tag);
            assertThat(cache.entries()).extracting(EntryDoc::getTitle).containsExactly("cached");
            assertThat(cache.tags()).extracting(TagDoc::getName).containsExactly("скука");
            vaultService.lock();
            assertThatThrownBy(() -> cache.entries()).isInstanceOf(VaultLockedException.class);
            cache.save(entry("blind", "y")); // blind write goes to the database only
            vaultService.unlock("alice-pw".toCharArray());
            assertThat(cache.entries()).extracting(EntryDoc::getTitle).containsExactlyInAnyOrder("cached", "blind");
            return null;
        });
    }

    @Test
    void deleteRemovesRowAndCacheEntry() {
        as(ALICE, () -> {
            EntryDoc e = cache.save(entry("gone", "x"));
            cache.delete(e.getId());
            assertThat(cache.entries()).isEmpty();
            assertThat(documents.count()).isZero();
            return null;
        });
    }

    @Test
    void cacheHandsOutCopiesAndRejectsStaleSaves() {
        as(ALICE, () -> {
            EntryDoc saved = cache.save(entry("original", "x"));
            EntryDoc tabA = cache.find(saved.getId(), EntryDoc.class).orElseThrow();
            EntryDoc tabB = cache.find(saved.getId(), EntryDoc.class).orElseThrow();
            assertThat(tabA).isNotSameAs(tabB);
            tabA.setTitle("unsaved edit");
            assertThat(cache.find(saved.getId(), EntryDoc.class).orElseThrow().getTitle()).isEqualTo("original");
            tabA.setTitle("from A");
            cache.save(tabA);
            tabB.setTitle("from B");
            assertThatThrownBy(() -> cache.save(tabB)).isInstanceOf(DocumentConflictException.class);
            assertThat(cache.find(saved.getId(), EntryDoc.class).orElseThrow().getTitle()).isEqualTo("from A");
            tabA.setTitle("A again");
            cache.save(tabA); // the tab that saved last keeps working
            return null;
        });
    }

    @Test
    void savedDocumentThatWasErasedIsNotRecreated() {
        as(ALICE, () -> {
            EntryDoc e = documents.save(entry("blind", "x"));
            jdbc.update("delete from SEALED_DOCUMENT where ID = ?", e.getId());
            e.setTitle("after erase");
            assertThatThrownBy(() -> documents.save(e)).isInstanceOf(DocumentGoneException.class);
            assertThat(documents.count()).isZero();
            return null;
        });
    }
}
