package com.company.diary.crypto;

import org.bouncycastle.crypto.agreement.X25519Agreement;
import org.bouncycastle.crypto.digests.SHA256Digest;
import org.bouncycastle.crypto.generators.HKDFBytesGenerator;
import org.bouncycastle.crypto.params.HKDFParameters;
import org.bouncycastle.crypto.params.X25519PrivateKeyParameters;
import org.bouncycastle.crypto.params.X25519PublicKeyParameters;
import org.bouncycastle.crypto.generators.Argon2BytesGenerator;
import org.bouncycastle.crypto.params.Argon2Parameters;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

@Component
public class JcaCryptoService implements CryptoService {

    private static final int KEY_BYTES = 32;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final byte[] BOX_INFO = "diary-doc-v1".getBytes(java.nio.charset.StandardCharsets.UTF_8);

    private final SecureRandom random = new SecureRandom();

    @Override
    public byte[] deriveKey(final char[] password, final byte[] salt, final ArgonParams params) {
        Argon2Parameters argon = new Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                .withSalt(salt)
                .withMemoryAsKB(params.memoryKib())
                .withIterations(params.iterations())
                .withParallelism(params.parallelism())
                .build();
        Argon2BytesGenerator generator = new Argon2BytesGenerator();
        generator.init(argon);
        byte[] key = new byte[KEY_BYTES];
        generator.generateBytes(password, key);
        return key;
    }

    @Override
    public byte[] randomBytes(final int length) {
        byte[] bytes = new byte[length];
        random.nextBytes(bytes);
        return bytes;
    }

    @Override
    public Sealed encrypt(final byte[] key, final byte[] plain, final byte[] aad) {
        byte[] nonce = randomBytes(NONCE_BYTES);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(aad);
            return new Sealed(cipher.doFinal(plain), nonce);
        } catch (GeneralSecurityException e) {
            throw new CryptoException("Encryption failed", e);
        }
    }

    @Override
    public byte[] decrypt(final byte[] key, final Sealed sealed, final byte[] aad) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(TAG_BITS, sealed.nonce()));
            cipher.updateAAD(aad);
            return cipher.doFinal(sealed.cipher());
        } catch (GeneralSecurityException e) {
            throw new CryptoException("Decryption failed", e);
        }
    }

    @Override
    public X25519KeyPair generateX25519() {
        X25519PrivateKeyParameters privateKey = new X25519PrivateKeyParameters(random);
        return new X25519KeyPair(privateKey.generatePublicKey().getEncoded(), privateKey.getEncoded());
    }

    @Override
    public byte[] publicKeyOf(final byte[] privateKey) {
        return new X25519PrivateKeyParameters(privateKey, 0).generatePublicKey().getEncoded();
    }

    @Override
    public SealedBox seal(final byte[] recipientPublicKey, final byte[] plain, final byte[] aad) {
        X25519KeyPair ephemeral = generateX25519();
        byte[] key = boxKey(ephemeral.privateKey(), recipientPublicKey, ephemeral.publicKey(), recipientPublicKey);
        try {
            Sealed sealed = encrypt(key, plain, aad);
            return new SealedBox(ephemeral.publicKey(), sealed.nonce(), sealed.cipher());
        } finally {
            Arrays.fill(key, (byte) 0);
            Arrays.fill(ephemeral.privateKey(), (byte) 0);
        }
    }

    @Override
    public byte[] open(final byte[] recipientPrivateKey, final SealedBox box, final byte[] aad) {
        byte[] recipientPublicKey = publicKeyOf(recipientPrivateKey);
        byte[] key = boxKey(recipientPrivateKey, box.ephemeralKey(), box.ephemeralKey(), recipientPublicKey);
        try {
            return decrypt(key, new Sealed(box.cipher(), box.nonce()), aad);
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    /** X25519 shared secret → HKDF-SHA256(salt = ephemeral public ‖ recipient public, info = diary-doc-v1). */
    private byte[] boxKey(final byte[] ownPrivate, final byte[] peerPublic, final byte[] ephemeralPublic,
                          final byte[] recipientPublic) {
        byte[] shared = new byte[32];
        try {
            X25519Agreement agreement = new X25519Agreement();
            agreement.init(new X25519PrivateKeyParameters(ownPrivate, 0));
            agreement.calculateAgreement(new X25519PublicKeyParameters(peerPublic, 0), shared, 0);
        } catch (RuntimeException e) {
            throw new CryptoException("Key agreement failed", e);
        }
        byte[] salt = new byte[64];
        System.arraycopy(ephemeralPublic, 0, salt, 0, 32);
        System.arraycopy(recipientPublic, 0, salt, 32, 32);
        HKDFBytesGenerator hkdf = new HKDFBytesGenerator(new SHA256Digest());
        hkdf.init(new HKDFParameters(shared, salt, BOX_INFO));
        byte[] key = new byte[KEY_BYTES];
        hkdf.generateBytes(key, 0, KEY_BYTES);
        Arrays.fill(shared, (byte) 0);
        return key;
    }
}
