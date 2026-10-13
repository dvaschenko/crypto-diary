package com.company.diary.security;

import com.company.diary.entity.User;
import io.jmix.security.model.RowLevelBiPredicate;
import io.jmix.security.model.RowLevelPolicyAction;
import io.jmix.security.role.annotation.PredicateRowLevelPolicy;
import io.jmix.security.role.annotation.RowLevelRole;
import io.jmix.securitydata.entity.RoleAssignmentEntity;
import org.springframework.context.ApplicationContext;

/**
 * Goes together with {@link UserAdminRole}: a user admin manages ordinary diary users only.
 * Roles other than {@link UserAdminGuard#ASSIGNABLE} cannot be granted or taken away, and users holding
 * such roles (full access, other user admins) cannot be changed or deleted.
 */
@RowLevelRole(name = "User administration: ordinary users only", code = UserAdminRowsRole.CODE)
public interface UserAdminRowsRole {

    String CODE = "user-admin-rows";

    @PredicateRowLevelPolicy(entityClass = RoleAssignmentEntity.class,
            actions = {RowLevelPolicyAction.CREATE, RowLevelPolicyAction.UPDATE, RowLevelPolicyAction.DELETE})
    default RowLevelBiPredicate<RoleAssignmentEntity, ApplicationContext> assignments() {
        return (ra, context) -> context.getBean(UserAdminGuard.class).canChange(ra);
    }

    @PredicateRowLevelPolicy(entityClass = User.class,
            actions = {RowLevelPolicyAction.UPDATE, RowLevelPolicyAction.DELETE})
    default RowLevelBiPredicate<User, ApplicationContext> users() {
        return (user, context) -> context.getBean(UserAdminGuard.class).canChange(user);
    }
}
