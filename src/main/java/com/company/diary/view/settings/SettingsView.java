package com.company.diary.view.settings;

import com.company.diary.entity.EmotionTag;
import com.company.diary.export.ExportService;
import com.company.diary.mood.MoodInvalidException;
import com.company.diary.mood.MoodService;
import com.company.diary.vault.VaultService;
import com.company.diary.vault.VaultUiEvent;
import com.company.diary.view.main.MainView;
import com.company.diary.view.vault.VaultDialogs;
import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.Route;
import io.jmix.core.Messages;
import io.jmix.flowui.Dialogs;
import io.jmix.flowui.Notifications;
import io.jmix.flowui.action.DialogAction;
import io.jmix.flowui.download.DownloadFormat;
import io.jmix.flowui.download.Downloader;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.view.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;

import java.util.List;

/**
 * Secret password (set, change, reset), export, own emotion tags.
 */
@Route(value = "settings", layout = MainView.class)
@ViewController(id = "Settings")
@ViewDescriptor(path = "settings-view.xml")
public class SettingsView extends StandardView {

    @ViewComponent
    private Span passwordState;
    @ViewComponent
    private JmixButton setupButton;
    @ViewComponent
    private JmixButton changeButton;
    @ViewComponent
    private JmixButton resetButton;
    @ViewComponent
    private VerticalLayout tagsBox;

    @Autowired
    private VaultService vaultService;
    @Autowired
    private VaultDialogs vaultDialogs;
    @Autowired
    private ExportService exportService;
    @Autowired
    private MoodService moodService;
    @Autowired
    private Downloader downloader;
    @Autowired
    private Dialogs dialogs;
    @Autowired
    private Notifications notifications;
    @Autowired
    private Messages messages;

    private final Grid<EmotionTag> tagsGrid = new Grid<>();
    private List<EmotionTag> tags = List.of();

    @Subscribe
    public void onInit(final InitEvent event) {
        tagsGrid.setId("tagsGrid");
        tagsGrid.setAllRowsVisible(true);
        tagsGrid.addColumn(EmotionTag::getName).setHeader(message("tags.name"));
        tagsGrid.addComponentColumn(this::tagActions).setAutoWidth(true).setFlexGrow(0);
        tagsBox.add(tagsGrid);
        refresh();
    }

    @Subscribe(id = "setupButton", subject = "clickListener")
    public void onSetupButtonClick(final ClickEvent<JmixButton> event) {
        vaultDialogs.openSetup(this::refresh);
    }

    @Subscribe(id = "changeButton", subject = "clickListener")
    public void onChangeButtonClick(final ClickEvent<JmixButton> event) {
        vaultDialogs.openChangePassword(() -> {
            notifications.create(message("password.changed")).show();
            refresh();
        });
    }

    @Subscribe(id = "resetButton", subject = "clickListener")
    public void onResetButtonClick(final ClickEvent<JmixButton> event) {
        vaultDialogs.openReset(this::refresh);
    }

    @Subscribe(id = "exportButton", subject = "clickListener")
    public void onExportButtonClick(final ClickEvent<JmixButton> event) {
        downloader.download(exportService.exportZip(), exportService.fileName(), DownloadFormat.ZIP);
    }

    @EventListener
    public void onVaultUiEvent(final VaultUiEvent event) {
        refresh();
    }

    public List<EmotionTag> tags() {
        return tags;
    }

    public void renameTag(final EmotionTag tag, final String name) {
        try {
            moodService.renameTag(tag, name);
        } catch (MoodInvalidException e) {
            notifications.create(message("tags.renameFailed"))
                    .withType(Notifications.Type.WARNING).show();
        }
        refresh();
    }

    public void deleteTagConfirmed(final EmotionTag tag) {
        moodService.deleteTag(tag);
        refresh();
    }

    public String message(final String key) {
        return messages.getMessage(getClass(), key);
    }

    private HorizontalLayout tagActions(final EmotionTag tag) {
        Button rename = new Button(VaadinIcon.EDIT.create(), e -> openRename(tag));
        rename.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
        rename.setTooltipText(message("tags.rename"));
        Button delete = new Button(VaadinIcon.TRASH.create(), e -> dialogs.createOptionDialog()
                .withHeader(message("tags.deleteHeader"))
                .withText(String.format(message("tags.deleteText"), tag.getName()))
                .withActions(new DialogAction(DialogAction.Type.YES).withHandler(x -> deleteTagConfirmed(tag)),
                        new DialogAction(DialogAction.Type.NO))
                .open());
        delete.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.LUMO_ERROR);
        delete.setTooltipText(message("tags.delete"));
        return new HorizontalLayout(rename, delete);
    }

    private void openRename(final EmotionTag tag) {
        TextField field = new TextField();
        field.setValue(tag.getName());
        field.setWidthFull();
        com.vaadin.flow.component.dialog.Dialog dialog = new com.vaadin.flow.component.dialog.Dialog(field);
        dialog.setHeaderTitle(message("tags.rename"));
        Button ok = new Button(message("ok"), e -> {
            dialog.close();
            renameTag(tag, field.getValue());
        });
        ok.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        dialog.getFooter().add(new Button(message("cancel"), e -> dialog.close()), ok);
        dialog.open();
        field.focus();
    }

    private void refresh() {
        boolean hasVault = vaultService.hasVault();
        setupButton.setVisible(!hasVault);
        changeButton.setVisible(hasVault);
        resetButton.setVisible(hasVault);
        passwordState.setText(message(hasVault ? "password.set" : "password.notSet"));
        tags = moodService.ownTags();
        tagsGrid.setItems(tags);
    }
}
