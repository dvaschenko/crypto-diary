package com.company.diary.view.main;

import com.company.diary.entity.User;
import com.company.diary.vault.VaultService;
import com.company.diary.vault.VaultUiEvent;
import org.springframework.context.event.EventListener;
import com.company.diary.view.mood.MoodDialogs;
import com.company.diary.view.vault.ParanoidMode;
import com.company.diary.view.vault.VaultDialogs;
import io.jmix.flowui.Notifications;
import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.component.ClientCallable;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.KeyModifier;
import com.vaadin.flow.component.Shortcuts;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.icon.VaadinIcon;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.view.Subscribe;
import io.jmix.flowui.view.ViewComponent;
import com.google.common.base.Strings;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.avatar.Avatar;
import com.vaadin.flow.component.avatar.AvatarVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.router.Route;
import io.jmix.core.Messages;
import io.jmix.core.usersubstitution.CurrentUserSubstitution;
import io.jmix.flowui.UiComponents;
import io.jmix.flowui.app.main.StandardMainView;
import io.jmix.flowui.view.Install;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UserDetails;

@Route("")
@ViewController(id = "MainView")
@ViewDescriptor(path = "main-view.xml")
public class MainView extends StandardMainView {

    @Autowired
    private Messages messages;
    @Autowired
    private UiComponents uiComponents;
    @Autowired
    private CurrentUserSubstitution currentUserSubstitution;
    @Autowired
    private VaultService vaultService;
    @Autowired
    private VaultDialogs vaultDialogs;
    @Autowired
    private Notifications notifications;

    @Autowired
    private MoodDialogs moodDialogs;

    @ViewComponent
    private JmixButton vaultButton;
    @ViewComponent
    private JmixButton moodButton;

    @Subscribe(id = "moodButton", subject = "clickListener")
    public void onMoodButtonClick(final ClickEvent<JmixButton> event) {
        moodDialogs.open(null, () -> notifications.create(
                messages.getMessage("com.company.diary.view.mood", "checkIn.saved")).show());
    }

    private static final String PRIVACY_SCRIPT = readPrivacyScript();

    @Subscribe
    public void onReady(final ReadyEvent event) {
        refreshVaultButton();
        getElement().executeJs(PRIVACY_SCRIPT);
        getElement().executeJs("""
                const view = $0;
                window.diaryHideAll = () => view.$server.hideAll();
                window.diaryActivity = () => view.$server.activity();""", getElement());
        UI ui = UI.getCurrent();
        getElement().executeJs("return !!(window.diaryPrivacy && window.diaryPrivacy.read().paranoid)")
                .then(Boolean.class, on -> ParanoidMode.set(ui, Boolean.TRUE.equals(on)));
        vaultService.deadmanDaysLeft().filter(days -> days <= 3).ifPresent(days ->
                notifications.create(messages.formatMessage(getClass(), "deadmanSoon", days))
                        .withType(Notifications.Type.WARNING).withDuration(15000).show());
        // "Hide all" from anywhere; it never opens anything
        Shortcuts.addShortcutListener(this, vaultService::lock, Key.KEY_H, KeyModifier.CONTROL, KeyModifier.SHIFT)
                .listenOn(this);
    }

    @Subscribe(id = "vaultButton", subject = "clickListener")
    public void onVaultButtonClick(final ClickEvent<JmixButton> event) {
        if (vaultService.isUnlocked()) {
            vaultService.lock();
        } else {
            vaultDialogs.ensureUnlocked(this::refreshVaultButton);
        }
    }

    /** Automatic "Hide all" from the privacy script after the idle time set in this browser. */
    @ClientCallable
    public void hideAll() {
        // also when written blind: the screens drop what is shown
        vaultService.lock();
    }

    /** The user is typing or clicking: keep the diary open (the server hides it after its own idle limit). */
    @ClientCallable
    public void activity() {
        if (vaultService.isUnlocked()) {
            vaultService.touch();
        }
    }

