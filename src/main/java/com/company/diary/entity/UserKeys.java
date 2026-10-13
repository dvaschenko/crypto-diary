package com.company.diary.entity;

import io.jmix.core.entity.annotation.JmixGeneratedValue;
import io.jmix.core.entity.annotation.SystemLevel;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.*;

import java.util.UUID;

/**
 * The user's X25519 key pair. The private key is wrapped by a key derived from the secret password.
 */
@JmixEntity
@SystemLevel
@Table(name = "USER_KEYS", uniqueConstraints = {
        @UniqueConstraint(name = "IDX_USER_KEYS_USER", columnNames = "USER_ID")
})
@Entity
public class UserKeys {

    @JmixGeneratedValue
    @Id
    @Column(name = "ID", nullable = false)
    private UUID id;

    @Version
    @Column(name = "VERSION", nullable = false)
    private Integer version;

    @JoinColumn(name = "USER_ID", nullable = false)
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    private User user;

    @Column(name = "PUBLIC_KEY", nullable = false)
    private byte[] publicKey;

    @Column(name = "WRAPPED_PRIVATE_KEY", nullable = false)
    private byte[] wrappedPrivateKey;

    @Column(name = "WRAP_NONCE", nullable = false)
    private byte[] wrapNonce;

    @Column(name = "SALT", nullable = false)
    private byte[] salt;

    @Column(name = "ARGON_MEMORY_KIB", nullable = false)
    private Integer argonMemoryKib;

    @Column(name = "ARGON_ITERATIONS", nullable = false)
    private Integer argonIterations;

    @Column(name = "ARGON_PARALLELISM", nullable = false)
    private Integer argonParallelism;

    @Column(name = "FORMAT_VERSION", nullable = false)
    private Integer formatVersion = 1;

    @Column(name = "PANIC_SALT")
    private byte[] panicSalt;

    @Column(name = "PANIC_HASH")
    private byte[] panicHash;

    @Column(name = "PANIC_ARGON_MEMORY_KIB")
    private Integer panicArgonMemoryKib;

    @Column(name = "PANIC_ARGON_ITERATIONS")
    private Integer panicArgonIterations;

    @Column(name = "PANIC_ARGON_PARALLELISM")
    private Integer panicArgonParallelism;

    @Column(name = "DEADMAN_DAYS")
    private Integer deadmanDays;

    @Column(name = "LAST_SEEN")
    private java.time.OffsetDateTime lastSeen;

    public UUID getId() {
        return id;
    }

    public void setId(final UUID id) {
        this.id = id;
    }

    public Integer getVersion() {
        return version;
    }

    public void setVersion(final Integer version) {
        this.version = version;
    }

    public User getUser() {
        return user;
    }

    public void setUser(final User user) {
        this.user = user;
    }

    public byte[] getPublicKey() {
        return publicKey;
    }

    public void setPublicKey(final byte[] publicKey) {
        this.publicKey = publicKey;
    }

    public byte[] getWrappedPrivateKey() {
        return wrappedPrivateKey;
    }

    public void setWrappedPrivateKey(final byte[] wrappedPrivateKey) {
        this.wrappedPrivateKey = wrappedPrivateKey;
    }

    public byte[] getWrapNonce() {
        return wrapNonce;
    }

    public void setWrapNonce(final byte[] wrapNonce) {
        this.wrapNonce = wrapNonce;
    }

    public byte[] getSalt() {
        return salt;
    }

    public void setSalt(final byte[] salt) {
        this.salt = salt;
    }

    public Integer getArgonMemoryKib() {
        return argonMemoryKib;
    }

    public void setArgonMemoryKib(final Integer argonMemoryKib) {
        this.argonMemoryKib = argonMemoryKib;
    }

    public Integer getArgonIterations() {
        return argonIterations;
    }

    public void setArgonIterations(final Integer argonIterations) {
        this.argonIterations = argonIterations;
    }

    public Integer getArgonParallelism() {
        return argonParallelism;
    }

    public void setArgonParallelism(final Integer argonParallelism) {
        this.argonParallelism = argonParallelism;
    }

    public Integer getFormatVersion() {
        return formatVersion;
    }

    public void setFormatVersion(final Integer formatVersion) {
        this.formatVersion = formatVersion;
    }
    public byte[] getPanicSalt() {
        return panicSalt;
    }

    public void setPanicSalt(final byte[] panicSalt) {
        this.panicSalt = panicSalt;
    }

    public byte[] getPanicHash() {
        return panicHash;
    }

    public void setPanicHash(final byte[] panicHash) {
        this.panicHash = panicHash;
    }

    public Integer getDeadmanDays() {
        return deadmanDays;
    }

    public void setDeadmanDays(final Integer deadmanDays) {
        this.deadmanDays = deadmanDays;
    }

    public java.time.OffsetDateTime getLastSeen() {
        return lastSeen;
    }

    public void setLastSeen(final java.time.OffsetDateTime lastSeen) {
        this.lastSeen = lastSeen;
    }

    public Integer getPanicArgonMemoryKib() {
        return panicArgonMemoryKib;
    }

    public void setPanicArgonMemoryKib(final Integer panicArgonMemoryKib) {
        this.panicArgonMemoryKib = panicArgonMemoryKib;
    }

    public Integer getPanicArgonIterations() {
        return panicArgonIterations;
    }

    public void setPanicArgonIterations(final Integer panicArgonIterations) {
        this.panicArgonIterations = panicArgonIterations;
    }

    public Integer getPanicArgonParallelism() {
        return panicArgonParallelism;
    }

    public void setPanicArgonParallelism(final Integer panicArgonParallelism) {
        this.panicArgonParallelism = panicArgonParallelism;
    }
}
