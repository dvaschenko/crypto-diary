package com.company.diary.entry;

import com.company.diary.entity.Entry;
import com.company.diary.entity.PracticeTemplate;
import io.jmix.core.DataManager;
import io.jmix.core.FetchPlan;
import io.jmix.core.security.CurrentAuthentication;
import com.company.diary.entity.User;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Searches the current user's entries by title and by open (unlocked) blocks, with period/kind/template filters.
 */
@Service
public class EntrySearchService {

    private final DataManager dataManager;
    private final CurrentAuthentication currentAuthentication;

    public EntrySearchService(final DataManager dataManager, final CurrentAuthentication currentAuthentication) {
        this.dataManager = dataManager;
        this.currentAuthentication = currentAuthentication;
    }

    public List<Entry> search(@Nullable final String query, final int firstResult, final int maxResults) {
        return search(EntryFilter.of(query), firstResult, maxResults);
    }

    public List<Entry> search(final EntryFilter filter, final int firstResult, final int maxResults) {
        List<String> where = new ArrayList<>();
        Map<String, Object> params = new HashMap<>();
        String q = filter.query() == null ? "" : filter.query().strip().toLowerCase();
        if (!q.isEmpty()) {
            where.add("""
                    (lower(e.title) like :q
                     or exists (select b from Block b where b.entry = e
                                and b.content.locked = false and lower(b.content.plain) like :q))""");
            params.put("q", "%" + q + "%");
        }
        if (filter.from() != null) {
            where.add("e.entryDate >= :from");
            params.put("from", filter.from());
        }
        if (filter.to() != null) {
            where.add("e.entryDate <= :to");
            params.put("to", filter.to());
        }
        if (filter.kind() != null) {
            where.add("e.kind = :kind");
            params.put("kind", filter.kind().getId());
        }
        if (filter.template() != null) {
            where.add("e.template = :template");
            params.put("template", filter.template());
        }
        String jpql = "select e from Entry e"
                + (where.isEmpty() ? "" : " where " + String.join(" and ", where))
                + " order by e.entryDate desc, e.createdDate desc";
        return dataManager.load(Entry.class)
                .query(jpql)
                .parameters(params)
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("blocks", FetchPlan.BASE))
                .firstResult(firstResult)
                .maxResults(maxResults)
                .list();
    }

    /**
     * Templates the current user has entries for. Row-level rules apply to the loaded template, not to the
     * entries in the subquery, so the owner condition is explicit.
     */
    public List<PracticeTemplate> usedTemplates() {
        User me = (User) currentAuthentication.getUser();
        return dataManager.load(PracticeTemplate.class)
                .query("select t from PracticeTemplate t where exists "
                        + "(select e from Entry e where e.template = t and e.owner.id = :me)")
                .parameter("me", me.getId())
                .list();
    }
}
