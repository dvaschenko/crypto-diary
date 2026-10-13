package com.company.diary.export;

import com.company.diary.doc.BlockDoc;
import com.company.diary.doc.ColumnCopy;
import com.company.diary.doc.DiaryCache;
import com.company.diary.doc.EntryDoc;
import com.company.diary.doc.MoodDoc;
import com.company.diary.entity.BlockType;
import com.company.diary.entity.EntryKind;
import com.company.diary.entity.SealedDocument;
import com.company.diary.entity.User;
import com.company.diary.entity.UserKeys;
import com.company.diary.entry.EntryService;
import com.company.diary.mood.MoodService;
import com.company.diary.vault.VaultLockedException;
import com.company.diary.vault.VaultService;
import io.jmix.core.DataManager;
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
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Two exports. The sealed backup is the documents exactly as stored plus the wrapped key: it is safe to keep
 * anywhere and opens with the secret password alone. The readable copy is Markdown in clear text and needs
 * the diary to be open.
 */
@Service
public class ExportService {

    private static final String MESSAGES = "com.company.diary.export";
    private static final DateTimeFormatter AT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final DataManager dataManager;
    private final UnconstrainedDataManager unconstrainedDataManager;
    private final CurrentAuthentication currentAuthentication;
    private final VaultService vaultService;
    private final DiaryCache cache;
    private final EntryService entryService;
    private final MoodService moodService;
    private final Messages messages;
    private final Clock clock;
    private final JsonMapper json = JsonMapper.builder().build();

    public ExportService(final DataManager dataManager, final UnconstrainedDataManager unconstrainedDataManager,
                         final CurrentAuthentication currentAuthentication, final VaultService vaultService,
                         final DiaryCache cache, final EntryService entryService, final MoodService moodService,
                         final Messages messages, final Clock clock) {
        this.dataManager = dataManager;
        this.unconstrainedDataManager = unconstrainedDataManager;
        this.currentAuthentication = currentAuthentication;
        this.vaultService = vaultService;
        this.cache = cache;
        this.entryService = entryService;
        this.moodService = moodService;
        this.messages = messages;
        this.clock = clock;
    }

    public String sealedFileName() {
        return "diary-sealed-" + LocalDate.now(clock) + ".zip";
    }

    public String readableFileName() {
        return "diary-readable-" + LocalDate.now(clock) + ".zip";
    }

    /** Works while the diary is hidden: nothing is decrypted. */
    public byte[] sealedBackup() {
        User me = (User) currentAuthentication.getUser();
        // like VaultService: users have no entity access to their keys, the user condition is explicit
        UserKeys keys = unconstrainedDataManager.load(UserKeys.class).query("e.user.id = ?1", me.getId()).one();
        Base64.Encoder b64 = Base64.getEncoder();
        ObjectNode k = json.createObjectNode();
        k.put("format", "diary-keys");
        k.put("version", keys.getFormatVersion());
        k.put("userId", me.getId().toString());
        k.put("user", me.getUsername());
        k.put("publicKey", b64.encodeToString(keys.getPublicKey()));
        k.put("wrappedPrivateKey", b64.encodeToString(keys.getWrappedPrivateKey()));
        k.put("wrapNonce", b64.encodeToString(keys.getWrapNonce()));
        k.put("wrapAad", vaultService.wrapAadText(me));
        k.put("salt", b64.encodeToString(keys.getSalt()));
        ObjectNode argon = k.putObject("argon");
        argon.put("type", "argon2id");
        argon.put("version", 19);
        argon.put("memoryKib", keys.getArgonMemoryKib());
        argon.put("iterations", keys.getArgonIterations());
        argon.put("parallelism", keys.getArgonParallelism());
        argon.put("keyLength", 32);
        argon.put("passwordNormalization", "NFC");
        argon.put("passwordEncoding", "UTF-8");
        ArrayNode docs = json.createArrayNode();
        for (SealedDocument d : dataManager.load(SealedDocument.class).query("e.owner.id = ?1", me.getId()).list()) {
            docs.addObject()
                    .put("id", d.getId().toString())
                    .put("ephemeralKey", b64.encodeToString(d.getEphemeralKey()))
                    .put("nonce", b64.encodeToString(d.getNonce()))
                    .put("cipher", b64.encodeToString(d.getCipher()));
        }
        return zip(List.of(
                new File("keys.json", json.writerWithDefaultPrettyPrinter().writeValueAsString(k)),
                new File("documents.json", json.writerWithDefaultPrettyPrinter().writeValueAsString(docs)),
                new File("FORMAT.txt", FORMAT)));
    }

