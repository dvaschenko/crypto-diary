package com.company.diary.practice;

import com.company.diary.entity.PracticeColumn;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.security.DiaryOwnRowsRole;
import com.company.diary.security.DiaryUserRole;
import com.company.diary.test_support.DiaryTestUsers;
import io.jmix.core.DataManager;
import io.jmix.core.security.SystemAuthenticator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class PracticeTemplateValidationTest {

    static final String PREFIX = "tpl-valid-";

    @Autowired
    DataManager dataManager;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    DiaryTestUsers users;
    @Autowired
    JdbcTemplate jdbc;

    String user = PREFIX + "u";

    @BeforeEach
    void setUp() {
        users.create(user, DiaryUserRole.CODE, DiaryOwnRowsRole.CODE);
    }

    @AfterEach
    void tearDown() {
        jdbc.update("delete from PRACTICE_TEMPLATE where OWNER_ID in (select ID from USER_ where USERNAME like ?)",
                PREFIX + "%");
        users.removeAll(PREFIX);
    }

    private int templates() {
        return jdbc.queryForObject("select count(*) from PRACTICE_TEMPLATE where OWNER_ID in "
                + "(select ID from USER_ where USERNAME like ?)", Integer.class, PREFIX + "%");
    }

    @Test
    void templateWithoutColumnsRejected() {
        assertThatThrownBy(() -> authenticator.withUser(user, () -> {
            PracticeTemplate t = dataManager.create(PracticeTemplate.class);
            t.setName("empty");
            return dataManager.save(t);
        })).hasStackTraceContaining("template.noColumns");
        assertThat(templates()).isZero();
    }

    @Test
    void zeroRowsRejected() {
        assertThatThrownBy(() -> authenticator.withUser(user, () -> {
            PracticeTemplate t = dataManager.create(PracticeTemplate.class);
            t.setName("zero");
            t.setRowCount(0);
            PracticeColumn c = dataManager.create(PracticeColumn.class);
            c.setTemplate(t);
            c.setPosition(0);
            c.setTitle("c");
            return dataManager.save(t, c);
        })).hasStackTraceContaining("template.badRows");
        assertThat(templates()).isZero();
    }

    @Test
    void blankNameRejected() {
        assertThatThrownBy(() -> authenticator.withUser(user, () -> {
            PracticeTemplate t = dataManager.create(PracticeTemplate.class);
            t.setName("  ");
            PracticeColumn c = dataManager.create(PracticeColumn.class);
            c.setTemplate(t);
            c.setPosition(0);
            c.setTitle("c");
            return dataManager.save(t, c);
        })).hasStackTraceContaining("template.noName");
        assertThat(templates()).isZero();
    }

    @Test
    void archivingLastColumnRejected() {
        PracticeColumn saved = authenticator.withUser(user, () -> {
            PracticeTemplate t = dataManager.create(PracticeTemplate.class);
            t.setName("ok");
            PracticeColumn c = dataManager.create(PracticeColumn.class);
            c.setTemplate(t);
            c.setPosition(0);
            c.setTitle("c");
            return dataManager.save(t, c).get(c);
        });
        saved.setArchived(true);
        assertThatThrownBy(() -> authenticator.withUser(user, () -> dataManager.save(saved)))
                .hasStackTraceContaining("template.noColumns");
    }

    @Test
    void tooManyRowsRejected() {
        assertThatThrownBy(() -> authenticator.withUser(user, () -> {
            PracticeTemplate t = dataManager.create(PracticeTemplate.class);
            t.setName("huge");
            t.setRowCount(PracticeTemplate.MAX_ROWS + 1);
            PracticeColumn c = dataManager.create(PracticeColumn.class);
            c.setTemplate(t);
            c.setPosition(0);
            c.setTitle("c");
            return dataManager.save(t, c);
        })).hasStackTraceContaining("template.badRows");
        assertThat(templates()).isZero();
    }
}
