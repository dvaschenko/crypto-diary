package com.company.diary.view;

import com.company.diary.DiaryApplication;
import com.company.diary.entity.Entry;
import com.company.diary.entity.EntryKind;
import com.company.diary.view.entry.EntryListView;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import io.jmix.core.DataManager;
import io.jmix.core.security.SystemAuthenticator;
import io.jmix.flowui.ViewNavigators;
import io.jmix.flowui.model.CollectionContainer;
import io.jmix.flowui.view.ViewControllerUtils;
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

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@UiTest
@SpringBootTest(classes = {DiaryApplication.class, FlowuiTestAssistConfiguration.class})
@ActiveProfiles("test")
class EntryListUiTest {

    @Autowired
    DataManager dataManager;
    @Autowired
    ViewNavigators viewNavigators;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    SystemAuthenticator authenticator;

    @BeforeEach
    void setUp() {
        authenticator.begin("admin");
        cleanUp();
        entry("list-ui-old", LocalDate.of(2026, 1, 10));
        entry("list-ui-new", LocalDate.of(2026, 3, 10));
    }

    @AfterEach
    void tearDown() {
        cleanUp();
        authenticator.end();
    }

    private void cleanUp() {
        jdbc.update("delete from ENTRY where TITLE like 'list-ui-%'");
    }

    private void entry(String title, LocalDate date) {
        Entry e = dataManager.create(Entry.class);
        e.setTitle(title);
        e.setEntryDate(date);
        dataManager.save(e);
    }

    @SuppressWarnings("unchecked")
    private List<String> titles(EntryListView view) {
        CollectionContainer<Entry> dc = (CollectionContainer<Entry>) ViewControllerUtils.getViewData(view)
                .getContainer("entriesDc");
        return dc.getItems().stream().map(Entry::getTitle)
                .filter(t -> t != null && t.startsWith("list-ui-")).toList();
    }

    @Test
    @SuppressWarnings("unchecked")
    void periodAndKindFiltersReloadList() {
        viewNavigators.view(UiTestUtils.getCurrentView(), EntryListView.class).navigate();
        EntryListView view = UiTestUtils.getCurrentView();
        assertThat(titles(view)).containsExactly("list-ui-new", "list-ui-old");

        ((DatePicker) UiTestUtils.getComponent(view, "fromField")).setValue(LocalDate.of(2026, 2, 1));
        assertThat(titles(view)).containsExactly("list-ui-new");

        ((ComboBox<EntryKind>) UiTestUtils.getComponent(view, "kindField")).setValue(EntryKind.PRACTICE);
        assertThat(titles(view)).isEmpty();
    }
}
