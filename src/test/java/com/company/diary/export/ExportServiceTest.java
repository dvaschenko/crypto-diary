package com.company.diary.export;

import com.company.diary.entity.Block;
import com.company.diary.entity.BlockType;
import com.company.diary.entity.Entry;
import com.company.diary.mood.MoodService;
import com.company.diary.security.DiaryOwnRowsRole;
import com.company.diary.security.DiaryUserRole;
import com.company.diary.test_support.DiaryTestUsers;
import com.company.diary.vault.VaultService;
import io.jmix.core.DataManager;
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
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class ExportServiceTest {

    static final String PREFIX = "export-";
    static final String ALICE = PREFIX + "alice";
    static final String BOB = PREFIX + "bob";

    @Autowired
    ExportService exportService;
    @Autowired
    VaultService vaultService;
    @Autowired
    MoodService moodService;
    @Autowired
    DataManager dataManager;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    DiaryTestUsers users;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    com.company.diary.crypto.CryptoService crypto;

    @BeforeEach
    void setUp() {
        users.create(ALICE, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
        users.create(BOB, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
        authenticator.withUser(BOB, () -> {
            entry("Бобова запись", block(0, "бобов текст", false));
            return null;
        });
    }

    @AfterEach
    void tearDown() {
        for (String u : List.of(ALICE, BOB)) {
            authenticator.withUser(u, () -> {
                vaultService.lock();
                return null;
            });
        }
        String owners = "(select ID from USER_ where USERNAME like ?)";
        jdbc.update("delete from MOOD_CHECK_IN where OWNER_ID in " + owners, PREFIX + "%");
        jdbc.update("delete from EMOTION_TAG where OWNER_ID in " + owners, PREFIX + "%");
        jdbc.update("delete from ENTRY where OWNER_ID in " + owners, PREFIX + "%");
        jdbc.update("delete from PRACTICE_TEMPLATE where OWNER_ID in " + owners, PREFIX + "%");
        jdbc.update("delete from USER_VAULT where USER_ID in " + owners, PREFIX + "%");
        users.removeAll(PREFIX);
    }

    private Block block(int position, String text, boolean locked) {
        Block b = dataManager.create(Block.class);
        b.setPosition(position);
        b.setType(BlockType.PARAGRAPH);
        b.getContent().setPlain(text);
        b.getContent().setLocked(locked);
        return b;
    }

    private Entry entry(String title, Block... blocks) {
        Entry e = dataManager.create(Entry.class);
        e.setTitle(title);
        e.setEntryDate(LocalDate.of(2026, 10, 13));
        List<Block> list = new ArrayList<>();
        for (Block b : blocks) {
            b.setEntry(e);
            list.add(b);
        }
        e.setBlocks(list);
        io.jmix.core.SaveContext ctx = new io.jmix.core.SaveContext().saving(e);
        list.forEach(ctx::saving);
        dataManager.save(ctx);
        return e;
    }

    private Map<String, String> unzip(byte[] zip) throws Exception {
        Map<String, String> files = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry z;
            while ((z = in.getNextEntry()) != null) {
                files.put(z.getName(), new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return files;
    }

    private Map<String, String> exportAsAlice() {
        return authenticator.withUser(ALICE, () -> {
            try {
                return unzip(exportService.exportZip());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    @Test
    void onlyOwnDataExported() {
        authenticator.withUser(ALICE, () -> entry("Алисина запись", block(0, "алисин текст", false)));
        Map<String, String> files = exportAsAlice();
        String all = String.join("\n", files.values());
        assertThat(all).contains("Алисина запись", "алисин текст").doesNotContain("Боб", "бобов");
        assertThat(files.keySet()).contains("diary.json", "mood.md")
                .anyMatch(n -> n.startsWith("entries/2026-10-13-") && n.endsWith(".md"));
    }

    @Test
    void lockedTextsStayEncryptedEvenWhenUnlocked() throws Exception {
        Entry e = authenticator.withUser(ALICE, () -> {
            vaultService.setup("pw".toCharArray());
            Entry saved = entry("С секретом", block(0, "открытый абзац", false), block(1, "тайный абзац", true));
            moodService.checkIn(2, List.of(), "тайная заметка", true, null);
            return saved;
        });
        Map<String, String> files = exportAsAlice(); // vault still unlocked after setup
        String all = String.join("\n", files.values());
        assertThat(all).contains("открытый абзац").doesNotContain("тайный абзац", "тайная заметка");

        JsonNode json = JsonMapper.builder().build().readTree(files.get("diary.json"));
        JsonNode locked = json.get("entries").get(0).get("blocks").get(1).get("content");
        assertThat(locked.get("locked").asBoolean()).isTrue();
        assertThat(locked.get("aad").asString()).startsWith("Block:").contains(":1");
        byte[] cipher = Base64.getDecoder().decode(locked.get("cipher").asString());
        assertThat(jdbc.queryForObject("select CONTENT_CIPHER from BLOCK where ENTRY_ID = ? and POSITION_ = 1",
                byte[].class, e.getId())).isEqualTo(cipher);
        assertThat(json.get("moodCheckIns").get(0).get("note").get("locked").asBoolean()).isTrue();
        assertThat(json.get("vault").get("salt").asString()).isNotBlank();
        assertThat(json.get("vault").get("argon").get("iterations").asInt()).isPositive();
        assertThat(files.entrySet().stream().filter(f -> f.getKey().startsWith("entries/"))
                .map(Map.Entry::getValue).filter(s -> s.contains("С секретом")).findFirst().orElseThrow())
                .contains("🔒");
    }

    @Test
    void exportWithoutVaultAndWithLostBlocks() throws Exception {
        authenticator.withUser(ALICE, () -> {
            vaultService.setup("pw".toCharArray());
            entry("Потеряно", block(0, "было тайное", true));
            vaultService.reset();
            return null;
        });
        Map<String, String> files = exportAsAlice();
        JsonNode json = JsonMapper.builder().build().readTree(files.get("diary.json"));
        assertThat(json.get("vault").isNull()).isTrue();
        assertThat(json.get("entries").get(0).get("blocks").get(0).get("content").get("lost").asBoolean()).isTrue();
        assertThat(String.join("\n", files.values())).contains("⚠");
    }

    @Test
    void practiceExportedAsTableAndMoodListed() {
        authenticator.withUser(ALICE, () -> {
            com.company.diary.entity.PracticeTemplate warmup = dataManager
                    .load(com.company.diary.entity.PracticeTemplate.class).query("e.code = 'warmup'")
                    .fetchPlan(fp -> fp.addFetchPlan(io.jmix.core.FetchPlan.BASE)
                            .add("columns", io.jmix.core.FetchPlan.BASE))
                    .one();
            List<com.company.diary.entity.PracticeColumn> cols = warmup.getColumns().stream()
                    .sorted(java.util.Comparator.comparing(com.company.diary.entity.PracticeColumn::getPosition))
                    .toList();
            Entry e = dataManager.create(Entry.class);
            e.setEntryDate(LocalDate.of(2026, 10, 13));
            e.setKind(com.company.diary.entity.EntryKind.PRACTICE);
            e.setTemplate(warmup);
            Block a = block(0, "хочу море", false);
            a.setType(BlockType.CELL);
            a.setRowIndex(0);
            a.setColumn(cols.get(0));
            Block b = block(1, "стать | смелее", false);
            b.setType(BlockType.CELL);
            b.setRowIndex(0);
            b.setColumn(cols.get(1));
            a.setEntry(e);
            b.setEntry(e);
            e.setBlocks(new ArrayList<>(List.of(a, b)));
            dataManager.save(e, a, b);
            moodService.checkIn(5, List.of(dataManager.load(com.company.diary.entity.EmotionTag.class)
                    .query("e.code = 'joy'").one()), "всё хорошо", false, null);
            return null;
        });
        Map<String, String> files = exportAsAlice();
        assertThat(files.get("mood.md")).contains("| 5 |").contains("всё хорошо");
        String practice = files.entrySet().stream().filter(f -> f.getKey().startsWith("entries/"))
                .map(Map.Entry::getValue).findFirst().orElseThrow();
        assertThat(practice.lines().filter(l -> l.startsWith("| 1 |")).findFirst().orElseThrow())
                .contains("хочу море").contains("стать \\| смелее");
    }

    @Test
    void lockedBlockDecryptsFromJsonAndPasswordAlone() throws Exception {
        authenticator.withUser(ALICE, () -> {
            vaultService.setup("pw".toCharArray());
            return entry("Для импорта", block(0, "тайна для импорта", true));
        });
        JsonNode json = JsonMapper.builder().build().readTree(exportAsAlice().get("diary.json"));
        JsonNode v = json.get("vault");
        Base64.Decoder b64 = Base64.getDecoder();
        byte[] kek = crypto.deriveKey("pw".toCharArray(), b64.decode(v.get("salt").asString()),
                new com.company.diary.crypto.ArgonParams(v.get("argon").get("memoryKib").asInt(),
                        v.get("argon").get("iterations").asInt(), v.get("argon").get("parallelism").asInt()));
        byte[] dataKey = crypto.decrypt(kek, new com.company.diary.crypto.Sealed(
                        b64.decode(v.get("wrappedKey").asString()), b64.decode(v.get("wrapNonce").asString())),
                v.get("wrapAad").asString().getBytes(StandardCharsets.UTF_8));
        JsonNode c = json.get("entries").get(0).get("blocks").get(0).get("content");
        byte[] plain = crypto.decrypt(dataKey, new com.company.diary.crypto.Sealed(
                        b64.decode(c.get("cipher").asString()), b64.decode(c.get("nonce").asString())),
                c.get("aad").asString().getBytes(StandardCharsets.UTF_8));
        assertThat(new String(plain, StandardCharsets.UTF_8)).isEqualTo("тайна для импорта");
        assertThat(v.get("kdf").asString()).isEqualTo("argon2id");
        assertThat(v.get("passwordNormalization").asString()).isEqualTo("NFC");
    }
}
