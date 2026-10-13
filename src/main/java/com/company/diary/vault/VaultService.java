package com.company.diary.vault;

import com.company.diary.crypto.ArgonParams;
import com.company.diary.crypto.CryptoException;
import com.company.diary.crypto.CryptoService;
import com.company.diary.crypto.Sealed;
import com.company.diary.entity.Block;
import com.company.diary.entity.MoodCheckIn;
import com.company.diary.entity.SecretText;
import com.company.diary.entity.User;
import com.company.diary.entity.UserVault;
import io.jmix.core.UnconstrainedDataManager;
import io.jmix.core.security.CurrentAuthentication;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The current user's secret-password vault: one random data key per user,
 * stored wrapped by a key derived from the secret password.
 */
@Service
public class VaultService {

    private static final int FREE_ATTEMPTS = 5;
    private static final Duration FIRST_PAUSE = Duration.ofSeconds(30);
    private static final Duration MAX_PAUSE = Duration.ofMinutes(15);

    private record Failures(int count, Instant blockedUntil) {
    }

    private final CryptoService crypto;
    private final VaultKeyStore keyStore;
    private final UnconstrainedDataManager dataManager;
    private final CurrentAuthentication currentAuthentication;
    private final VaultProperties properties;
    private final Clock clock;
    private final ApplicationEventPublisher events;
    private final Map<UUID, Failures> failures = new ConcurrentHashMap<>();

    public VaultService(final CryptoService crypto, final VaultKeyStore keyStore,
                        final UnconstrainedDataManager dataManager,
                        final CurrentAuthentication currentAuthentication,
                        final VaultProperties properties, final Clock clock,
                        final ApplicationEventPublisher events) {
        this.crypto = crypto;
        this.keyStore = keyStore;
        this.dataManager = dataManager;
        this.currentAuthentication = currentAuthentication;
        this.properties = properties;
        this.clock = clock;
        this.events = events;
    }

    public boolean hasVault() {
        return loadVault().isPresent();
    }

    public void setup(final char[] password) {
        if (hasVault()) {
            throw new IllegalStateException("Vault already exists");
        }
        User user = currentUser();
        byte[] dataKey = crypto.randomBytes(32);
        try {
            UserVault vault = dataManager.create(UserVault.class);
            vault.setUser(user);
            wrap(vault, dataKey, password, properties.argonParams());
            dataManager.save(vault);
            keyStore.put(user.getId(), dataKey);
            publish(user.getId(), false);
        } finally {
            Arrays.fill(dataKey, (byte) 0);
            Arrays.fill(password, '\0');
        }
    }

