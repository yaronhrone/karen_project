package com.example.security.service;

// Thrown instead of checking a password while an account is locked after too
// many wrong passwords. Carries how long is left, for the message.
public class AccountLockedException extends RuntimeException {
    private final long remainingMillis;

    public AccountLockedException(long remainingMillis) {
        super("Account locked");
        this.remainingMillis = remainingMillis;
    }

    public long getRemainingMillis() {
        return remainingMillis;
    }
}
