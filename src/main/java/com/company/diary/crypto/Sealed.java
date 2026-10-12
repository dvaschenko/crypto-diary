package com.company.diary.crypto;

public record Sealed(byte[] cipher, byte[] nonce) {
}
