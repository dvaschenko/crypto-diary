package com.company.diary.entity;

import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Lob;

/**
 * Text that can be locked. When locked, only {@code cipher} and {@code nonce} are stored;
 * the plaintext lives in the UI only.
 */
@JmixEntity(name = "diary_SecretText")
@Embeddable
public class SecretText {

    @Column(name = "LOCKED", nullable = false)
    private Boolean locked = false;

    @Lob
    @Column(name = "PLAIN")
    private String plain;

    @Column(name = "CIPHER")
    private byte[] cipher;

    @Column(name = "NONCE")
    private byte[] nonce;

    @Column(name = "LOST", nullable = false)
    private Boolean lost = false;

    public Boolean getLocked() {
        return locked;
    }

    public void setLocked(final Boolean locked) {
        this.locked = locked;
    }

    public String getPlain() {
        return plain;
    }

    public void setPlain(final String plain) {
        this.plain = plain;
    }

    public byte[] getCipher() {
        return cipher;
    }

    public void setCipher(final byte[] cipher) {
        this.cipher = cipher;
    }

    public byte[] getNonce() {
        return nonce;
    }

    public void setNonce(final byte[] nonce) {
        this.nonce = nonce;
    }

    public Boolean getLost() {
        return lost;
    }

    public void setLost(final Boolean lost) {
        this.lost = lost;
    }

    @Override
    public String toString() {
        return "SecretText[locked=" + locked + ", lost=" + lost + "]";
    }
}
