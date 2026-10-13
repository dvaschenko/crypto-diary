package com.company.diary.practice;

import com.company.diary.doc.ColumnDoc;
import com.company.diary.doc.DiaryCache;
import com.company.diary.doc.TemplateDoc;
import com.company.diary.entity.PracticeColumn;
import com.company.diary.entity.PracticeTemplate;
import io.jmix.core.DataManager;
import io.jmix.core.FetchPlan;
import io.jmix.core.Messages;
import io.jmix.core.SaveContext;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/**
 * Private practice templates (sealed documents) and their published open copies.
 */
@Service
public class TemplateService {

    private static final String MESSAGES = "com.company.diary.practice";

    private final DiaryCache cache;
    private final DataManager dataManager;
    private final PracticeService practiceService;
    private final Messages messages;

    public TemplateService(final DiaryCache cache, final DataManager dataManager,
                           final PracticeService practiceService, final Messages messages) {
        this.cache = cache;
        this.dataManager = dataManager;
        this.practiceService = practiceService;
        this.messages = messages;
    }

    /** A private, editable copy; built-in texts are written out in the current language. */
    public TemplateDoc copyToMine(final PracticeTemplate source) {
        TemplateDoc copy = new TemplateDoc();
        copy.setName(messages.formatMessage(MESSAGES, "copyName", practiceService.displayName(source)));
        copy.setDescription(practiceService.description(source));
        copy.setRowCount(source.getRowCount());
        for (PracticeColumn c : practiceService.activeColumns(source)) {
            ColumnDoc column = new ColumnDoc();
            column.setId(UUID.randomUUID());
            column.setTitle(practiceService.columnTitle(c));
            column.setHint(practiceService.columnHint(c));
            copy.getColumns().add(column);
        }
        return save(copy);
    }

    /** Validates and saves; a published template updates its open copy too. */
    public TemplateDoc save(final TemplateDoc template) {
        validate(template);
        TemplateDoc saved = cache.save(template);
        if (saved.getSharedCopyId() != null) {
            publish(saved);
        }
        return saved;
    }

    /** Publishes an open copy everyone in the installation can see. It is not encrypted. */
    public void share(final TemplateDoc template) {
        validate(template);
        publish(template);
        cache.save(template);
    }

    public void unshare(final TemplateDoc template) {
        removeCopy(template);
        template.setSharedCopyId(null);
        cache.save(template);
    }

    /** Entries filled from it keep their own copy of the columns. */
    public void delete(final TemplateDoc template) {
        removeCopy(template);
        cache.delete(template.getId());
    }

    private void validate(final TemplateDoc t) {
        if (t.getName() == null || t.getName().isBlank()) {
            throw new PracticeTemplateInvalidException("template.noName");
        }
        if (t.getColumns().stream().noneMatch(c -> !c.isArchived())) {
            throw new PracticeTemplateInvalidException("template.noColumns");
        }
        if (t.getRowCount() != null && (t.getRowCount() <= 0 || t.getRowCount() > PracticeTemplate.MAX_ROWS)) {
            throw new PracticeTemplateInvalidException("template.badRows");
        }
        t.setName(t.getName().strip());
    }

    private void publish(final TemplateDoc t) {
        PracticeTemplate copy = t.getSharedCopyId() == null ? null
                : dataManager.load(PracticeTemplate.class).id(t.getSharedCopyId())
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("columns", FetchPlan.BASE)
                        .add("owner", FetchPlan.INSTANCE_NAME))
                .optional().orElse(null);
        SaveContext context = new SaveContext();
        if (copy == null) {
            copy = dataManager.create(PracticeTemplate.class);
        } else {
            copy.getColumns().forEach(context::removing);
        }
        copy.setName(t.getName());
        copy.setDescription(t.getDescription());
        copy.setRowCount(t.getRowCount());
        copy.setShared(true);
        context.saving(copy);
        List<ColumnDoc> active = t.getColumns().stream().filter(c -> !c.isArchived()).toList();
        for (int i = 0; i < active.size(); i++) {
            PracticeColumn column = dataManager.create(PracticeColumn.class);
            column.setTemplate(copy);
            column.setPosition(i);
            column.setTitle(active.get(i).getTitle());
            column.setHint(active.get(i).getHint());
            context.saving(column);
        }
        PracticeTemplate saved = dataManager.save(context).get(copy);
        t.setSharedCopyId(saved.getId());
    }

    private void removeCopy(final TemplateDoc t) {
        if (t.getSharedCopyId() != null) {
            dataManager.load(PracticeTemplate.class).id(t.getSharedCopyId()).optional()
                    .ifPresent(dataManager::remove);
        }
    }
}
