package com.company.diary.export;

import com.company.diary.entity.*;
import com.company.diary.mood.MoodService;
import com.company.diary.practice.PracticeService;
import com.company.diary.vault.VaultService;
import io.jmix.core.DataManager;
import io.jmix.core.FetchPlan;
import io.jmix.core.Messages;
import io.jmix.core.UnconstrainedDataManager;
import io.jmix.core.security.CurrentAuthentication;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * The current user's diary as a ZIP: {@code diary.json} (locked texts as ciphertext, with vault parameters,
 * so a future import can open them with the same password) and Markdown for reading.
 */
@Service
public class ExportService {

    private static final String MESSAGES = "com.company.diary.export";

    private final DataManager dataManager;
    private final UnconstrainedDataManager unconstrainedDataManager;
    private final CurrentAuthentication currentAuthentication;
    private final VaultService vaultService;
    private final PracticeService practiceService;
    private final MoodService moodService;
    private final Messages messages;
    private final Clock clock;
    private final JsonMapper json = JsonMapper.builder().build();

    public ExportService(final DataManager dataManager, final UnconstrainedDataManager unconstrainedDataManager,
                         final CurrentAuthentication currentAuthentication,
                         final VaultService vaultService, final PracticeService practiceService,
                         final MoodService moodService, final Messages messages, final Clock clock) {
        this.dataManager = dataManager;
        this.unconstrainedDataManager = unconstrainedDataManager;
        this.currentAuthentication = currentAuthentication;
        this.vaultService = vaultService;
        this.practiceService = practiceService;
        this.moodService = moodService;
        this.messages = messages;
        this.clock = clock;
    }

    public String fileName() {
        return "diary-export-" + LocalDate.now(clock) + ".zip";
    }

