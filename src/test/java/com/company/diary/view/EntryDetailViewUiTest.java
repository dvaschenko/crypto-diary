package com.company.diary.view;

import com.company.diary.DiaryApplication;
import com.company.diary.entity.Block;
import com.company.diary.entity.Entry;
import com.company.diary.vault.VaultService;
import com.company.diary.vault.VaultUiEvent;
import com.company.diary.entity.User;
import io.jmix.core.security.CurrentAuthentication;
import io.jmix.flowui.kit.component.button.JmixButton;
import com.company.diary.view.entry.EntryDetailView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.textfield.TextArea;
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

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@UiTest
@SpringBootTest(classes = {DiaryApplication.class, FlowuiTestAssistConfiguration.class})
@ActiveProfiles("test")
class EntryDetailViewUiTest {

    @Autowired
    DataManager dataManager;
    @Autowired
    ViewNavigators viewNavigators;
    @Autowired
    VaultService vaultService;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    SystemAuthenticator authenticator;
    @Autowired
    CurrentAuthentication currentAuthentication;

    Entry entry;

    @BeforeEach
    void setUp() {
        // UiTest's default user is not persisted; act as the real admin from the database
        authenticator.begin("admin");
        if (!vaultService.hasVault()) {
            vaultService.setup("pw".toCharArray());
        } else if (!vaultService.isUnlocked()) {
            vaultService.unlock("pw".toCharArray());
        }
        entry = dataManager.create(Entry.class);
        entry.setEntryDate(LocalDate.now());
        entry.setTitle("ui-test");
        Block block = dataManager.create(Block.class);
        block.setEntry(entry);
        block.setPosition(0);
        block.getContent().setPlain("скрытый текст");
        block.getContent().setLocked(true);
        dataManager.save(entry, block);
        vaultService.lock();
    }

    @AfterEach
    void tearDown() {
        vaultService.lock();
        jdbc.update("delete from ENTRY where TITLE = 'ui-test'");
        authenticator.end();
    }

    private EntryDetailView open() {
        Entry loaded = dataManager.load(Entry.class).id(entry.getId()).one();
        viewNavigators.detailView(UiTestUtils.getCurrentView(), Entry.class)
                .editEntity(loaded)
                .navigate();
        return UiTestUtils.getCurrentView();
    }

    @Test
    void lockedBlockHiddenUntilVaultOpened() {
        EntryDetailView view = open();
        Component hidden = UiTestUtils.getComponent(view, "block-0-hidden");
        assertThat(hidden.isVisible()).isTrue();
        TextArea text = UiTestUtils.getComponent(view, "block-0-text");
        assertThat(text.isVisible()).isFalse();

        vaultService.unlock("pw".toCharArray());
        Button reveal = UiTestUtils.getComponent(view, "block-0-reveal");
        reveal.click();

        assertThat(text.isVisible()).isTrue();
        assertThat(text.getValue()).isEqualTo("скрытый текст");
    }

    @Test
    void lockedBlockEditWhileVaultClosedKeepsText() {
        vaultService.unlock("pw".toCharArray());
        EntryDetailView view = open();
        Button reveal = UiTestUtils.getComponent(view, "block-0-reveal");
        reveal.click();
        TextArea text = UiTestUtils.getComponent(view, "block-0-text");

        vaultService.lock(); // idle timeout fired while typing
        text.setValue("новый текст");

        assertThat(text.getValue()).isEqualTo("новый текст");
        assertThat(jdbc.queryForObject(
                "select count(*) from BLOCK where CONTENT_PLAIN = 'новый текст'", Integer.class)).isZero();

        vaultService.unlock("pw".toCharArray());
        view.saveNow();
        Block saved = dataManager.load(Block.class).query("e.entry.id = ?1", entry.getId()).one();
        assertThat(vaultService.reveal(saved.getContent(), vaultService.blockAad(saved))).isEqualTo("новый текст");
    }

    private java.util.UUID me() {
        return ((User) currentAuthentication.getUser()).getId();
    }

    @Test
    void autoLockHidesRevealedText() {
        vaultService.unlock("pw".toCharArray());
        EntryDetailView view = open();
        Button reveal = UiTestUtils.getComponent(view, "block-0-reveal");
        reveal.click();

        vaultService.lock();
        view.onVaultUiEvent(new VaultUiEvent(this, me(), true));

        Component hidden = UiTestUtils.getComponent(view, "block-0-hidden");
        TextArea text = UiTestUtils.getComponent(view, "block-0-text");
        assertThat(hidden.isVisible()).isTrue();
        assertThat(text.isVisible()).isFalse();
        assertThat(text.getValue()).doesNotContain("скрытый");
    }

    @Test
    void saveAndCloseWithPendingLockedEditWaitsForPassword() {
        vaultService.unlock("pw".toCharArray());
        EntryDetailView view = open();
        Button reveal = UiTestUtils.getComponent(view, "block-0-reveal");
        reveal.click();
        TextArea text = UiTestUtils.getComponent(view, "block-0-text");
        vaultService.lock();
        text.setValue("правка без пароля");

        assertThat(view.hasUnsavedChanges()).isTrue();
        JmixButton saveAndClose = UiTestUtils.getComponent(view, "saveAndCloseButton");
        saveAndClose.click();
        assertThat((Object) UiTestUtils.getCurrentView()).isSameAs(view);

        vaultService.unlock("pw".toCharArray());
        saveAndClose.click();
        Block saved = dataManager.load(Block.class).query("e.entry.id = ?1", entry.getId()).one();
        assertThat(vaultService.reveal(saved.getContent(), vaultService.blockAad(saved)))
                .isEqualTo("правка без пароля");
    }

    @Test
    void autosaveShowsNoNotification() {
        EntryDetailView view = open();
        assertThat(view.isShowSaveNotification()).isFalse();
    }

    @Test
    void deletingNonEmptyBlockAsksFirst() {
        EntryDetailView view = open();
        Button delete = UiTestUtils.getComponent(view, "block-0-delete");
        delete.click();

        assertThat(jdbc.queryForObject("select count(*) from BLOCK where ENTRY_ID = ?", Integer.class,
                entry.getId())).isEqualTo(1);
        assertThat((Object) UiTestUtils.getComponent(view, "block-0-hidden")).isNotNull();
    }
}
