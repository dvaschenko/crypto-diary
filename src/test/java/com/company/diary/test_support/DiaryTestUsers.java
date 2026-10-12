package com.company.diary.test_support;

import com.company.diary.entity.User;
import com.company.diary.security.UiMinimalRole;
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
        dataManager.save(user);
        assign(username, UiMinimalRole.CODE);
        for (String code : roleCodes) {
            assign(username, code);
        }
        return user;
    }

    private void assign(final String username, final String code) {
        RoleAssignmentEntity ra = dataManager.create(RoleAssignmentEntity.class);
        ra.setUsername(username);
        ra.setRoleCode(code);
        ra.setRoleType(code.endsWith("-rows") ? "row_level" : "resource");
        dataManager.save(ra);
    }

    public void removeAll(final String usernamePrefix) {
        systemAuthenticator.runWithSystem(() -> doRemoveAll(usernamePrefix));
    }

    private void doRemoveAll(final String usernamePrefix) {
        dataManager.load(RoleAssignmentEntity.class)
                .query("e.username like ?1", usernamePrefix + "%").list()
                .forEach(dataManager::remove);
        dataManager.load(User.class)
                .query("e.username like ?1", usernamePrefix + "%").list()
                .forEach(dataManager::remove);
    }
}
