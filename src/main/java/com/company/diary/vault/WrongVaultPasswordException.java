package com.company.diary.vault;

public class WrongVaultPasswordException extends RuntimeException {
    public WrongVaultPasswordException() {
        super("Wrong secret password");
    }
}
