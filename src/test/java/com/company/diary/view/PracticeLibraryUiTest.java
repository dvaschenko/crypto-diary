package com.company.diary.view;

import com.company.diary.DiaryApplication;
import com.company.diary.entity.EntryKind;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.practice.PracticeTab;
import com.company.diary.view.entry.EntryDetailView;
import com.company.diary.view.entry.EntryListView;
import com.company.diary.view.practice.PracticeLibraryView;
import com.vaadin.flow.component.button.Button;
import io.jmix.core.DataManager;
import io.jmix.core.security.SystemAuthenticator;
import io.jmix.flowui.ViewNavigators;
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
class PracticeLibraryUiTest {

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
        jdbc.update("delete from ENTRY where TEMPLATE_ID is not null and OWNER_ID = "
                + "(select ID from USER_ where USERNAME = 'admin')");
        jdbc.update("delete from PRACTICE_TEMPLATE where OWNER_ID = (select ID from USER_ where USERNAME = 'admin')");
        authenticator.end();
    }

    private PracticeTemplate warmup() {
        return dataManager.load(PracticeTemplate.class).query("e.code = 'warmup'").one();
    }

    private PracticeLibraryView openLibrary() {
        viewNavigators.view(UiTestUtils.getCurrentView(), PracticeLibraryView.class).navigate();
        return UiTestUtils.getCurrentView();
    }

    @Test
    void newPracticeFromListOpensLibrary() {
        viewNavigators.view(UiTestUtils.getCurrentView(), EntryListView.class).navigate();
        Button newPractice = UiTestUtils.getComponent(UiTestUtils.getCurrentView(), "newPracticeButton");
        newPractice.click();
        assertThat((Object) UiTestUtils.getCurrentView()).isInstanceOf(PracticeLibraryView.class);
    }

    @Test
    void builtInTabShowsAllFour() {
        PracticeLibraryView library = openLibrary();
        for (String code : new String[]{"warmup", "morning-pages", "gratitude", "life-wheel"}) {
            PracticeTemplate t = dataManager.load(PracticeTemplate.class).query("e.code = ?1", code).one();
            assertThat(UiTestUtils.<com.vaadin.flow.component.html.Div>getComponent(library, "card-" + t.getId()).isVisible()).isTrue();
        }
    }

    @Test
    void fillOpensPracticeEntry() {
        PracticeLibraryView library = openLibrary();
        Button fill = UiTestUtils.getComponent(library, "fill-" + warmup().getId());
        fill.click();

        EntryDetailView detail = UiTestUtils.getCurrentView();
        assertThat(detail.getEditedEntity().getKind()).isEqualTo(EntryKind.PRACTICE);
        assertThat(detail.getEditedEntity().getTemplate().getId()).isEqualTo(warmup().getId());
        assertThat(detail.getEditedEntity().getTitle()).isNotBlank();
    }

    @Test
    void copyAppearsInMineTab() {
        PracticeLibraryView library = openLibrary();
        Button copy = UiTestUtils.getComponent(library, "copy-" + warmup().getId());
        copy.click();

        library.showTab(PracticeTab.MINE);
        PracticeTemplate mine = dataManager.load(PracticeTemplate.class)
                .query("e.owner.username = 'admin' and e.builtIn = false").one();
        assertThat(UiTestUtils.<com.vaadin.flow.component.html.Div>getComponent(library, "card-" + mine.getId()).isVisible()).isTrue();
        assertThat(UiTestUtils.<Button>getComponent(library, "edit-" + mine.getId()).isVisible()).isTrue();
    }
}
