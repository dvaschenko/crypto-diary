package com.company.diary.view.settings;

import com.company.diary.entry.EntryFilter;
import com.company.diary.entry.EntryService;
import com.company.diary.export.ExportService;
import com.company.diary.mood.MoodInvalidException;
import com.company.diary.mood.MoodService;
import com.company.diary.mood.TagChoice;
import com.company.diary.vault.VaultService;
import com.company.diary.vault.VaultUiEvent;
import com.company.diary.view.main.MainView;
import com.company.diary.view.vault.VaultDialogs;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.Route;
import io.jmix.core.Messages;
import io.jmix.flowui.Dialogs;
import io.jmix.flowui.Notifications;
import io.jmix.flowui.action.DialogAction;
import io.jmix.flowui.download.DownloadFormat;
import io.jmix.flowui.download.Downloader;
import io.jmix.flowui.view.StandardView;
import io.jmix.flowui.view.Subscribe;
import io.jmix.flowui.view.ViewComponent;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

/**
 * Secret password, hiding in this browser, own tags, trash, export, erasing the diary.
 */
@Route(value = "settings", layout = MainView.class)
@ViewController(id = "Settings")
@ViewDescriptor(path = "settings-view.xml")
public class SettingsView extends StandardView {

    @ViewComponent
    private VerticalLayout content;

    @Autowired
    private VaultService vaultService;
    @Autowired
    private VaultDialogs vaultDialogs;
    @Autowired
    private MoodService moodService;
    @Autowired
    private EntryService entryService;
    @Autowired
    private ExportService exportService;
    @Autowired
    private Downloader downloader;
    @Autowired
    private Dialogs dialogs;
    @Autowired
    private Notifications notifications;
    @Autowired
    private Messages messages;

    private final Checkbox focusField = new Checkbox();
    private final Select<Integer> shutterField = new Select<>();
    private final Select<Integer> hideField = new Select<>();
    private final Grid<TagChoice> tagsGrid = new Grid<>();
    private List<TagChoice> tags = List.of();

    @Subscribe
    public void onInit(final InitEvent event) {
        focusField.setId("focusField");
        focusField.setLabel(message("privacy.focus"));
        shutterField.setId("shutterField");
        shutterField.setLabel(message("privacy.shutter"));
        shutterField.setItems(10, 30, 60, 0);
        shutterField.setItemLabelGenerator(s -> s == 0 ? message("privacy.off")
                : messages.formatMessage(getClass(), "privacy.seconds", s));
        hideField.setId("hideField");
        hideField.setLabel(message("privacy.hide"));
        hideField.setItems(1, 5, 15);
        hideField.setItemLabelGenerator(m -> messages.formatMessage(getClass(), "privacy.minutes", m));
        focusField.addValueChangeListener(e -> { if (e.isFromClient()) { writePrivacy(); } });
        shutterField.addValueChangeListener(e -> { if (e.isFromClient()) { writePrivacy(); } });
        hideField.addValueChangeListener(e -> { if (e.isFromClient()) { writePrivacy(); } });

        tagsGrid.setId("tagsGrid");
        tagsGrid.addClassName("diary-sensitive");
        tagsGrid.setAllRowsVisible(true);
        tagsGrid.addColumn(TagChoice::name).setHeader(message("tags.name"));
        tagsGrid.addComponentColumn(this::tagActions).setAutoWidth(true).setFlexGrow(0);
    }

    @Subscribe
    public void onBeforeShow(final BeforeShowEvent event) {
        render();
    }

    @EventListener
    public void onVaultUiEvent(final VaultUiEvent event) {
        render();
    }

    List<TagChoice> tags() {
        return tags;
    }

