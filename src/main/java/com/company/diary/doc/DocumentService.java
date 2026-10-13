package com.company.diary.doc;

import com.company.diary.crypto.CryptoService;
import com.company.diary.crypto.SealedBox;
import com.company.diary.entity.SealedDocument;
import com.company.diary.entity.User;
import com.company.diary.vault.VaultService;
import io.jmix.core.DataManager;
import io.jmix.core.UuidProvider;
import io.jmix.core.security.CurrentAuthentication;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * The current user's sealed documents. Saving needs only the public key (works while the diary is hidden);
 * loading needs the private key.
 */
@Service
public class DocumentService {

    private static final Logger log = LoggerFactory.getLogger(DocumentService.class);

    private final DataManager dataManager;
    private final CryptoService crypto;
    private final VaultService vaultService;
    private final DocumentCodec codec;
    private final CurrentAuthentication currentAuthentication;
    private final Clock clock;

    public DocumentService(final DataManager dataManager, final CryptoService crypto, final VaultService vaultService,
                           final DocumentCodec codec, final CurrentAuthentication currentAuthentication,
                           final Clock clock) {
        this.dataManager = dataManager;
        this.crypto = crypto;
        this.vaultService = vaultService;
        this.codec = codec;
        this.currentAuthentication = currentAuthentication;
        this.clock = clock;
    }

    /** Seals and stores the document (creating its id on first save). */
    public <T extends DiaryDoc> T save(final T doc) {
        User me = currentUser();
        OffsetDateTime now = OffsetDateTime.now(clock);
        if (doc.getId() == null) {
            doc.setId(UuidProvider.createUuid());
        }
        boolean isNew = doc.getCreatedAt() == null;
        doc.setCreatedAt(isNew ? now : doc.getCreatedAt());
        doc.setUpdatedAt(now);
        byte[] plain = codec.encode(doc);
        SealedBox box;
        try {
            box = crypto.seal(vaultService.publicKey(), plain, codec.aad(doc.getId(), me.getId()));
        } finally {
            Arrays.fill(plain, (byte) 0);
        }
        boolean savedBefore = !isNew;
        SealedDocument row = dataManager.load(SealedDocument.class).id(doc.getId()).optional()
                .orElseGet(() -> {
                    if (savedBefore) {
                        // erased, purged or panicked meanwhile: an old screen must not bring it back
                        throw new DocumentGoneException();
                    }
                    SealedDocument created = dataManager.create(SealedDocument.class);
                    created.setId(doc.getId());
                    created.setOwner(me);
                    return created;
                });
        row.setEphemeralKey(box.ephemeralKey());
        row.setNonce(box.nonce());
        row.setCipher(box.cipher());
        dataManager.save(row);
        return doc;
    }

    /** Opens every document of the user; ones that do not open are reported, not thrown. */
    public LoadedDocs loadAll() {
        UUID me = currentUser().getId();
        byte[] privateKey = vaultService.privateKey();
        try {
            List<DiaryDoc> docs = new ArrayList<>();
            List<UUID> broken = new ArrayList<>();
            for (SealedDocument row : dataManager.load(SealedDocument.class)
                    .query("e.owner.id = ?1", me).list()) {
                byte[] plain = null;
                try {
                    plain = crypto.open(privateKey, new SealedBox(row.getEphemeralKey(), row.getNonce(),
                            row.getCipher()), codec.aad(row.getId(), me));
                    DiaryDoc doc = codec.decode(plain);
                    if (!row.getId().equals(doc.getId())) {
                        throw new IllegalStateException("Document id mismatch");
                    }
                    docs.add(doc);
                } catch (RuntimeException e) {
                    // never log contents; the id is enough to find the row
                    log.warn("Document {} cannot be opened: {}", row.getId(), e.getClass().getSimpleName());
                    broken.add(row.getId());
                } finally {
                    if (plain != null) {
                        Arrays.fill(plain, (byte) 0);
                    }
                }
            }
            return new LoadedDocs(docs, broken);
        } finally {
            Arrays.fill(privateKey, (byte) 0);
        }
    }

    public void delete(final UUID id) {
        dataManager.load(SealedDocument.class).id(id).optional().ifPresentOrElse(dataManager::remove, () -> {
            throw new IllegalArgumentException("No such document");
        });
    }

    public long count() {
        // a value query would need read access to User attributes; ids of own rows are enough
        return dataManager.load(SealedDocument.class)
                .query("e.owner.id = ?1", currentUser().getId())
                .fetchPlan(fp -> fp.add("id"))
                .list().size();
    }

    private User currentUser() {
        return (User) currentAuthentication.getUser();
    }
}
