package com.company.diary.export;

import com.company.diary.crypto.ArgonParams;
import com.company.diary.crypto.CryptoService;
import com.company.diary.crypto.Sealed;
import com.company.diary.crypto.SealedBox;
import com.company.diary.doc.BlockDoc;
import com.company.diary.doc.DiaryCache;
import com.company.diary.doc.DocumentCodec;
import com.company.diary.doc.EntryDoc;
import com.company.diary.entity.BlockType;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.entry.EntryService;
import com.company.diary.mood.MoodService;
import com.company.diary.security.DiaryOwnRowsRole;
import com.company.diary.security.DiaryUserRole;
import com.company.diary.test_support.DiaryTestUsers;
import com.company.diary.vault.VaultLockedException;
import com.company.diary.vault.VaultService;
import io.jmix.core.DataManager;
import io.jmix.core.FetchPlan;
import io.jmix.core.security.SystemAuthenticator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class ExportServiceTest {

    static final String USER = "export-u";
    static final String PW = "секретная-фраза";

    @Autowired
    ExportService exportService;
    @Autowired
    EntryService entryService;
    @Autowired
    MoodService moodService;
    @Autowired
    DiaryCache cache;
    @Autowired
    VaultService vaultService;
    @Autowired
    CryptoService crypto;
    @Autowired
    DocumentCodec codec;
    @Autowired
    DataManager dataManager;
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
            vaultService.setup(PW.toCharArray());
            EntryDoc e = entryService.newEntry();
            e.setTitle("Горы");
            e.setDate(LocalDate.of(2026, 10, 13));
            e.getBlocks().clear();
            e.getBlocks().add(BlockDoc.of(BlockType.PARAGRAPH, "видел орла"));
            e.getBlocks().add(BlockDoc.of(BlockType.LIST_ITEM, "палатка"));
            cache.save(e);
            PracticeTemplate warmup = dataManager.load(PracticeTemplate.class).query("e.code = 'warmup'")
                    .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("columns", FetchPlan.BASE)).one();
            EntryDoc p = entryService.newPractice(warmup);
            p.getRows().get(0).set(0, "море");
            p.getRows().get(0).set(1, "смелее | спокойнее");
            cache.save(p);
            moodService.checkIn(5, List.of("joy"), "отлично", null);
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

    private static Map<String, byte[]> unzip(byte[] zip) throws Exception {
        Map<String, byte[]> files = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry z;
            while ((z = in.getNextEntry()) != null) {
                files.put(z.getName(), in.readAllBytes());
            }
        }
        return files;
    }

    @Test
    void sealedBackupWorksWhileHiddenAndOpensWithThePasswordAlone() throws Exception {
        Map<String, byte[]> files = as(() -> {
            vaultService.lock();
            try {
                return unzip(exportService.sealedBackup());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        String all = files.values().stream().map(b -> new String(b, StandardCharsets.UTF_8))
                .reduce("", String::concat);
        assertThat(all).doesNotContain("Горы", "орла", "море", "отлично");
        assertThat(files).containsKeys("keys.json", "documents.json", "FORMAT.txt");

        JsonMapper json = JsonMapper.builder().build();
        JsonNode keys = json.readTree(files.get("keys.json"));
        Base64.Decoder b64 = Base64.getDecoder();
        byte[] kek = crypto.deriveKey(PW.toCharArray(), b64.decode(keys.get("salt").asString()),
                new ArgonParams(keys.get("argon").get("memoryKib").asInt(), keys.get("argon").get("iterations").asInt(),
                        keys.get("argon").get("parallelism").asInt()));
        byte[] privateKey = crypto.decrypt(kek, new Sealed(b64.decode(keys.get("wrappedPrivateKey").asString()),
                        b64.decode(keys.get("wrapNonce").asString())),
                keys.get("wrapAad").asString().getBytes(StandardCharsets.UTF_8));
        JsonNode docs = json.readTree(files.get("documents.json"));
        assertThat(docs.size()).isEqualTo(3);
        String owner = keys.get("userId").asString();
        StringBuilder opened = new StringBuilder();
        for (JsonNode d : docs) {
            byte[] plain = crypto.open(privateKey, new SealedBox(b64.decode(d.get("ephemeralKey").asString()),
                    b64.decode(d.get("nonce").asString()), b64.decode(d.get("cipher").asString())),
                    ("doc:" + d.get("id").asString() + ":" + owner + ":v1").getBytes(StandardCharsets.UTF_8));
            opened.append(json.writeValueAsString(codec.decode(plain)));
        }
        assertThat(opened.toString()).contains("Горы", "орла", "море", "отлично");
    }

    @Test
    void readableCopyHasTextAndNeedsTheDiaryOpen() throws Exception {
        Map<String, byte[]> files = as(() -> {
            try {
                return unzip(exportService.readableCopy());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        String entries = files.entrySet().stream().filter(f -> f.getKey().startsWith("entries/"))
                .map(f -> new String(f.getValue(), StandardCharsets.UTF_8)).reduce("", String::concat);
        assertThat(entries).contains("# Горы", "видел орла", "- палатка", "| 1 | море | смелее \\| спокойнее |");
        assertThat(new String(files.get("mood.md"), StandardCharsets.UTF_8)).contains("| 5 |", "отлично");
        as(() -> {
            vaultService.lock();
            assertThatThrownBy(() -> exportService.readableCopy()).isInstanceOf(VaultLockedException.class);
            return null;
        });
    }
}
