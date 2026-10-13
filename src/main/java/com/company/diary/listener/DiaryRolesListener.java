package com.company.diary.listener;

import com.company.diary.security.DiaryOwnRowsRole;
import com.company.diary.security.DiaryUserRole;
import io.jmix.core.UnconstrainedDataManager;
import io.jmix.core.event.EntityChangedEvent;
import io.jmix.securitydata.entity.RoleAssignmentEntity;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Row-level roles in Jmix only restrict: a diary user without {@code diary-own-rows} would read every diary.
 * So no change of role assignments may leave a {@code diary-user} without it — whoever makes the change.
 * Runs after the flush, inside the transaction: throwing rolls the change back.
 */
@Component
public class DiaryRolesListener {

    private final UnconstrainedDataManager dataManager;

    public DiaryRolesListener(final UnconstrainedDataManager dataManager) {
        this.dataManager = dataManager;
    }

    @EventListener
    public void onAssignmentChanged(final EntityChangedEvent<RoleAssignmentEntity> event) {
        List<String> unprotected = dataManager.loadValue("""
                        select ra.username from sec_RoleAssignmentEntity ra
                        where ra.roleCode = :diaryUser and not exists (
                            select r from sec_RoleAssignmentEntity r
                            where r.username = ra.username and r.roleCode = :ownRows)""", String.class)
                .parameter("diaryUser", DiaryUserRole.CODE)
                .parameter("ownRows", DiaryOwnRowsRole.CODE)
                .list();
        if (!unprotected.isEmpty()) {
            throw new IllegalStateException("Role " + DiaryUserRole.CODE + " requires " + DiaryOwnRowsRole.CODE
                    + ": " + unprotected);
        }
    }
}
