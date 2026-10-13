package com.company.diary.test_support;

import com.company.diary.entity.User;
import com.company.diary.security.UiMinimalRole;
import io.jmix.core.SaveContext;
import io.jmix.core.UnconstrainedDataManager;
import io.jmix.core.security.SystemAuthenticator;
import io.jmix.securitydata.entity.RoleAssignmentEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class DiaryTestUsers {

    private final UnconstrainedDataManager dataManager;
    private final PasswordEncoder passwordEncoder;
    private final SystemAuthenticator systemAuthenticator;

    public DiaryTestUsers(final UnconstrainedDataManager dataManager, final PasswordEncoder passwordEncoder,
                          final SystemAuthenticator systemAuthenticator) {
        this.dataManager = dataManager;
        this.passwordEncoder = passwordEncoder;
        this.systemAuthenticator = systemAuthenticator;
    }

    /** Creates a user with the given resource and row-level role codes (row-level codes end with "-rows"). */
    public User create(final String username, final String... roleCodes) {
        return systemAuthenticator.withSystem(() -> doCreate(username, roleCodes));
    }

    private User doCreate(final String username, final String... roleCodes) {
        User user = dataManager.create(User.class);
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode("pass"));
        // one save: a diary user must never exist without its row-level role
        SaveContext ctx = new SaveContext().saving(user).saving(assignment(username, UiMinimalRole.CODE));
        for (String code : roleCodes) {
            ctx.saving(assignment(username, code));
        }
        dataManager.save(ctx);
        return user;
    }

    private RoleAssignmentEntity assignment(final String username, final String code) {
        RoleAssignmentEntity ra = dataManager.create(RoleAssignmentEntity.class);
        ra.setUsername(username);
        ra.setRoleCode(code);
        ra.setRoleType(code.endsWith("-rows") ? "row_level" : "resource");
        return ra;
    }

    public void removeAll(final String usernamePrefix) {
        systemAuthenticator.runWithSystem(() -> doRemoveAll(usernamePrefix));
    }

    private void doRemoveAll(final String usernamePrefix) {
        SaveContext ctx = new SaveContext();
        dataManager.load(RoleAssignmentEntity.class)
                .query("e.username like ?1", usernamePrefix + "%").list()
                .forEach(ctx::removing);
        dataManager.load(User.class)
                .query("e.username like ?1", usernamePrefix + "%").list()
                .forEach(ctx::removing);
        dataManager.save(ctx);
    }
}
