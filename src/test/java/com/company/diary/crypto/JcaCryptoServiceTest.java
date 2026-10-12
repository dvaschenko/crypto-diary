package com.company.diary.crypto;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.*;

class JcaCryptoServiceTest {

    private final JcaCryptoService crypto = new JcaCryptoService();
    private final byte[] key = crypto.randomBytes(32);
    private final byte[] aad = "Block:1:1".getBytes(StandardCharsets.UTF_8);

    @Test
    void roundTrip() {
        Sealed sealed = crypto.encrypt(key, "секрет".getBytes(StandardCharsets.UTF_8), aad);
        assertThat(new String(crypto.decrypt(key, sealed, aad), StandardCharsets.UTF_8)).isEqualTo("секрет");
    }

    @Test
    void encryptsEmptyPlaintext() {
        Sealed sealed = crypto.encrypt(key, new byte[0], aad);
        assertThat(crypto.decrypt(key, sealed, aad)).isEmpty();
    }

    @Test
    void wrongKeyFails() {
        Sealed sealed = crypto.encrypt(key, "x".getBytes(StandardCharsets.UTF_8), aad);
        assertThatThrownBy(() -> crypto.decrypt(crypto.randomBytes(32), sealed, aad))
                .isInstanceOf(CryptoException.class);
    }

    @Test
    void tamperedCipherFails() {
        Sealed sealed = crypto.encrypt(key, "x".getBytes(StandardCharsets.UTF_8), aad);
        sealed.cipher()[0] ^= 1;
        assertThatThrownBy(() -> crypto.decrypt(key, sealed, aad)).isInstanceOf(CryptoException.class);
    }

    @Test
    void otherAadFails() {
        Sealed sealed = crypto.encrypt(key, "x".getBytes(StandardCharsets.UTF_8), aad);
        byte[] otherAad = "Block:2:1".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> crypto.decrypt(key, sealed, otherAad)).isInstanceOf(CryptoException.class);
    }

    @Test
    void freshNonceEveryTime() {
        byte[] plain = "x".getBytes(StandardCharsets.UTF_8);
        Sealed a = crypto.encrypt(key, plain, aad);
        Sealed b = crypto.encrypt(key, plain, aad);
        assertThat(a.nonce()).hasSize(12).isNotEqualTo(b.nonce());
    }

    @Test
    void argon2idReferenceVector() {
        // phc-winner-argon2 src/test.c: Argon2id v1.3, t=2, m=2^16, p=1, "password"/"somesalt"
        byte[] out = crypto.deriveKey("password".toCharArray(),
                "somesalt".getBytes(StandardCharsets.US_ASCII), new ArgonParams(65536, 2, 1));
        assertThat(HexFormat.of().formatHex(out))
                .isEqualTo("09316115d5cf24ed5a15a31a3ba326e5cf32edc24702987c02b6566f61913cf7");
    }
}
