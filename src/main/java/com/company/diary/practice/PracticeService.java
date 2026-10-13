package com.company.diary.practice;

import com.company.diary.entity.PracticeColumn;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.entity.User;
import io.jmix.core.DataManager;
import io.jmix.core.FetchMode;
import io.jmix.core.FetchPlan;
import io.jmix.core.FluentLoader;
import io.jmix.core.Messages;
import io.jmix.core.security.CurrentAuthentication;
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

    public PracticeService(final DataManager dataManager, final Messages messages,
                           final CurrentAuthentication currentAuthentication) {
        this.dataManager = dataManager;
        this.messages = messages;
        this.currentAuthentication = currentAuthentication;
    }

    public List<PracticeTemplate> library(final PracticeTab tab) {
        String where = switch (tab) {
            case BUILT_IN -> "e.builtIn = true";
            case SHARED -> "e.shared = true and e.builtIn = false and e.owner.id <> :me";
            // private templates are sealed documents, see the diary cache
            case MINE -> throw new IllegalArgumentException("Private templates are not entities");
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

    private User currentUser() {
        return (User) currentAuthentication.getUser();
    }
}
