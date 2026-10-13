package com.company.diary.view.welcome;

import com.company.diary.entity.User;
import com.company.diary.vault.VaultService;
import com.company.diary.view.login.LoginView;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.server.ServiceInitEvent;
import com.vaadin.flow.server.VaadinServiceInitListener;
import io.jmix.core.AccessManager;
import io.jmix.core.security.CurrentAuthentication;
import io.jmix.flowui.accesscontext.UiShowViewContext;
import org.springframework.stereotype.Component;

/**
 * Until the secret password is set, a diary user lands in the welcome wizard whatever they open.
 */
@Component
public class WelcomeRedirect implements VaadinServiceInitListener {

    private final CurrentAuthentication currentAuthentication;
    private final VaultService vaultService;
    private final AccessManager accessManager;

    public WelcomeRedirect(final CurrentAuthentication currentAuthentication, final VaultService vaultService,
                           final AccessManager accessManager) {
        this.currentAuthentication = currentAuthentication;
        this.vaultService = vaultService;
        this.accessManager = accessManager;
    }

    @Override
    public void serviceInit(final ServiceInitEvent event) {
        event.getSource().addUIInitListener(ui -> ui.getUI().addBeforeEnterListener(this::beforeEnter));
    }

    private void beforeEnter(final BeforeEnterEvent event) {
        Class<?> target = event.getNavigationTarget();
        if (target == WelcomeView.class || target == LoginView.class
                || !currentAuthentication.isSet() || !(currentAuthentication.getUser() instanceof User)) {
            return;
        }
        UiShowViewContext context = new UiShowViewContext("Welcome");
        accessManager.applyRegisteredConstraints(context);
        if (context.isPermitted() && !vaultService.hasVault()) {
            event.rerouteTo(WelcomeView.class);
        }
    }
}
