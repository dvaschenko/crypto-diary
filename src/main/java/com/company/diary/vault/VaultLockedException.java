package com.company.diary.vault;

public class VaultLockedException extends RuntimeException {
    public VaultLockedException() {
        super("Diary vault is locked");
    }
}