    private static String readPrivacyScript() {
        try (java.io.InputStream in = MainView.class.getResourceAsStream("privacy.js")) {
            return new String(java.util.Objects.requireNonNull(in).readAllBytes(),
                    java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    @EventListener
    public void onVaultUiEvent(final VaultUiEvent event) {
        if (event.isLocked()) {
            getUI().ifPresent(com.company.diary.view.common.HideWithDiary::closeAll);
        }
        refreshVaultButton();
    }

    private void refreshVaultButton() {
        boolean unlocked = vaultService.isUnlocked();
        boolean hasVault = unlocked || vaultService.hasVault();
        vaultButton.setVisible(hasVault);
        moodButton.setVisible(hasVault);
        vaultButton.setText(messages.getMessage(getClass(), unlocked ? "hideAll" : "open"));
        vaultButton.setIcon(unlocked ? VaadinIcon.EYE_SLASH.create() : VaadinIcon.LOCK.create());
        vaultButton.setTooltipText(messages.getMessage(getClass(), unlocked ? "hideAll.tooltip" : "open.tooltip"));
        if (unlocked) {
            vaultButton.addClassName("diary-hide-all");
            vaultButton.removeThemeVariants(ButtonVariant.LUMO_TERTIARY);
        } else {
            vaultButton.removeClassName("diary-hide-all");
            vaultButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        }
    }

    @Install(to = "userMenu", subject = "buttonRenderer")
    private Component userMenuButtonRenderer(final UserDetails userDetails) {
        if (!(userDetails instanceof User user)) {
            return null;
        }

        String userName = generateUserName(user);

        Div content = uiComponents.create(Div.class);
        content.setClassName("user-menu-button-content");

        Avatar avatar = createAvatar(userName);

        Span name = uiComponents.create(Span.class);
        name.setText(userName);
        name.setClassName("user-menu-text");

        content.add(avatar, name);

        if (isSubstituted(user)) {
            Span subtext = uiComponents.create(Span.class);
            subtext.setText(messages.getMessage("userMenu.substituted"));
            subtext.setClassName("user-menu-subtext");

            content.add(subtext);
        }

        return content;
    }

    @Install(to = "userMenu", subject = "headerRenderer")
    private Component userMenuHeaderRenderer(final UserDetails userDetails) {
        if (!(userDetails instanceof User user)) {
            return null;
        }

        Div content = uiComponents.create(Div.class);
        content.setClassName("user-menu-header-content");

        String name = generateUserName(user);

        Avatar avatar = createAvatar(name);
        avatar.addThemeVariants(AvatarVariant.LARGE);

        Span text = uiComponents.create(Span.class);
        text.setText(name);
        text.setClassName("user-menu-text");

        content.add(avatar, text);

        if (name.equals(user.getUsername())) {
            text.addClassName("user-menu-text-subtext");
        } else {
            Span subtext = uiComponents.create(Span.class);
            subtext.setText(user.getUsername());
            subtext.setClassName("user-menu-subtext");

            content.add(subtext);
        }

        return content;
    }

    private Avatar createAvatar(String fullName) {
        Avatar avatar = uiComponents.create(Avatar.class);
        avatar.setName(fullName);
        avatar.getElement().setAttribute("tabindex", "-1");
        avatar.setClassName("user-menu-avatar");

        return avatar;
    }

    private String generateUserName(User user) {
        String userName = String.format("%s %s",
                        Strings.nullToEmpty(user.getFirstName()),
                        Strings.nullToEmpty(user.getLastName()))
                .trim();

        return userName.isEmpty() ? user.getUsername() : userName;
    }

    private boolean isSubstituted(User user) {
        UserDetails authenticatedUser = currentUserSubstitution.getAuthenticatedUser();
        return user != null && !authenticatedUser.getUsername().equals(user.getUsername());
    }
}
