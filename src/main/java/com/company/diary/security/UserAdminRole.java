package com.company.diary.security;

import com.company.diary.entity.User;
import io.jmix.security.model.EntityAttributePolicyAction;
import io.jmix.security.model.EntityPolicyAction;
import io.jmix.security.role.annotation.EntityAttributePolicy;
import io.jmix.security.role.annotation.EntityPolicy;
import io.jmix.security.role.annotation.ResourceRole;
import io.jmix.securityflowui.role.annotation.MenuPolicy;
import io.jmix.securityflowui.role.annotation.ViewPolicy;

/**
 * Manages users of the instance; has no access to anyone's diary.
 */
@ResourceRole(name = "User administration", code = UserAdminRole.CODE)
public interface UserAdminRole {

    String CODE = "user-admin";

    @EntityPolicy(entityClass = User.class, actions = EntityPolicyAction.ALL)
    @EntityAttributePolicy(entityClass = User.class, attributes = "*", action = EntityAttributePolicyAction.MODIFY)
    @EntityPolicy(entityName = "sec_RoleAssignmentEntity", actions = EntityPolicyAction.ALL)
    @EntityAttributePolicy(entityName = "sec_RoleAssignmentEntity", attributes = "*",
            action = EntityAttributePolicyAction.MODIFY)
    @ViewPolicy(viewIds = {"User.list", "User.detail", "roleAssignmentView", "changePasswordView",
            "resetPasswordView", "sec_ResourceRoleModel.lookup", "sec_RowLevelRoleModel.lookup"})
    @MenuPolicy(menuIds = "User.list")
    void users();
}
