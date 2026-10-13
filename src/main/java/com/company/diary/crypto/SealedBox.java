package com.company.diary.crypto;

/** A message sealed to a public key: one-time sender key, GCM nonce, ciphertext with tag. */
public record SealedBox(byte[] ephemeralKey, byte[] nonce, byte[] cipher) {
}
