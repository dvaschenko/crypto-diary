package com.company.diary.user;

import com.company.diary.doc.DocumentService;
import com.company.diary.doc.TagDoc;
import com.company.diary.entity.User;
import com.company.diary.security.DiaryOwnRowsRole;
import com.company.diary.security.DiaryUserRole;
import com.company.diary.test_support.DiaryTestUsers;
import com.company.diary.vault.VaultService;
import io.jmix.core.DataManager;
import io.jmix.core.DeletePolicyException;
import io.jmix.core.UnconstrainedDataManager;
import io.jmix.core.security.SystemAuthenticator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;


import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class UserDeletionTest {

    static final String USER = "userdel-u";

    @Autowired
    DataManager dataManager;
    @Autowired
    UnconstrainedDataManager unconstrained;
    @Autowired
    VaultService vaultService;
    @Autowired
    DocumentService documents;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    DiaryTestUsers users;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        users.create(USER, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
    }

    @AfterEach
    void tearDown() {
        String owner = "(select ID from USER_ where USERNAME = ?)";
        jdbc.update("delete from SEALED_DOCUMENT where OWNER_ID in " + owner, USER);
        jdbc.update("delete from USER_KEYS where USER_ID in " + owner, USER);
        users.removeAll(USER);
    }

    private TagDoc document() {
        TagDoc tag = new TagDoc();
        tag.setName("x");
        return documents.save(tag);
    }

    private void removeUser() {
        authenticator.runWithSystem(() ->
                unconstrained.remove(unconstrained.load(User.class).query("e.username = ?1", USER).one()));
    }

    private int users() {
        return jdbc.queryForObject("select count(*) from USER_ where USERNAME = ?", Integer.class, USER);
    }

    @Test
    void userWithDiaryDataIsNotDeleted() {
        authenticator.withUser(USER, () -> {
            vaultService.setup("pw".toCharArray());
            return document();
        });
        assertThatThrownBy(this::removeUser).isInstanceOf(DeletePolicyException.class);
        assertThat(users()).isEqualTo(1);
    }

    @Test
    void userWithEmptyDiaryIsDeletedWithKeys() {
        authenticator.withUser(USER, () -> {
            vaultService.setup("pw".toCharArray());
            vaultService.lock();
            return null;
        });
        removeUser();
        assertThat(users()).isZero();
        assertThat(jdbc.queryForObject("select count(*) from USER_KEYS k where not exists "
                + "(select 1 from USER_ u where u.ID = k.USER_ID)", Integer.class)).isZero();
    }
}
