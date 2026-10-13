package com.company.diary.crypto;

/**
 * Stateless crypto primitives. Keys are raw 32-byte arrays so callers can wipe them.
 */
public interface CryptoService {

    byte[] deriveKey(char[] password, byte[] salt, ArgonParams params);

    byte[] randomBytes(int length);

    Sealed encrypt(byte[] key, byte[] plain, byte[] aad);

    byte[] decrypt(byte[] key, Sealed sealed, byte[] aad);

    X25519KeyPair generateX25519();

    byte[] publicKeyOf(byte[] privateKey);

    /** Seals {@code plain} so that only the holder of the matching private key can open it. */
    SealedBox seal(byte[] recipientPublicKey, byte[] plain, byte[] aad);

    byte[] open(byte[] recipientPrivateKey, SealedBox box, byte[] aad);
}