    private void render() {
        content.removeAll();
        boolean open = vaultService.isUnlocked();

        Button change = new Button(message("password.change"), VaadinIcon.KEY.create(),
                e -> vaultDialogs.openChangePassword(() -> notifications.create(message("password.changed")).show()));
        change.setId("changeButton");
        content.add(new H4(message("section.password")), new Paragraph(message("password.text")), change);

        focusField.setValue(true);
        shutterField.setValue(30);
        hideField.setValue(5);
        readPrivacy();
        content.add(new H4(message("section.privacy")), new Paragraph(message("privacy.text")), focusField,
                new HorizontalLayout(shutterField, hideField));

        content.add(new H4(message("section.tags")));
        if (open) {
            tags = moodService.ownTags();
            tagsGrid.setItems(tags);
            content.add(tags.isEmpty() ? new Paragraph(message("tags.none")) : tagsGrid);
        } else {
            tags = List.of();
            tagsGrid.setItems(List.of());
            content.add(new Paragraph(message("needsOpen")));
        }

        content.add(new H4(message("section.trash")));
        if (open) {
            int trashed = entryService.list(EntryFilter.trashOnly()).size();
            Button purge = new Button(messages.formatMessage(getClass(), "trash.purge", trashed),
                    VaadinIcon.TRASH.create(), e -> confirm(message("trash.purgeHeader"), message("trash.purgeText"),
                    () -> {
                        entryService.purgeTrash();
                        render();
                    }));
            purge.setId("purgeButton");
            purge.setEnabled(trashed > 0);
            content.add(purge);
        } else {
            content.add(new Paragraph(message("needsOpen")));
        }

        Button sealed = new Button(message("export.sealed"), VaadinIcon.DOWNLOAD.create(),
                e -> downloader.download(exportService.sealedBackup(), exportService.sealedFileName(),
                        DownloadFormat.ZIP));
        sealed.setId("exportSealedButton");
        Button readable = new Button(message("export.readable"), VaadinIcon.FILE_TEXT_O.create(),
                e -> confirm(message("export.readableHeader"), message("export.readableText"),
                        () -> downloader.download(exportService.readableCopy(), exportService.readableFileName(),
                                DownloadFormat.ZIP)));
        readable.setId("exportReadableButton");
        readable.setEnabled(open);
        content.add(new H4(message("section.export")), new Paragraph(message("export.text")),
                new HorizontalLayout(sealed, readable));

        renderParanoia();

        Button erase = new Button(message("erase"), VaadinIcon.FIRE.create(),
                e -> vaultDialogs.openErase(() -> getUI().ifPresent(ui -> ui.navigate("welcome"))));
        erase.setId("eraseButton");
        erase.addThemeVariants(ButtonVariant.LUMO_ERROR);
        content.add(new H4(message("section.erase")), new Paragraph(message("erase.text")), erase);
    }

