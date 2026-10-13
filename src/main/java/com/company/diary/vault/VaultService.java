package com.company.diary.vault;

import com.company.diary.crypto.ArgonParams;
import com.company.diary.crypto.CryptoException;
import com.company.diary.crypto.CryptoService;
import com.company.diary.crypto.Sealed;
import com.company.diary.crypto.X25519KeyPair;
import com.company.diary.entity.PracticeTemplate;
import com.company.diary.entity.SealedDocument;
import com.company.diary.entity.User;
import com.company.diary.entity.UserKeys;
import io.jmix.core.SaveContext;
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
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The current user's "safe": an X25519 key pair. Anyone may seal to the public key; the private key,
 * wrapped by a key derived from the secret password, is in memory only while the diary is open.
 */
@Service
public class VaultService {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(VaultService.class);
    private static final int FREE_ATTEMPTS = 5;
    private static final Duration FIRST_PAUSE = Duration.ofSeconds(30);
    private static final Duration MAX_PAUSE = Duration.ofMinutes(15);
    private static final int FORMAT_VERSION = 1;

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
    /** Users whose stored public key did not match their private key at the last "Open". */
    private final Map<UUID, Boolean> keyAlarms = new ConcurrentHashMap<>();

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

    /** Whether the user has set the secret password (and so has keys). */
    public boolean hasVault() {
        return loadKeys().isPresent();
    }

    public void setup(final char[] password) {
        if (hasVault()) {
            Arrays.fill(password, '\0');
            throw new IllegalStateException("Keys already exist");
        }
        User user = currentUser();
        X25519KeyPair pair = crypto.generateX25519();
        try {
            UserKeys keys = dataManager.create(UserKeys.class);
            keys.setUser(user);
            keys.setPublicKey(pair.publicKey());
            keys.setFormatVersion(FORMAT_VERSION);
            wrap(keys, pair.privateKey(), password, properties.argonParams());
            dataManager.save(keys);
            keyStore.put(user.getId(), pair.privateKey());
            publish(user.getId(), false);
        } finally {
            Arrays.fill(pair.privateKey(), (byte) 0);
            Arrays.fill(password, '\0');
        }
    }

    public void unlock(final char[] password) {
        UUID userId = currentUser().getId();
        char[] copy = password.clone();
        try {
            UserKeys keys = loadKeys().orElseThrow(() -> new IllegalStateException("No keys"));
            try {
                checkThrottle(userId);
            } catch (VaultThrottledException e) {
                // the panic password works even during the pause after wrong attempts
                if (isPanic(keys, copy)) {
                    panic(copy);
                    return;
                }
                throw e;
            }
            byte[] privateKey;
            try {
                privateKey = unwrap(keys, password);
            } catch (WrongVaultPasswordException e) {
                if (isPanic(keys, copy)) {
                    panic(copy);
                    return;
                }
                throw e;
            }
            isPanic(keys, copy); // same work as a wrong password: the timing does not tell a panic password is set
            verifyPublicKey(keys, privateKey);
            keyStore.put(userId, privateKey);
            Arrays.fill(privateKey, (byte) 0);
            failures.remove(userId);
            markSeen();
            publish(userId, false);
        } catch (WrongVaultPasswordException e) {
            registerFailure(userId);
            throw e;
        } finally {
            Arrays.fill(password, '\0');
            Arrays.fill(copy, '\0');
        }
    }

