package com.company.diary.vault;

import com.company.diary.entity.User;
import com.company.diary.entity.UserKeys;
import io.jmix.core.UnconstrainedDataManager;
import io.jmix.core.security.SystemAuthenticator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.authentication.event.InteractiveAuthenticationSuccessEvent;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.OffsetDateTime;

/**
 * Erases the diary of a user who has not logged in for the days they chose. The clock restarts on every
 * login and every "Open".
 */
@Component
public class DeadmanSwitch {

    private static final Logger log = LoggerFactory.getLogger(DeadmanSwitch.class);

    private final UnconstrainedDataManager dataManager;
    private final VaultService vaultService;
    private final SystemAuthenticator systemAuthenticator;
    private final Clock clock;

    public DeadmanSwitch(final UnconstrainedDataManager dataManager, final VaultService vaultService,
                         final SystemAuthenticator systemAuthenticator, final Clock clock) {
        this.dataManager = dataManager;
        this.vaultService = vaultService;
        this.systemAuthenticator = systemAuthenticator;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = 3_600_000, initialDelay = 60_000)
    public void check() {
        systemAuthenticator.runWithSystem(() -> {
            OffsetDateTime now = OffsetDateTime.now(clock);
            for (UserKeys keys : dataManager.load(UserKeys.class)
                    .query("e.deadmanDays is not null and e.lastSeen is not null")
                    .fetchPlan(fp -> fp.addFetchPlan(io.jmix.core.FetchPlan.BASE).add("user", io.jmix.core.FetchPlan.BASE))
                    .list()) {
                if (now.isAfter(keys.getLastSeen().plusDays(keys.getDeadmanDays()))) {
                    log.info("Dead man's switch: erasing the diary of user {}", keys.getUser().getId());
                    try {
                        vaultService.eraseUser(keys.getUser().getId());
                    } catch (RuntimeException e) {
                        // one failure must not keep the other diaries alive
                        log.error("Dead man's switch failed for user {}", keys.getUser().getId(), e);
                    }
                }
            }
        });
    }

    @EventListener
    public void onLogin(final InteractiveAuthenticationSuccessEvent event) {
        if (event.getAuthentication().getPrincipal() instanceof User user) {
            systemAuthenticator.runWithUser(user.getUsername(), vaultService::markSeen);
        }
    }
}
