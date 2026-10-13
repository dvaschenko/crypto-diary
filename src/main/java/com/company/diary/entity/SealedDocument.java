package com.company.diary.entity;

import io.jmix.core.entity.annotation.JmixGeneratedValue;
import io.jmix.core.entity.annotation.SystemLevel;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.*;

import java.util.UUID;

/**
 * Anything personal (entry, mood check-in, private template, own tag), sealed to the owner's public key.
 * Type, dates and contents are all inside the ciphertext.
 */
@JmixEntity
@SystemLevel
@Table(name = "SEALED_DOCUMENT", indexes = {
        @Index(name = "IDX_SEALED_DOCUMENT_OWNER", columnList = "OWNER_ID")
})
@Entity
public class SealedDocument {

    @JmixGeneratedValue
    @Id
    @Column(name = "ID", nullable = false)
    private UUID id;

    @Version
    @Column(name = "VERSION", nullable = false)
    private Integer version;

    @JoinColumn(name = "OWNER_ID", nullable = false)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private User owner;

    @Column(name = "EPHEMERAL_KEY", nullable = false)
    private byte[] ephemeralKey;

    @Column(name = "NONCE", nullable = false)
    private byte[] nonce;

    @Column(name = "CIPHER", nullable = false)
    private byte[] cipher;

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

    public User getOwner() {
        return owner;
    }

    public void setOwner(final User owner) {
        this.owner = owner;
    }

    public byte[] getEphemeralKey() {
        return ephemeralKey;
    }

    public void setEphemeralKey(final byte[] ephemeralKey) {
        this.ephemeralKey = ephemeralKey;
    }

    public byte[] getNonce() {
        return nonce;
    }

    public void setNonce(final byte[] nonce) {
        this.nonce = nonce;
    }

    public byte[] getCipher() {
        return cipher;
    }

    public void setCipher(final byte[] cipher) {
        this.cipher = cipher;
    }
}
