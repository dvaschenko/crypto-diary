package com.company.diary.doc;

import com.company.diary.entity.User;
import com.company.diary.vault.VaultLockedException;
import com.company.diary.vault.VaultService;
import com.company.diary.vault.VaultStateChangedEvent;
import io.jmix.core.security.CurrentAuthentication;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The opened diary of each user, in memory: loaded once after "Open", dropped on "Hide all".
 * Shared by all tabs of the user, like the key.
 */
@Component
public class DiaryCache {

    private record Opened(Map<UUID, DiaryDoc> docs, List<UUID> broken) {
    }

    private final DocumentService documents;
    private final DocumentCodec codec;
    private final VaultService vaultService;
    private final CurrentAuthentication currentAuthentication;
    private final Map<UUID, Opened> opened = new ConcurrentHashMap<>();

    public DiaryCache(final DocumentService documents, final DocumentCodec codec, final VaultService vaultService,
                      final CurrentAuthentication currentAuthentication) {
        this.documents = documents;
        this.codec = codec;
        this.vaultService = vaultService;
        this.currentAuthentication = currentAuthentication;
    }

    public List<EntryDoc> entries() {
        return of(EntryDoc.class);
    }

    public List<MoodDoc> moods() {
        return of(MoodDoc.class);
    }

    public List<TemplateDoc> templates() {
        return of(TemplateDoc.class);
    }

    public List<TagDoc> tags() {
        return of(TagDoc.class);
    }

    public List<UUID> broken() {
        return List.copyOf(current().broken());
    }

    /** A copy: changes stay with the caller until {@link #save}. */
    public <T extends DiaryDoc> Optional<T> find(final UUID id, final Class<T> type) {
        DiaryDoc doc = current().docs().get(id);
        return type.isInstance(doc) ? Optional.of(codec.copy(type.cast(doc))) : Optional.empty();
    }

    /**
     * Saves the document; while the diary is open it also becomes visible here. A copy older than the
     * cached document (changed in another tab or device meanwhile) is refused.
     */
    public <T extends DiaryDoc> T save(final T doc) {
        Opened o = vaultService.isUnlocked() ? opened.get(userId()) : null;
        if (o == null) {
            return documents.save(doc);
        }
        synchronized (o) {
            DiaryDoc cached = doc.getId() == null ? null : o.docs().get(doc.getId());
            if (cached != null && doc.getUpdatedAt() != null && cached.getUpdatedAt() != null
                    && !cached.getUpdatedAt().isEqual(doc.getUpdatedAt())) {
                throw new DocumentConflictException();
            }
            T saved = documents.save(doc);
            o.docs().put(saved.getId(), codec.copy(saved));
            return saved;
        }
    }

    public void delete(final UUID id) {
        documents.delete(id);
        Opened o = opened.get(userId());
        if (o != null) {
            o.docs().remove(id);
            o.broken().remove(id);
        }
    }

    @EventListener
    public void onVaultStateChanged(final VaultStateChangedEvent event) {
        if (event.isLocked()) {
            opened.remove(event.getUserId());
        }
    }

    private <T extends DiaryDoc> List<T> of(final Class<T> type) {
        return current().docs().values().stream()
                .filter(type::isInstance)
                .map(type::cast)
                .map(codec::copy)
                .sorted(Comparator.comparing(DiaryDoc::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    private Opened current() {
        if (!vaultService.isUnlocked()) {
            opened.remove(userId());
            throw new VaultLockedException();
        }
        return opened.computeIfAbsent(userId(), id -> {
            LoadedDocs loaded = documents.loadAll();
            Map<UUID, DiaryDoc> docs = new ConcurrentHashMap<>();
            loaded.docs().forEach(d -> docs.put(d.getId(), d));
            return new Opened(docs, new java.util.concurrent.CopyOnWriteArrayList<>(loaded.broken()));
        });
    }

    private UUID userId() {
        return ((User) currentAuthentication.getUser()).getId();
    }
}
