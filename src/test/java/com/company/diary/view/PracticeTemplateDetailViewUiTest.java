package com.company.diary.view;

import com.company.diary.DiaryApplication;
import com.company.diary.entity.PracticeColumn;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.view.practice.PracticeTemplateDetailView;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.textfield.TextField;
import io.jmix.core.DataManager;
import io.jmix.core.FetchPlan;
import io.jmix.core.security.SystemAuthenticator;
import io.jmix.flowui.ViewNavigators;
import io.jmix.flowui.component.textfield.TypedTextField;
import io.jmix.flowui.testassist.FlowuiTestAssistConfiguration;
import io.jmix.flowui.testassist.UiTest;
import io.jmix.flowui.testassist.UiTestUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@UiTest
@SpringBootTest(classes = {DiaryApplication.class, FlowuiTestAssistConfiguration.class})
@ActiveProfiles("test")
class PracticeTemplateDetailViewUiTest {

    @Autowired
    ViewNavigators viewNavigators;
    @Autowired
    DataManager dataManager;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    SystemAuthenticator authenticator;

    @BeforeEach
    void setUp() {
        authenticator.begin("admin");
    }

    @AfterEach
    void tearDown() {
        jdbc.update("delete from PRACTICE_TEMPLATE where OWNER_ID = (select ID from USER_ where USERNAME = 'admin')");
        authenticator.end();
    }

    private PracticeTemplateDetailView openNew() {
        viewNavigators.detailView(UiTestUtils.getCurrentView(), PracticeTemplate.class).newEntity().navigate();
        return UiTestUtils.getCurrentView();
    }

    @SuppressWarnings("unchecked")
    private void setName(PracticeTemplateDetailView view, String name) {
        ((TypedTextField<String>) UiTestUtils.getComponent(view, "nameField")).setValue(name);
    }

    @Test
    void createsTemplateWithColumns() {
        PracticeTemplateDetailView view = openNew();
        setName(view, "Моя практика");
        UiTestUtils.<TextField>getComponent(view, "column-0-title").setValue("Что было");
        UiTestUtils.<Button>getComponent(view, "addColumnButton").click();
        UiTestUtils.<TextField>getComponent(view, "column-1-title").setValue("Что понял");
        UiTestUtils.<TextField>getComponent(view, "column-1-hint").setValue("одна мысль");
        UiTestUtils.<Button>getComponent(view, "saveAndCloseButton").click();

        PracticeTemplate saved = dataManager.load(PracticeTemplate.class).query("e.name = 'Моя практика'")
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("columns", FetchPlan.BASE)).one();
        assertThat(saved.getColumns()).extracting(PracticeColumn::getTitle).containsExactly("Что было", "Что понял");
        assertThat(saved.getColumns().get(1).getHint()).isEqualTo("одна мысль");
        assertThat(saved.getRowCount()).isNull();
    }

    @Test
    void invalidTemplateStaysOpen() {
        PracticeTemplateDetailView view = openNew();
        setName(view, "Без колонок");
        UiTestUtils.<Button>getComponent(view, "column-0-archive").click(); // the only column
        UiTestUtils.<Button>getComponent(view, "saveAndCloseButton").click();

        assertThat((Object) UiTestUtils.getCurrentView()).isSameAs(view);
        assertThat(jdbc.queryForObject("select count(*) from PRACTICE_TEMPLATE where NAME = 'Без колонок'",
                Integer.class)).isZero();
    }

    @Test
    void blankColumnsAreIgnored() {
        PracticeTemplateDetailView view = openNew();
        setName(view, "С пустой колонкой");
        UiTestUtils.<TextField>getComponent(view, "column-0-title").setValue("Единственная");
        UiTestUtils.<Button>getComponent(view, "addColumnButton").click(); // left empty
        UiTestUtils.<Button>getComponent(view, "saveAndCloseButton").click();

        PracticeTemplate saved = dataManager.load(PracticeTemplate.class).query("e.name = 'С пустой колонкой'")
                .fetchPlan(fp -> fp.addFetchPlan(FetchPlan.BASE).add("columns", FetchPlan.BASE)).one();
        assertThat(saved.getColumns()).extracting(PracticeColumn::getTitle).containsExactly("Единственная");
    }

    @Test
    void columnFieldsLimitedToColumnLength() {
        PracticeTemplateDetailView view = openNew();
        assertThat(UiTestUtils.<TextField>getComponent(view, "column-0-title").getMaxLength()).isEqualTo(255);
        assertThat(UiTestUtils.<TextField>getComponent(view, "column-0-hint").getMaxLength()).isEqualTo(255);
    }
}