    public byte[] exportZip() {
        User me = (User) currentAuthentication.getUser();
        List<Entry> entries = dataManager.load(Entry.class)
                .query("e.owner.id = ?1 order by e.entryDate, e.createdDate", me.getId())
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE)
                        .add("template", t -> t.addFetchPlan(FetchPlan.BASE).add("columns", FetchPlan.BASE))
                        .add("blocks", b -> b.addFetchPlan(FetchPlan.BASE).add("column", FetchPlan.BASE)))
                .list();
        List<MoodCheckIn> checkIns = dataManager.load(MoodCheckIn.class)
                .query("e.owner.id = ?1 order by e.at", me.getId())
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("tags", FetchPlan.BASE)
                        .add("entry", FetchPlan.INSTANCE_NAME))
                .list();
        List<PracticeTemplate> templates = dataManager.load(PracticeTemplate.class)
                .query("e.owner.id = ?1 order by e.createdDate", me.getId())
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("columns", FetchPlan.BASE))
                .list();
        List<EmotionTag> tags = dataManager.load(EmotionTag.class)
                .query("e.owner.id = ?1 order by e.name", me.getId())
                .list();
        // like VaultService: users have no entity access to UserVault, the user condition is explicit
        Optional<UserVault> vault = unconstrainedDataManager.load(UserVault.class)
                .query("e.user.id = ?1", me.getId()).optional();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
            put(zip, "diary.json", json.writerWithDefaultPrettyPrinter().writeValueAsString(
                    toJson(me, vault.orElse(null), templates, tags, entries, checkIns)));
            for (Entry entry : entries) {
                put(zip, "entries/" + entry.getEntryDate() + "-" + entry.getId().toString().substring(0, 8) + ".md",
                        entryMarkdown(entry));
            }
            put(zip, "mood.md", moodMarkdown(checkIns));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    // ---- JSON ----

    private ObjectNode toJson(final User me, final UserVault vault, final List<PracticeTemplate> templates,
                              final List<EmotionTag> tags, final List<Entry> entries,
                              final List<MoodCheckIn> checkIns) {
        ObjectNode root = json.createObjectNode();
        root.put("format", "diary-export");
        root.put("version", 1);
        root.put("exportedAt", OffsetDateTime.now(clock).toString());
        root.put("user", me.getUsername());
        if (vault == null) {
            root.putNull("vault");
        } else {
            ObjectNode v = root.putObject("vault");
            v.put("salt", b64(vault.getSalt()));
            v.put("wrappedKey", b64(vault.getWrappedKey()));
            v.put("wrapNonce", b64(vault.getWrapNonce()));
            v.put("keyVersion", vault.getKeyVersion());
            v.put("wrapAad", vaultService.wrapAadText(me));
            v.put("cipher", "AES-256-GCM");
            v.put("kdf", "argon2id");
            v.put("keyLength", 32);
            v.put("passwordNormalization", "NFC");
            v.put("passwordEncoding", "UTF-8");
            ObjectNode argon = v.putObject("argon");
            argon.put("memoryKib", vault.getArgonMemoryKib());
            argon.put("iterations", vault.getArgonIterations());
            argon.put("parallelism", vault.getArgonParallelism());
            argon.put("version", 19);
        }
        ArrayNode ts = root.putArray("templates");
        for (PracticeTemplate t : templates) {
            ObjectNode n = ts.addObject();
            n.put("id", t.getId().toString());
            n.put("name", t.getName());
            n.put("description", t.getDescription());
            n.put("shared", t.getShared());
            n.put("rowCount", t.getRowCount());
            n.put("archived", t.getArchived());
            ArrayNode cols = n.putArray("columns");
            t.getColumns().stream().sorted(Comparator.comparing(PracticeColumn::getPosition)).forEach(c -> {
                ObjectNode cn = cols.addObject();
                cn.put("id", c.getId().toString());
                cn.put("position", c.getPosition());
                cn.put("title", c.getTitle());
                cn.put("hint", c.getHint());
                cn.put("archived", c.getArchived());
            });
        }
        ArrayNode tn = root.putArray("tags");
        tags.forEach(t -> tn.addObject().put("id", t.getId().toString()).put("name", t.getName()));
        ArrayNode es = root.putArray("entries");
        for (Entry e : entries) {
            ObjectNode n = es.addObject();
            n.put("id", e.getId().toString());
            n.put("entryDate", e.getEntryDate().toString());
            n.put("title", e.getTitle());
            n.put("kind", e.getKind().getId());
            if (e.getTemplate() == null) {
                n.putNull("template");
            } else {
                n.putObject("template").put("id", e.getTemplate().getId().toString())
                        .put("code", e.getTemplate().getCode()).put("name", e.getTemplate().getName());
            }
            ArrayNode bs = n.putArray("blocks");
            sortedBlocks(e).forEach(b -> {
                ObjectNode bn = bs.addObject();
                bn.put("id", b.getId().toString());
                bn.put("position", b.getPosition());
                bn.put("type", b.getType().getId());
                bn.put("rowIndex", b.getRowIndex());
                bn.put("columnId", b.getColumn() == null ? null : b.getColumn().getId().toString());
                bn.set("content", secret(b.getContent(), vaultService.blockAad(b)));
            });
        }
        ArrayNode ms = root.putArray("moodCheckIns");
        for (MoodCheckIn c : checkIns) {
            ObjectNode n = ms.addObject();
            n.put("id", c.getId().toString());
            n.put("at", c.getAt().toString());
            n.put("score", c.getScore());
            ArrayNode ct = n.putArray("tags");
            c.getTags().forEach(t -> ct.add(t.getCode() != null ? t.getCode() : t.getName()));
            n.put("entryId", c.getEntry() == null ? null : c.getEntry().getId().toString());
            SecretText note = c.getNote();
            if (!Boolean.TRUE.equals(note.getLocked()) && !Boolean.TRUE.equals(note.getLost())
                    && (note.getPlain() == null || note.getPlain().isEmpty())) {
                n.putNull("note");
            } else {
                n.set("note", secret(note, vaultService.moodAad(c)));
            }
        }
        return root;
    }

    private ObjectNode secret(final SecretText text, final String aad) {
        ObjectNode n = json.createObjectNode();
        if (Boolean.TRUE.equals(text.getLost())) {
            n.put("lost", true);
        } else if (Boolean.TRUE.equals(text.getLocked())) {
            n.put("locked", true);
            n.put("cipher", b64(text.getCipher()));
            n.put("nonce", b64(text.getNonce()));
            n.put("aad", aad);
        } else {
            n.put("text", text.getPlain());
        }
        return n;
    }

    // ---- Markdown ----

    private String entryMarkdown(final Entry entry) {
        StringBuilder md = new StringBuilder();
        String title = entry.getTitle() != null && !entry.getTitle().isBlank() ? entry.getTitle()
                : entry.getTemplate() != null ? practiceService.displayName(entry.getTemplate())
                : entry.getEntryDate().toString();
        md.append("# ").append(title).append("\n\n_").append(entry.getEntryDate()).append("_\n\n");
        List<Block> blocks = sortedBlocks(entry);
        if (entry.getKind() == EntryKind.PRACTICE && entry.getTemplate() != null) {
            List<PracticeColumn> columns = entry.getTemplate().getColumns().stream()
                    .sorted(Comparator.comparing(PracticeColumn::getPosition)).toList();
            md.append("| # | ").append(columns.stream().map(practiceService::columnTitle)
                    .map(ExportService::cell).collect(Collectors.joining(" | "))).append(" |\n");
            md.append("|---|").append("---|".repeat(columns.size())).append("\n");
            Map<Integer, Map<UUID, Block>> rows = new TreeMap<>();
            blocks.stream().filter(b -> b.getRowIndex() != null && b.getColumn() != null)
                    .forEach(b -> rows.computeIfAbsent(b.getRowIndex(), k -> new HashMap<>())
                            .put(b.getColumn().getId(), b));
            rows.forEach((row, cells) -> md.append("| ").append(row + 1).append(" | ")
                    .append(columns.stream().map(c -> cells.get(c.getId()))
                            .map(b -> b == null ? "" : cell(text(b.getContent())))
                            .collect(Collectors.joining(" | ")))
                    .append(" |\n"));
        } else {
            for (Block b : blocks) {
                String t = text(b.getContent());
                md.append(b.getType() == BlockType.LIST_ITEM ? "- " + t : t).append("\n\n");
            }
        }
        return md.toString();
    }

    private String moodMarkdown(final List<MoodCheckIn> checkIns) {
        StringBuilder md = new StringBuilder("# ").append(msg("mood.title")).append("\n\n");
        md.append("| ").append(msg("mood.at")).append(" | ").append(msg("mood.score")).append(" | ")
                .append(msg("mood.tags")).append(" | ").append(msg("mood.note")).append(" |\n|---|---|---|---|\n");
        for (MoodCheckIn c : checkIns) {
            md.append("| ").append(c.getAt()).append(" | ").append(c.getScore()).append(" | ")
                    .append(cell(c.getTags().stream().map(moodService::tagName).collect(Collectors.joining(", "))))
                    .append(" | ").append(cell(text(c.getNote()))).append(" |\n");
        }
        return md.toString();
    }

    private String text(final SecretText text) {
        if (Boolean.TRUE.equals(text.getLost())) {
            return msg("lost");
        }
        if (Boolean.TRUE.equals(text.getLocked())) {
            return msg("hidden");
        }
        return text.getPlain() == null ? "" : text.getPlain();
    }

    private static String cell(final String s) {
        return s.replace("|", "\\|").replace("\r", "").replace("\n", "<br>");
    }

    private static List<Block> sortedBlocks(final Entry entry) {
        return entry.getBlocks() == null ? List.of()
                : entry.getBlocks().stream().sorted(Comparator.comparing(Block::getPosition)).toList();
    }

    private static String b64(final byte[] bytes) {
        return bytes == null ? null : Base64.getEncoder().encodeToString(bytes);
    }

    private static void put(final ZipOutputStream zip, final String name, final String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private String msg(final String key) {
        return messages.getMessage(MESSAGES, key);
    }
}
