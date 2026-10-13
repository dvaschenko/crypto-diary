package com.company.diary.vault;

/** How strong an own secret password is; {@code hint} explains a weak one. */
public record PasswordCheck(boolean strongEnough, double entropyBits, String hint) {
}
