package com.company.diary.entry;

import com.company.diary.doc.BlockDoc;
import com.company.diary.doc.ColumnCopy;
import com.company.diary.doc.ColumnDoc;
import com.company.diary.doc.DiaryCache;
import com.company.diary.doc.EntryDoc;
import com.company.diary.doc.TemplateDoc;
import com.company.diary.doc.TemplateRef;
import com.company.diary.entity.BlockType;
import com.company.diary.entity.EntryKind;
import com.company.diary.entity.PracticeColumn;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.practice.PracticeService;
import io.jmix.core.security.CurrentAuthentication;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Entries and practices of the opened diary: everything works on the decrypted cache.
 */
@Service
public class EntryService {

    private static final int PREVIEW = 80;

    private final DiaryCache cache;
    private final PracticeService practiceService;
    private final CurrentAuthentication currentAuthentication;

    public EntryService(final DiaryCache cache, final PracticeService practiceService,
                        final CurrentAuthentication currentAuthentication) {
        this.cache = cache;
        this.practiceService = practiceService;
        this.currentAuthentication = currentAuthentication;
    }

    /** Newest first; search ignores case in titles, blocks and cells. */
    public List<EntryDoc> list(final EntryFilter filter) {
        String q = filter.query() == null ? "" : filter.query().strip().toLowerCase(Locale.ROOT);
        return cache.entries().stream()
                .filter(e -> e.isTrashed() == filter.trash())
                .filter(e -> filter.from() == null || !e.getDate().isBefore(filter.from()))
                .filter(e -> filter.to() == null || !e.getDate().isAfter(filter.to()))
                .filter(e -> filter.kind() == null || e.getKind() == filter.kind())
                .filter(e -> filter.templateKey() == null || filter.templateKey().equals(templateKey(e)))
                .filter(e -> q.isEmpty() || texts(e).anyMatch(t -> t.toLowerCase(Locale.ROOT).contains(q)))
                .sorted(Comparator.comparing(EntryDoc::getDate, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(EntryDoc::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    /** Templates the user has practices of: key → name. */
    public Map<String, String> usedTemplates() {
        Map<String, String> used = new LinkedHashMap<>();
        cache.entries().stream()
                .filter(e -> !e.isTrashed() && e.getTemplate() != null)
                .sorted(Comparator.comparing(e -> e.getTemplate().getName(), Comparator.nullsLast(String::compareTo)))
                .forEach(e -> used.putIfAbsent(templateKey(e), e.getTemplate().getName()));
        return used;
    }

    public String templateKey(final EntryDoc entry) {
        TemplateRef t = entry.getTemplate();
        if (t == null) {
            return null;
        }
        return t.getCode() != null ? "code:" + t.getCode() : "id:" + t.getId();
    }

    public EntryDoc newEntry() {
        EntryDoc entry = new EntryDoc();
        entry.setKind(EntryKind.FREE);
        entry.setDate(today());
        entry.getBlocks().add(BlockDoc.of(BlockType.PARAGRAPH, ""));
        return entry;
    }

    /** A practice from a built-in or shared (open) template; titles are copied in the current language. */
    public EntryDoc newPractice(final PracticeTemplate template) {
        TemplateRef ref = new TemplateRef();
        ref.setId(template.getId());
        ref.setCode(Boolean.TRUE.equals(template.getBuiltIn()) ? template.getCode() : null);
        ref.setName(practiceService.displayName(template));
        List<ColumnCopy> columns = new ArrayList<>();
        for (PracticeColumn c : practiceService.activeColumns(template)) {
            columns.add(ColumnCopy.of(practiceService.columnTitle(c), practiceService.columnHint(c)));
        }
        return practice(ref, columns, template.getRowCount());
    }

    /** A practice from a private template. */
    public EntryDoc newPractice(final TemplateDoc template) {
        TemplateRef ref = new TemplateRef();
        ref.setId(template.getId());
        ref.setName(template.getName());
        List<ColumnCopy> columns = template.getColumns().stream()
                .filter(c -> !c.isArchived())
                .map(c -> ColumnCopy.of(c.getTitle(), c.getHint()))
                .toList();
        return practice(ref, new ArrayList<>(columns), template.getRowCount());
    }

    /** Name shown in lists: the title, else the practice name. */
    public String displayTitle(final EntryDoc entry) {
        if (entry.getTitle() != null && !entry.getTitle().isBlank()) {
            return entry.getTitle();
        }
        return entry.getTemplate() != null ? Objects.toString(entry.getTemplate().getName(), "") : "";
    }

    public String preview(final EntryDoc entry) {
        return texts(entry)
                .filter(t -> !t.equals(entry.getTitle()))
                .filter(t -> !t.isBlank())
                .findFirst()
                .map(t -> t.length() > PREVIEW ? t.substring(0, PREVIEW) + "…" : t)
                .orElse("");
    }

    public void trash(final UUID id) {
        setTrashed(id, true);
    }

    public void restore(final UUID id) {
        setTrashed(id, false);
    }

    public void purgeTrash() {
        cache.entries().stream().filter(EntryDoc::isTrashed).map(EntryDoc::getId).toList().forEach(cache::delete);
    }

    /** Adds an empty row to a practice without a fixed row count. */
    public void addRow(final EntryDoc entry) {
        List<String> row = new ArrayList<>();
        entry.getColumns().forEach(c -> row.add(""));
        entry.getRows().add(row);
    }

    private void setTrashed(final UUID id, final boolean trashed) {
        cache.find(id, EntryDoc.class).ifPresent(e -> {
            e.setTrashed(trashed);
            cache.save(e);
        });
    }

    private EntryDoc practice(final TemplateRef ref, final List<ColumnCopy> columns, final Integer rowCount) {
        EntryDoc entry = new EntryDoc();
        entry.setKind(EntryKind.PRACTICE);
        entry.setDate(today());
        entry.setTemplate(ref);
        entry.setColumns(columns);
        entry.setRowCount(rowCount);
        int rows = rowCount != null ? rowCount : 1;
        for (int i = 0; i < rows; i++) {
            addRow(entry);
        }
        return entry;
    }

    private Stream<String> texts(final EntryDoc e) {
        return Stream.of(
                Stream.ofNullable(e.getTitle()),
                e.getBlocks().stream().map(BlockDoc::getText),
                e.getRows().stream().flatMap(List::stream)
        ).flatMap(s -> s).filter(Objects::nonNull);
    }

    private LocalDate today() {
        ZoneId zone = currentAuthentication.getTimeZone() != null
                ? currentAuthentication.getTimeZone().toZoneId() : ZoneId.systemDefault();
        return LocalDate.now(zone);
    }
}
