package com.company.diary.entry;

import com.company.diary.entity.Entry;
import io.jmix.core.DataManager;
import io.jmix.core.FetchPlan;
import io.jmix.core.FluentLoader;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Searches the current user's entries by title and by open (unlocked) blocks.
 */
@Service
public class EntrySearchService {

    private final DataManager dataManager;

    public EntrySearchService(final DataManager dataManager) {
        this.dataManager = dataManager;
    }

    public List<Entry> search(@Nullable final String query, final int firstResult, final int maxResults) {
        String q = query == null ? "" : query.strip().toLowerCase();
        FluentLoader.ByQuery<Entry> loader = q.isEmpty()
                ? dataManager.load(Entry.class)
                        .query("select e from Entry e order by e.entryDate desc, e.createdDate desc")
                : dataManager.load(Entry.class).query("""
                        select e from Entry e
                        where lower(e.title) like :q
                           or exists (select b from Block b where b.entry = e
                                      and b.content.locked = false and lower(b.content.plain) like :q)
                        order by e.entryDate desc, e.createdDate desc""")
                .parameter("q", "%" + q + "%");
        return loader
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("blocks", FetchPlan.BASE))
                .firstResult(firstResult)
                .maxResults(maxResults)
                .list();
    }
}
