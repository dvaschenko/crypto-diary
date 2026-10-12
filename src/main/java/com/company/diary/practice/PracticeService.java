package com.company.diary.practice;

import com.company.diary.entity.PracticeColumn;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.entity.User;
import io.jmix.core.DataManager;
import io.jmix.core.FetchMode;
import io.jmix.core.FetchPlan;
import io.jmix.core.FluentLoader;
import io.jmix.core.Messages;
import io.jmix.core.SaveContext;
import io.jmix.core.security.CurrentAuthentication;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;

/**
 * The practice library: built-in, shared and own templates.
 */
@Service
public class PracticeService {

    private static final String MESSAGES = "com.company.diary.practice";

    private final DataManager dataManager;
    private final Messages messages;
    private final CurrentAuthentication currentAuthentication;
    private final JdbcTemplate jdbc;

    public PracticeService(final DataManager dataManager, final Messages messages,
                           final CurrentAuthentication currentAuthentication, final JdbcTemplate jdbc) {
        this.dataManager = dataManager;
        this.messages = messages;
        this.currentAuthentication = currentAuthentication;
        this.jdbc = jdbc;
    }

    public List<PracticeTemplate> library(final PracticeTab tab) {
        String where = switch (tab) {
            case BUILT_IN -> "e.builtIn = true";
            case SHARED -> "e.shared = true and e.builtIn = false and e.owner.id <> :me";
            case MINE -> "e.builtIn = false and e.owner.id = :me";
        };
        FluentLoader.ByQuery<PracticeTemplate> loader = dataManager.load(PracticeTemplate.class)
                .query("select e from PracticeTemplate e where e.archived = false and " + where
                        + " order by e.createdDate, e.code");
        if (tab != PracticeTab.BUILT_IN) {
            loader = loader.parameter("me", currentUser().getId());
        }
        return loader
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE)
                        .add("columns", FetchPlan.BASE)
                        // built-ins have no owner: a joined fetch would drop them, so load owners separately
                        .add("owner", FetchPlan.INSTANCE_NAME, FetchMode.BATCH))
                .list();
    }

    public String displayName(final PracticeTemplate template) {
        return Boolean.TRUE.equals(template.getBuiltIn())
                ? messages.getMessage(MESSAGES, template.getCode() + ".name")
                : template.getName();
    }

    public String description(final PracticeTemplate template) {
        return Boolean.TRUE.equals(template.getBuiltIn())
                ? messages.getMessage(MESSAGES, template.getCode() + ".description")
                : template.getDescription();
    }

    public String columnTitle(final PracticeColumn column) {
        return column.getCode() != null ? messages.getMessage(MESSAGES, column.getCode()) : column.getTitle();
    }

    public String columnHint(final PracticeColumn column) {
        return column.getCode() != null ? messages.getMessage(MESSAGES, column.getCode() + ".hint")
                : column.getHint();
    }

    public List<PracticeColumn> activeColumns(final PracticeTemplate template) {
        return template.getColumns() == null ? List.of() : template.getColumns().stream()
                .filter(c -> !Boolean.TRUE.equals(c.getArchived()))
                .sorted(Comparator.comparing(PracticeColumn::getPosition))
                .toList();
    }

    /** A private, editable copy; built-in texts are written out in the current language. */
    public PracticeTemplate copyToMine(final PracticeTemplate source) {
        PracticeTemplate copy = dataManager.create(PracticeTemplate.class);
        copy.setName(messages.formatMessage(MESSAGES, "copyName", displayName(source)));
        copy.setDescription(description(source));
        copy.setRowCount(source.getRowCount());
        copy.setShared(false);
        SaveContext context = new SaveContext().saving(copy);
        int position = 0;
        for (PracticeColumn sourceColumn : activeColumns(source)) {
            PracticeColumn column = dataManager.create(PracticeColumn.class);
            column.setTemplate(copy);
            column.setPosition(position++);
            column.setTitle(columnTitle(sourceColumn));
            column.setHint(columnHint(sourceColumn));
            context.saving(column);
        }
        return dataManager.save(context).get(copy);
    }

    /**
     * Deletes a template nobody has filled in; otherwise archives it so existing answers keep their columns.
     *
     * @return true if deleted, false if archived
     */
    public boolean deleteOrArchive(final PracticeTemplate template) {
        Integer uses = jdbc.queryForObject("select count(*) from ENTRY where TEMPLATE_ID = ?", Integer.class,
                template.getId());
        PracticeTemplate fresh = dataManager.load(PracticeTemplate.class).id(template.getId()).one();
        if (uses != null && uses > 0) {
            fresh.setArchived(true);
            fresh.setShared(false);
            dataManager.save(fresh);
            return false;
        }
        dataManager.remove(fresh);
        return true;
    }

    private User currentUser() {
        return (User) currentAuthentication.getUser();
    }
}
