package com.company.diary.entity;

import io.jmix.core.entity.annotation.JmixGeneratedValue;
import io.jmix.core.entity.annotation.SystemLevel;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.*;

import java.util.UUID;

/**
 * The user's data key, wrapped by a key derived from the secret password.
 */
@JmixEntity
@SystemLevel
@Table(name = "USER_VAULT", uniqueConstraints = {
        @UniqueConstraint(name = "IDX_USER_VAULT_USER", columnNames = "USER_ID")
})
@Entity
public class UserVault {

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

    @Column(name = "WRAPPED_KEY", nullable = false)
    private byte[] wrappedKey;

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

    @Column(name = "KEY_VERSION", nullable = false)
    private Integer keyVersion = 1;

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

    public byte[] getWrappedKey() {
        return wrappedKey;
    }

    public void setWrappedKey(final byte[] wrappedKey) {
        this.wrappedKey = wrappedKey;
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

    public Integer getKeyVersion() {
        return keyVersion;
    }

    public void setKeyVersion(final Integer keyVersion) {
        this.keyVersion = keyVersion;
    }
}
