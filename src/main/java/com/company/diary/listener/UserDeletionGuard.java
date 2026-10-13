package com.company.diary.listener;

import com.company.diary.entity.User;
import io.jmix.core.DeletePolicyException;
import io.jmix.core.datastore.AbstractDataStore;
import io.jmix.core.DataStore;
import io.jmix.core.datastore.DataStoreCustomizer;
import io.jmix.core.datastore.DataStoreEntityDeletingEvent;
import io.jmix.core.datastore.DataStoreEventListener;
import io.jmix.eclipselink.impl.JpaDataStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * A user with a diary (any sealed document, or a shared template copy) is not deleted: the user erases
 * the diary in Settings first. Jmix delete policies ({@code @OnDeleteInverse}) run only for soft-deletable
 * entities and User is not one, so the check hooks into the data store: after {@code remove}, before the
 * flush, when database cascades have not happened yet. Keys of a user with an empty diary go via FK cascade.
 */
@Component
public class UserDeletionGuard implements DataStoreCustomizer, DataStoreEventListener {

    private static final String LIVE_DATA = """
            select (select count(*) from SEALED_DOCUMENT where OWNER_ID = ?)
                 + (select count(*) from PRACTICE_TEMPLATE where OWNER_ID = ? and BUILT_IN = false)""";

    private final JdbcTemplate jdbc;

    public UserDeletionGuard(final JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void customize(final DataStore dataStore) {
        if (dataStore instanceof JpaDataStore jpa) {
            ((AbstractDataStore) jpa).registerInterceptor(this);
        }
    }

    @Override
    public void entityDeleting(final DataStoreEntityDeletingEvent event) {
        for (Object entity : event.getEntities()) {
            if (entity instanceof User user) {
                Integer live = jdbc.queryForObject(LIVE_DATA, Integer.class, user.getId(), user.getId());
                if (live != null && live > 0) {
                    throw new DeletePolicyException("User", "SealedDocument");
                }
            }
        }
    }

    @Override
    public int getOrder() {
        return 0;
    }
}