    public void unlock(final char[] password) {
        UUID userId = currentUser().getId();
        try {
            checkThrottle(userId);
            UserVault vault = loadVault().orElseThrow(() -> new IllegalStateException("No vault"));
            byte[] dataKey = unwrap(vault, password);
            keyStore.put(userId, dataKey);
            Arrays.fill(dataKey, (byte) 0);
            failures.remove(userId);
            publish(userId, false);
        } catch (WrongVaultPasswordException e) {
            registerFailure(userId);
            throw e;
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    public void lock() {
        UUID userId = currentUser().getId();
        if (keyStore.remove(userId)) {
            publish(userId, true);
        }
    }

    public boolean isUnlocked() {
        return keyStore.contains(currentUser().getId());
    }

    public void touch() {
        keyStore.touch(currentUser().getId());
    }

    public void changePassword(final char[] oldPassword, final char[] newPassword) {
        UUID userId = currentUser().getId();
        UserVault vault = loadVault().orElseThrow(() -> new IllegalStateException("No vault"));
        try {
            checkThrottle(userId);
            byte[] dataKey;
            try {
                dataKey = unwrap(vault, oldPassword);
            } catch (WrongVaultPasswordException e) {
                registerFailure(userId);
                throw e;
            }
            try {
                wrap(vault, dataKey, newPassword, properties.argonParams());
                dataManager.save(vault);
            } finally {
                Arrays.fill(dataKey, (byte) 0);
            }
        } finally {
            Arrays.fill(oldPassword, '\0');
            Arrays.fill(newPassword, '\0');
        }
    }

    /**
     * Forgets the secret password: every locked text (blocks, mood notes) of the current user becomes "lost".
     */
    public void reset() {
        User user = currentUser();
        dataManager.load(Block.class)
                .query("e.entry.owner.id = ?1 and e.content.locked = true", user.getId())
                .list()
                .forEach(block -> {
                    markLost(block.getContent());
                    dataManager.save(block);
                });
        dataManager.load(MoodCheckIn.class)
                .query("e.owner.id = ?1 and e.note.locked = true", user.getId())
                .list()
                .forEach(checkIn -> {
                    markLost(checkIn.getNote());
                    dataManager.save(checkIn);
                });
        loadVault().ifPresent(dataManager::remove);
        failures.remove(user.getId());
        if (keyStore.remove(user.getId())) {
            publish(user.getId(), true);
        }
    }

    /**
     * Encrypts {@code plain} into {@code text}; the plaintext is never stored in the entity.
     */
    public void seal(final SecretText text, final String plain, final String aad) {
        byte[] key = requireKey();
        try {
            Sealed sealed = crypto.encrypt(key, plain.getBytes(StandardCharsets.UTF_8),
                    aad.getBytes(StandardCharsets.UTF_8));
            text.setLocked(true);
            text.setLost(false);
            text.setPlain(null);
            text.setCipher(sealed.cipher());
            text.setNonce(sealed.nonce());
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    public String reveal(final SecretText text, final String aad) {
        byte[] key = requireKey();
        try {
            byte[] plain = crypto.decrypt(key, new Sealed(text.getCipher(), text.getNonce()),
                    aad.getBytes(StandardCharsets.UTF_8));
            return new String(plain, StandardCharsets.UTF_8);
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    /**
     * Removes the lock from a text: decrypts it back into {@code plain}.
     */
    public void unlockBlockText(final SecretText text, final String aad) {
        String plain = reveal(text, aad);
        text.setLocked(false);
        text.setCipher(null);
        text.setNonce(null);
        text.setPlain(plain);
    }

    public String blockAad(final Block block) {
        int keyVersion = loadVault().map(UserVault::getKeyVersion).orElse(1);
        return "Block:" + block.getId() + ":" + keyVersion;
    }

    public String moodAad(final MoodCheckIn checkIn) {
        int keyVersion = loadVault().map(UserVault::getKeyVersion).orElse(1);
        return "MoodCheckIn:" + checkIn.getId() + ":" + keyVersion;
    }

    private static void markLost(final SecretText text) {
        text.setLost(true);
        text.setCipher(null);
        text.setNonce(null);
        text.setPlain(null);
    }

    private void publish(final UUID userId, final boolean locked) {
        events.publishEvent(new VaultStateChangedEvent(this, userId, locked));
    }

    private byte[] requireKey() {
        return keyStore.get(currentUser().getId()).orElseThrow(VaultLockedException::new);
    }

    private void wrap(final UserVault vault, final byte[] dataKey, final char[] password, final ArgonParams params) {
        byte[] salt = crypto.randomBytes(16);
        byte[] kek = derive(password, salt, params);
        try {
            Sealed sealed = crypto.encrypt(kek, dataKey, wrapAad(vault.getUser()));
            vault.setSalt(salt);
            vault.setWrappedKey(sealed.cipher());
            vault.setWrapNonce(sealed.nonce());
            vault.setArgonMemoryKib(params.memoryKib());
            vault.setArgonIterations(params.iterations());
            vault.setArgonParallelism(params.parallelism());
        } finally {
            Arrays.fill(kek, (byte) 0);
        }
    }

    private byte[] unwrap(final UserVault vault, final char[] password) {
        ArgonParams params = new ArgonParams(vault.getArgonMemoryKib(), vault.getArgonIterations(),
                vault.getArgonParallelism());
        byte[] kek = derive(password, vault.getSalt(), params);
        try {
            return crypto.decrypt(kek, new Sealed(vault.getWrappedKey(), vault.getWrapNonce()),
                    wrapAad(vault.getUser()));
        } catch (CryptoException e) {
            throw new WrongVaultPasswordException();
        } finally {
            Arrays.fill(kek, (byte) 0);
        }
    }

    /**
     * Derives the key from the NFC-normalized password, so the same password typed
     * on different devices or keyboards always yields the same key.
     */
    private byte[] derive(final char[] password, final byte[] salt, final ArgonParams params) {
        char[] normalized = Normalizer.normalize(CharBuffer.wrap(password), Normalizer.Form.NFC).toCharArray();
        try {
            return crypto.deriveKey(normalized, salt, params);
        } finally {
            Arrays.fill(normalized, '\0');
        }
    }

    private byte[] wrapAad(final User user) {
        return wrapAadText(user).getBytes(StandardCharsets.UTF_8);
    }

    /** AAD the data key is wrapped with; part of the export so the key can be unwrapped elsewhere. */
    public String wrapAadText(final User user) {
        return "vault:" + user.getId();
    }

    private void checkThrottle(final UUID userId) {
        Failures f = failures.get(userId);
        if (f != null && f.blockedUntil() != null && clock.instant().isBefore(f.blockedUntil())) {
            throw new VaultThrottledException(Duration.between(clock.instant(), f.blockedUntil()));
        }
    }

    private void registerFailure(final UUID userId) {
        failures.compute(userId, (id, f) -> {
            int count = f == null ? 1 : f.count() + 1;
            Instant until = null;
            if (count >= FREE_ATTEMPTS) {
                Duration pause = FIRST_PAUSE.multipliedBy(1L << Math.min(count - FREE_ATTEMPTS, 10));
                until = clock.instant().plus(pause.compareTo(MAX_PAUSE) > 0 ? MAX_PAUSE : pause);
            }
            return new Failures(count, until);
        });
    }

    private Optional<UserVault> loadVault() {
        return dataManager.load(UserVault.class)
                .query("e.user.id = ?1", currentUser().getId())
                .optional();
    }

    private User currentUser() {
        return (User) currentAuthentication.getUser();
    }
}
