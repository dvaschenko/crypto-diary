package com.company.diary.crypto;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SealedBoxTest {

    private final JcaCryptoService crypto = new JcaCryptoService();
    private final byte[] aad = "doc:1:2:v1".getBytes(StandardCharsets.UTF_8);

    private static byte[] hex(String s) {
        return HexFormat.of().parseHex(s);
    }

    @Test
    void publicKeyMatchesRfc7748Vectors() {
        // RFC 7748, section 6.1
        assertThat(crypto.publicKeyOf(hex("77076d0a7318a57d3c16c17251b26645df4c2f87ebc0992ab177fba51db92c2a")))
                .isEqualTo(hex("8520f0098930a754748b7ddcb43ef75a0dbf3a0d26381af4eba4a98eaa9b4e6a"));
        assertThat(crypto.publicKeyOf(hex("5dab087e624a8a4b79e17f8b83800ee66f3bb1292618b6fd1c2f8b27ff88e0eb")))
                .isEqualTo(hex("de9edb7d7b7dc1b4d35b61c2ece435373f8343c85b78674dadfc7e146f882b4f"));
    }

    @Test
    void sealNeedsOnlyThePublicKeyAndOpensWithThePrivateOne() {
        X25519KeyPair pair = crypto.generateX25519();
        SealedBox box = crypto.seal(pair.publicKey(), "тайна".getBytes(StandardCharsets.UTF_8), aad);
        assertThat(new String(crypto.open(pair.privateKey(), box, aad), StandardCharsets.UTF_8)).isEqualTo("тайна");
        assertThat(crypto.publicKeyOf(pair.privateKey())).isEqualTo(pair.publicKey());
    }

    @Test
    void eachSealUsesFreshEphemeralKeyAndNonce() {
        X25519KeyPair pair = crypto.generateX25519();
        byte[] plain = "same".getBytes(StandardCharsets.UTF_8);
        SealedBox a = crypto.seal(pair.publicKey(), plain, aad);
        SealedBox b = crypto.seal(pair.publicKey(), plain, aad);
        assertThat(a.ephemeralKey()).isNotEqualTo(b.ephemeralKey());
        assertThat(a.nonce()).isNotEqualTo(b.nonce());
        assertThat(a.cipher()).isNotEqualTo(b.cipher());
        assertThat(a.ephemeralKey()).hasSize(32);
        assertThat(a.nonce()).hasSize(12);
    }

    @Test
    void wrongPrivateKeyFails() {
        X25519KeyPair pair = crypto.generateX25519();
        SealedBox box = crypto.seal(pair.publicKey(), "x".getBytes(StandardCharsets.UTF_8), aad);
        assertThatThrownBy(() -> crypto.open(crypto.generateX25519().privateKey(), box, aad))
                .isInstanceOf(CryptoException.class);
    }

    @Test
    void tamperedCipherEphemeralKeyOrAadFails() {
        X25519KeyPair pair = crypto.generateX25519();
        SealedBox box = crypto.seal(pair.publicKey(), "x".getBytes(StandardCharsets.UTF_8), aad);
        byte[] cipher = box.cipher().clone();
        cipher[0] ^= 1;
        assertThatThrownBy(() -> crypto.open(pair.privateKey(), new SealedBox(box.ephemeralKey(), box.nonce(), cipher),
                aad)).isInstanceOf(CryptoException.class);
        byte[] eph = box.ephemeralKey().clone();
        eph[0] ^= 1;
        assertThatThrownBy(() -> crypto.open(pair.privateKey(), new SealedBox(eph, box.nonce(), box.cipher()), aad))
                .isInstanceOf(CryptoException.class);
        assertThatThrownBy(() -> crypto.open(pair.privateKey(), box, "doc:1:3:v1".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(CryptoException.class);
    }
}
