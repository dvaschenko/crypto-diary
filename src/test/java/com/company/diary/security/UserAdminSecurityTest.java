package com.company.diary.security;

import com.company.diary.entity.User;
import com.company.diary.test_support.DiaryTestUsers;
import io.jmix.core.DataManager;
import io.jmix.core.SaveContext;
import io.jmix.core.UnconstrainedDataManager;
import io.jmix.core.security.SystemAuthenticator;
import io.jmix.securitydata.entity.RoleAssignmentEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class UserAdminSecurityTest {

    static final String PREFIX = "uadm-";
    static final String MANAGER = PREFIX + "manager";
    static final String PLAIN = PREFIX + "plain";
    static final String DIARIST = PREFIX + "diarist";
    static final String BOSS = PREFIX + "boss";

    @Autowired
    DataManager dataManager;
    @Autowired
    UnconstrainedDataManager unconstrained;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    DiaryTestUsers users;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        users.create(MANAGER, UserAdminRole.CODE, UserAdminRowsRole.CODE);
        users.create(PLAIN);
        users.create(DIARIST, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
        users.create(BOSS, FullAccessRole.CODE);
    }

    @AfterEach
    void tearDown() {
        users.removeAll(PREFIX);
    }

    private RoleAssignmentEntity assignment(String username, String code, String type) {
        RoleAssignmentEntity ra = dataManager.create(RoleAssignmentEntity.class);
        ra.setUsername(username);
        ra.setRoleCode(code);
        ra.setRoleType(type);
        return ra;
    }

    private List<String> activeRoles(String username) {
        return jdbc.queryForList("select ROLE_CODE from SEC_ROLE_ASSIGNMENT where USERNAME = ? and DELETE_TS is null",
                String.class, username);
    }

    @Test
    void userAdminCanGrantDiaryRoles() {
        authenticator.withUser(MANAGER, () -> dataManager.save(new SaveContext()
                .saving(assignment(PLAIN, DiaryUserRole.CODE, "resource"))
                .saving(assignment(PLAIN, DiaryOwnRowsRole.CODE, "row_level"))));
        assertThat(activeRoles(PLAIN)).contains(DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
    }

    @Test
    void userAdminCannotGrantFullAccessOrUserAdmin() {
        assertThatThrownBy(() -> authenticator.withUser(MANAGER,
                () -> dataManager.save(assignment(MANAGER, FullAccessRole.CODE, "resource"))));
        assertThatThrownBy(() -> authenticator.withUser(MANAGER,
                () -> dataManager.save(assignment(PLAIN, UserAdminRole.CODE, "resource"))));
        assertThat(activeRoles(MANAGER)).doesNotContain(FullAccessRole.CODE);
        assertThat(activeRoles(PLAIN)).doesNotContain(UserAdminRole.CODE);
    }

    @Test
    void userAdminCannotTouchPrivilegedUsers() {
        User boss = unconstrained.load(User.class).query("e.username = ?1", BOSS).one();
        boss.setFirstName("hijacked");
        assertThatThrownBy(() -> authenticator.withUser(MANAGER, () -> dataManager.save(boss)));
        RoleAssignmentEntity bossRole = unconstrained.load(RoleAssignmentEntity.class)
                .query("e.username = ?1 and e.roleCode = ?2", BOSS, FullAccessRole.CODE).one();
        assertThatThrownBy(() -> authenticator.withUser(MANAGER, () -> {
            dataManager.remove(bossRole);
            return null;
        }));
        assertThat(activeRoles(BOSS)).contains(FullAccessRole.CODE);
        assertThat(jdbc.queryForObject("select FIRST_NAME from USER_ where USERNAME = ?", String.class, BOSS))
                .isNotEqualTo("hijacked");
    }

    @Test
    void userAdminCanEditOrdinaryUsers() {
        User plain = unconstrained.load(User.class).query("e.username = ?1", PLAIN).one();
        plain.setFirstName("Иван");
        authenticator.withUser(MANAGER, () -> dataManager.save(plain));
        assertThat(jdbc.queryForObject("select FIRST_NAME from USER_ where USERNAME = ?", String.class, PLAIN))
                .isEqualTo("Иван");
    }

    @Test
    void diaryUserWithoutOwnRowsRejectedForEveryone() {
        // without the row-level role a diary user would read every diary
        assertThatThrownBy(() -> authenticator.withSystem(
                () -> unconstrained.save(assignment(PLAIN, DiaryUserRole.CODE, "resource"))));
        assertThat(activeRoles(PLAIN)).doesNotContain(DiaryUserRole.CODE);

        RoleAssignmentEntity ownRows = unconstrained.load(RoleAssignmentEntity.class)
                .query("e.username = ?1 and e.roleCode = ?2", DIARIST, DiaryOwnRowsRole.CODE).one();
        assertThatThrownBy(() -> authenticator.withUser(MANAGER, () -> {
            dataManager.remove(ownRows);
            return null;
        }));
        assertThatThrownBy(() -> authenticator.withSystem(() -> {
            unconstrained.remove(ownRows);
            return null;
        }));
        assertThat(activeRoles(DIARIST)).contains(DiaryOwnRowsRole.CODE);
    }
}