    private void renderParanoia() {
        content.add(new H4(message("section.paranoia")));
        if (!vaultService.isUnlocked()) {
            // whoever has only the login must not even see whether a panic password is set
            content.add(new Paragraph(message("needsOpen")));
            return;
        }
        boolean panicSet = vaultService.hasPanicPassword();
        Paragraph panicState = new Paragraph(message(panicSet ? "panic.on" : "panic.off"));
        panicState.setId("panicState");
        Button panic = new Button(message(panicSet ? "panic.change" : "panic.set"), VaadinIcon.EXCLAMATION.create(),
                e -> vaultDialogs.openPanic(this::render));
        panic.setId("panicButton");
        Button panicOff = new Button(message("panic.remove"), e -> vaultDialogs.askPassword(message("panic.remove"),
                vaultService::removePanicPassword, this::render));
        panicOff.setId("panicOffButton");
        panicOff.setVisible(panicSet);
        content.add(new Paragraph(message("panic.text")), panicState, new HorizontalLayout(panic, panicOff));

        Select<Integer> deadman = new Select<>();
        deadman.setId("deadmanField");
        deadman.setLabel(message("deadman.label"));
        deadman.setItems(0, 7, 30, 90);
        deadman.setItemLabelGenerator(d -> d == 0 ? message("deadman.off")
                : messages.formatMessage(getClass(), "deadman.days", d));
        deadman.setValue(vaultService.deadmanDays().orElse(0));
        deadman.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            Integer days = e.getValue() == null || e.getValue() == 0 ? null : e.getValue();
            vaultDialogs.askPassword(message("deadman.label"), pw -> vaultService.setDeadmanDays(days, pw),
                    this::render);
        });
        content.add(new Paragraph(message("deadman.text")), deadman);
        vaultService.deadmanDaysLeft().ifPresent(days -> {
            Paragraph left = new Paragraph(messages.formatMessage(getClass(), "deadman.left", days));
            left.setId("deadmanLeft");
            content.add(left);
        });

        Checkbox paranoid = new Checkbox(message("paranoid.label"));
        paranoid.setId("paranoidField");
        paranoid.setValue(com.company.diary.view.vault.ParanoidMode.isOn());
        paranoid.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            boolean on = e.getValue();
            getUI().ifPresent(ui -> com.company.diary.view.vault.ParanoidMode.set(ui, on));
            if (on) {
                shutterField.setValue(10);
                hideField.setValue(1);
            }
            getElement().executeJs("if (window.diaryPrivacy) window.diaryPrivacy.write("
                    + "{paranoid: $0, shutterSec: $1, hideMin: $2})", on, shutterField.getValue(), hideField.getValue());
        });
        content.add(new Paragraph(message("paranoid.text")), paranoid);
    }

    private HorizontalLayout tagActions(final TagChoice tag) {
        Button rename = new Button(VaadinIcon.EDIT.create(), e -> openRename(tag));
        rename.setId("rename-" + tag.key().replace(':', '-'));
        rename.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);
        Button delete = new Button(VaadinIcon.TRASH.create(), e -> confirm(message("tags.deleteHeader"),
                messages.formatMessage(getClass(), "tags.deleteText", tag.name()), () -> {
                    moodService.deleteTag(tag.key());
                    render();
                }));
        delete.setId("delete-" + tag.key().replace(':', '-'));
        delete.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.LUMO_ERROR);
        return new HorizontalLayout(rename, delete);
    }

    private void openRename(final TagChoice tag) {
        TextField field = new TextField();
        field.setValue(tag.name());
        field.setWidthFull();
        Dialog dialog = com.company.diary.view.common.HideWithDiary.register(new Dialog(field));
        dialog.setHeaderTitle(message("tags.rename"));
        dialog.setCloseOnOutsideClick(false);
        Button ok = new Button(message("ok"), e -> {
            dialog.close();
            renameTag(tag, field.getValue());
        });
        ok.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        dialog.getFooter().add(new Button(message("cancel"), e -> dialog.close()), ok);
        dialog.open();
    }

    void renameTag(final TagChoice tag, final String name) {
        try {
            moodService.renameTag(tag.key(), name);
        } catch (MoodInvalidException e) {
            notifications.create(message("tags.renameFailed")).withType(Notifications.Type.WARNING).show();
        }
        render();
    }

    private void confirm(final String header, final String text, final Runnable action) {
        dialogs.createOptionDialog().withHeader(header).withText(text)
                .withActions(new DialogAction(DialogAction.Type.YES).withHandler(e -> action.run()),
                        new DialogAction(DialogAction.Type.NO))
                .open();
    }

    /** Settings of the privacy script live in this browser only. */
    private void readPrivacy() {
        getElement().executeJs("return window.diaryPrivacy ? JSON.stringify(window.diaryPrivacy.read()) : null")
                .then(String.class, value -> {
                    if (value == null) {
                        return;
                    }
                    JsonNode s = JsonMapper.builder().build().readTree(value);
                    focusField.setValue(s.path("focus").asBoolean(true));
                    shutterField.setValue(s.path("shutterSec").asInt(30));
                    hideField.setValue(s.path("hideMin").asInt(5));
                });
    }

    private void writePrivacy() {
        getElement().executeJs("if (window.diaryPrivacy) window.diaryPrivacy.write({focus: $0, shutterSec: $1, hideMin: $2})",
                focusField.getValue(), shutterField.getValue(), hideField.getValue());
    }

    private String message(final String key) {
        return messages.getMessage(getClass(), key);
    }
}