    /** Clear-text Markdown: entries, practices as tables, mood. Needs the diary open. */
    public byte[] readableCopy() {
        if (!vaultService.isUnlocked()) {
            throw new VaultLockedException();
        }
        List<File> files = new java.util.ArrayList<>();
        for (EntryDoc e : cache.entries()) {
            if (e.isTrashed()) {
                continue;
            }
            files.add(new File("entries/" + e.getDate() + "-" + e.getId().toString().substring(0, 8) + ".md",
                    entryMarkdown(e)));
        }
        files.add(new File("mood.md", moodMarkdown(cache.moods())));
        return zip(files);
    }

    private String entryMarkdown(final EntryDoc e) {
        StringBuilder md = new StringBuilder();
        String title = entryService.displayTitle(e);
        md.append("# ").append(title.isBlank() ? e.getDate().toString() : title).append("\n\n_")
                .append(e.getDate()).append("_\n\n");
        if (e.getKind() == EntryKind.PRACTICE) {
            List<ColumnCopy> columns = e.getColumns();
            md.append("| # | ").append(columns.stream().map(c -> cell(c.getTitle())).collect(Collectors.joining(" | ")))
                    .append(" |\n|---|").append("---|".repeat(columns.size())).append("\n");
            for (int r = 0; r < e.getRows().size(); r++) {
                List<String> row = e.getRows().get(r);
                if (row.stream().allMatch(s -> s == null || s.isBlank())) {
                    continue;
                }
                md.append("| ").append(r + 1).append(" | ")
                        .append(row.stream().map(ExportService::cell).collect(Collectors.joining(" | ")))
                        .append(" |\n");
            }
        } else {
            for (BlockDoc b : e.getBlocks()) {
                String t = b.getText() == null ? "" : b.getText();
                md.append(b.getType() == BlockType.LIST_ITEM ? "- " + t : t).append("\n\n");
            }
        }
        return md.toString();
    }

    private String moodMarkdown(final List<MoodDoc> moods) {
        StringBuilder md = new StringBuilder("# ").append(msg("mood.title")).append("\n\n");
        md.append("| ").append(msg("mood.at")).append(" | ").append(msg("mood.score")).append(" | ")
                .append(msg("mood.tags")).append(" | ").append(msg("mood.note")).append(" |\n|---|---|---|---|\n");
        moods.stream().filter(m -> !m.isTrashed()).sorted(Comparator.comparing(MoodDoc::getAt))
                .forEach(m -> md.append("| ").append(at(m.getAt())).append(" | ").append(m.getScore()).append(" | ")
                        .append(cell(m.getTags().stream().map(moodService::tagName).collect(Collectors.joining(", "))))
                        .append(" | ").append(cell(m.getNote())).append(" |\n"));
        return md.toString();
    }

    private String at(final OffsetDateTime at) {
        java.util.TimeZone tz = currentAuthentication.getTimeZone();
        return at.atZoneSameInstant(tz.toZoneId()).format(AT);
    }

    private static String cell(final String s) {
        return s == null ? "" : s.replace("|", "\\|").replace("\r", "").replace("\n", "<br>");
    }

    private record File(String name, String content) {
    }

    private static byte[] zip(final List<File> files) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
            for (File f : files) {
                zip.putNextEntry(new ZipEntry(f.name()));
                zip.write(f.content().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    private String msg(final String key) {
        return messages.getMessage(MESSAGES, key);
    }

    private static final String FORMAT = """
            Diary sealed backup
            ===================

            keys.json      the X25519 key pair; the private key is wrapped with AES-256-GCM by a key derived
                           from the secret password: Argon2id (type 2, version 19) with the given salt, memory,
                           iterations, parallelism, 32-byte output; the password is NFC-normalized, UTF-8.
                           AAD of the wrap = wrapAad.
            documents.json one sealed document per entry, practice, mood check-in, private template, own tag.

            Opening a document:
              shared = X25519(privateKey, ephemeralKey)
              key    = HKDF-SHA256(ikm = shared, salt = ephemeralKey || publicKey, info = "diary-doc-v1", 32 bytes)
              plain  = AES-256-GCM-decrypt(key, nonce, cipher, aad = "doc:<id>:<userId>:v1")
              plain  = [4-byte big-endian length][JSON][zero padding to a multiple of 512 bytes]

            Nothing here can be read without the secret password.
            """;
}
