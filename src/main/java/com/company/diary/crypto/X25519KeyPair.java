package com.company.diary.crypto;

/** Raw 32-byte X25519 keys, so callers can wipe the private one. */
public record X25519KeyPair(byte[] publicKey, byte[] privateKey) {
}