    /** Throws {@link WrongVaultPasswordException} unless {@code password} is the secret password. */
    public void checkPassword(final char[] password) {
        UUID userId = currentUser().getId();
        try {
            UserKeys keys = loadKeys().orElseThrow(() -> new IllegalStateException("No keys"));
            checkThrottle(userId);
            try {
                Arrays.fill(unwrap(keys, password), (byte) 0);
            } catch (WrongVaultPasswordException e) {
                registerFailure(userId);
                throw e;
            }
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    /**
     * Sets the panic password. Entering it in "Open" silently erases the diary and opens a new, empty one
     * with that password. Needs the real password; the two must differ.
     */
    public void setPanicPassword(final char[] realPassword, final char[] panicPassword) {
        UUID userId = currentUser().getId();
        try {
            UserKeys keys = loadKeys().orElseThrow(() -> new IllegalStateException("No keys"));
            checkThrottle(userId);
            byte[] privateKey;
            try {
                privateKey = unwrap(keys, realPassword);
            } catch (WrongVaultPasswordException e) {
                registerFailure(userId);
                throw e;
            }
            Arrays.fill(privateKey, (byte) 0);
            if (normalized(realPassword).equals(normalized(panicPassword))) {
                throw new IllegalArgumentException("The panic password must differ from the secret password");
            }
            byte[] salt = crypto.randomBytes(16);
            ArgonParams params = properties.argonParams();
            keys.setPanicSalt(salt);
            keys.setPanicHash(derive(panicPassword, salt, params));
            keys.setPanicArgonMemoryKib(params.memoryKib());
            keys.setPanicArgonIterations(params.iterations());
            keys.setPanicArgonParallelism(params.parallelism());
            dataManager.save(keys);
        } finally {
            Arrays.fill(realPassword, '\0');
            Arrays.fill(panicPassword, '\0');
        }
    }

    /** Needs the secret password, so whoever has only the login cannot quietly disarm it. */
    public void removePanicPassword(final char[] realPassword) {
        checkPassword(realPassword);
        loadKeys().ifPresent(keys -> {
            keys.setPanicSalt(null);
            keys.setPanicHash(null);
            dataManager.save(keys);
        });
    }

    public boolean hasPanicPassword() {
        return loadKeys().map(k -> k.getPanicHash() != null).orElse(false);
    }

    /**
     * Dead man's switch: erase the diary after {@code days} without logging in; null turns it off.
     * Needs the secret password.
     */
    public void setDeadmanDays(final Integer days, final char[] realPassword) {
        checkPassword(realPassword);
        loadKeys().ifPresent(keys -> {
            keys.setDeadmanDays(days);
            keys.setLastSeen(OffsetDateTime.now(clock));
            dataManager.save(keys);
        });
    }

    public Optional<Integer> deadmanDays() {
        return loadKeys().map(UserKeys::getDeadmanDays);
    }

    /** Whole days left before the dead man's switch erases the diary, if it is on. */
    public Optional<Long> deadmanDaysLeft() {
        return loadKeys().filter(k -> k.getDeadmanDays() != null && k.getLastSeen() != null)
                .map(k -> {
                    long minutes = Duration.between(OffsetDateTime.now(clock),
                            k.getLastSeen().plusDays(k.getDeadmanDays())).toMinutes();
                    return minutes <= 0 ? 0 : (minutes + 24 * 60 - 1) / (24 * 60); // started days count
                });
    }

    /** The user logged in or opened the diary: the dead man's switch starts over. */
    public void markSeen() {
        loadKeys().filter(k -> k.getDeadmanDays() != null).ifPresent(keys -> {
            keys.setLastSeen(OffsetDateTime.now(clock));
            dataManager.save(keys);
        });
    }

    private boolean isPanic(final UserKeys keys, final char[] password) {
        if (keys.getPanicHash() == null) {
            return false;
        }
        ArgonParams params = new ArgonParams(keys.getPanicArgonMemoryKib(), keys.getPanicArgonIterations(),
                keys.getPanicArgonParallelism());
        byte[] hash = derive(password, keys.getPanicSalt(), params);
        try {
            return java.security.MessageDigest.isEqual(hash, keys.getPanicHash());
        } finally {
            Arrays.fill(hash, (byte) 0);
        }
    }

    /** Erases everything and opens a fresh, empty diary under the panic password. */
    private void panic(final char[] panicPassword) {
        User user = currentUser();
        eraseUser(user.getId());
        failures.remove(user.getId());
        setup(panicPassword.clone());
    }

    private static String normalized(final char[] password) {
        return Normalizer.normalize(CharBuffer.wrap(password), Normalizer.Form.NFC);
    }

    /** "Hide all": wipes the private key; every open tab of the user hides what it shows. */
    public void lock() {
        UUID userId = currentUser().getId();
        keyStore.remove(userId);
        // always: screens written blind (no key) must hide too
        publish(userId, true);
    }

    public boolean isUnlocked() {
        return keyStore.contains(currentUser().getId());
    }

    public void touch() {
        keyStore.touch(currentUser().getId());
    }

    public void changePassword(final char[] oldPassword, final char[] newPassword) {
        UUID userId = currentUser().getId();
        try {
            UserKeys keys = loadKeys().orElseThrow(() -> new IllegalStateException("No keys"));
            checkThrottle(userId);
            byte[] privateKey;
            try {
                privateKey = unwrap(keys, oldPassword);
            } catch (WrongVaultPasswordException e) {
                registerFailure(userId);
                throw e;
            }
            failures.remove(userId);
            if (isPanic(keys, newPassword)) {
                Arrays.fill(privateKey, (byte) 0);
                throw new IllegalArgumentException("The secret password must differ from the panic password");
            }
            try {
                wrap(keys, privateKey, newPassword, properties.argonParams());
                dataManager.save(keys);
            } finally {
                Arrays.fill(privateKey, (byte) 0);
            }
        } finally {
            Arrays.fill(oldPassword, '\0');
            Arrays.fill(newPassword, '\0');
        }
    }

    /**
     * "Erase diary": deletes every sealed document of the user, their shared template copies and the keys,
     * in one transaction. Afterwards a new secret password can be set.
     */
    public void erase() {
        User user = currentUser();
        eraseUser(user.getId());
        failures.remove(user.getId());
    }

    /** Deletes the user's sealed documents, shared template copies and keys in one transaction. */
    public void eraseUser(final UUID userId) {
        SaveContext context = new SaveContext();
        dataManager.load(SealedDocument.class).query("e.owner.id = ?1", userId).list()
                .forEach(context::removing);
        dataManager.load(PracticeTemplate.class).query("e.owner.id = ?1 and e.builtIn = false", userId).list()
                .forEach(context::removing);
        dataManager.load(UserKeys.class).query("e.user.id = ?1", userId).optional().ifPresent(context::removing);
        dataManager.save(context);
        keyStore.remove(userId);
        events.publishEvent(new VaultStateChangedEvent(this, userId, true, true));
    }

    /**
     * The public key documents are sealed to. While the diary is open it comes from the private key in
     * memory; while hidden it can only be taken from the database, unverified.
     */
    public byte[] publicKey() {
        Optional<byte[]> privateKey = keyStore.get(currentUser().getId());
        if (privateKey.isPresent()) {
            try {
                return crypto.publicKeyOf(privateKey.get());
            } finally {
                Arrays.fill(privateKey.get(), (byte) 0);
            }
        }
        return loadKeys().map(UserKeys::getPublicKey)
                .orElseThrow(() -> new IllegalStateException("No keys"));
    }

    /**
     * Whether the stored public key had been replaced (seen at the last "Open"; it is fixed then). Documents
     * written blind since then may have been sealed to someone else and show as damaged. Reading clears it.
     */
    public boolean takeKeyAlarm() {
        return keyAlarms.remove(currentUser().getId()) != null;
    }

    private void verifyPublicKey(final UserKeys keys, final byte[] privateKey) {
        byte[] actual = crypto.publicKeyOf(privateKey);
        if (!java.security.MessageDigest.isEqual(actual, keys.getPublicKey())) {
            log.warn("Stored public key of user {} did not match the private key; restored", keys.getUser().getId());
            keys.setPublicKey(actual);
            dataManager.save(keys);
            keyAlarms.put(currentUser().getId(), Boolean.TRUE);
        }
    }

    /** A copy of the private key; the caller wipes it. Throws {@link VaultLockedException} while hidden. */
    public byte[] privateKey() {
        return keyStore.get(currentUser().getId()).orElseThrow(VaultLockedException::new);
    }

    private void publish(final UUID userId, final boolean locked) {
        events.publishEvent(new VaultStateChangedEvent(this, userId, locked));
    }

    private void wrap(final UserKeys keys, final byte[] privateKey, final char[] password, final ArgonParams params) {
        byte[] salt = crypto.randomBytes(16);
        byte[] kek = derive(password, salt, params);
        try {
            Sealed sealed = crypto.encrypt(kek, privateKey, wrapAad(currentUser()));
            keys.setSalt(salt);
            keys.setWrappedPrivateKey(sealed.cipher());
            keys.setWrapNonce(sealed.nonce());
            keys.setArgonMemoryKib(params.memoryKib());
            keys.setArgonIterations(params.iterations());
            keys.setArgonParallelism(params.parallelism());
        } finally {
            Arrays.fill(kek, (byte) 0);
        }
    }

    private byte[] unwrap(final UserKeys keys, final char[] password) {
        ArgonParams params = new ArgonParams(keys.getArgonMemoryKib(), keys.getArgonIterations(),
                keys.getArgonParallelism());
        byte[] kek = derive(password, keys.getSalt(), params);
        try {
            return crypto.decrypt(kek, new Sealed(keys.getWrappedPrivateKey(), keys.getWrapNonce()),
                    wrapAad(currentUser()));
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

    /** AAD the private key is wrapped with; part of the export so the key can be unwrapped elsewhere. */
    public String wrapAadText(final User user) {
        return "keys:" + user.getId();
    }

    private byte[] wrapAad(final User user) {
        return wrapAadText(user).getBytes(StandardCharsets.UTF_8);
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

    private Optional<UserKeys> loadKeys() {
        return dataManager.load(UserKeys.class)
                .query("e.user.id = ?1", currentUser().getId())
                .optional();
    }

    private User currentUser() {
        return (User) currentAuthentication.getUser();
    }
}
