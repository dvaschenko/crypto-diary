package com.company.diary.security;

import com.company.diary.entity.User;
import io.jmix.core.EntityStates;
import io.jmix.securitydata.entity.RoleAssignmentEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Checks for {@link UserAdminRowsRole}. Like {@link DiaryOwnership}, existing rows are judged by what is
 * stored in the database, not by what the caller put into the instance.
 */
@Component
public class UserAdminGuard {

    public static final Set<String> ASSIGNABLE = Set.of(UiMinimalRole.CODE, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);

    private final EntityStates entityStates;
    private final JdbcTemplate jdbc;

    public UserAdminGuard(final EntityStates entityStates, final JdbcTemplate jdbc) {
        this.entityStates = entityStates;
        this.jdbc = jdbc;
    }

    public boolean canChange(final RoleAssignmentEntity ra) {
        if (!ASSIGNABLE.contains(ra.getRoleCode()) || !ordinary(ra.getUsername())) {
            return false;
        }
        if (entityStates.isNew(ra)) {
            return true;
        }
        List<String> stored = jdbc.queryForList(
                "select USERNAME from SEC_ROLE_ASSIGNMENT where ID = ? and ROLE_CODE in (?, ?, ?)", String.class,
                ra.getId(), UiMinimalRole.CODE, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
        return !stored.isEmpty() && ordinary(stored.get(0));
    }

    public boolean canChange(final User user) {
        if (!ordinary(user.getUsername())) {
            return false;
        }
        List<String> stored = jdbc.queryForList("select USERNAME from USER_ where ID = ?", String.class,
                (UUID) user.getId());
        return stored.isEmpty() || ordinary(stored.get(0));
    }

    /** Holds no roles beyond the assignable ones. */
    private boolean ordinary(final String username) {
        List<String> roles = jdbc.queryForList(
                "select ROLE_CODE from SEC_ROLE_ASSIGNMENT where USERNAME = ? and DELETE_TS is null",
                String.class, username);
        return ASSIGNABLE.containsAll(roles);
    }
}
