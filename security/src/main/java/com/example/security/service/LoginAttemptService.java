package com.example.security.service;

import com.example.security.repository.LoginAttemptRepository;
import com.example.security.repository.LoginAttemptRepository.Attempt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Locale;

// Stops password guessing: after MAX_FAILURES wrong passwords for the same
// email, that account cannot log in for LOCK_DURATION. Kept in the database
// (not in memory), so a restart or a new deploy does not clear a lock. Emails
// that do not exist are counted the same way, so the answer never reveals
// which accounts exist.
@Service
public class LoginAttemptService {
    static final int MAX_FAILURES = 5;
    static final long LOCK_MILLIS = Duration.ofHours(5).toMillis();

    @Autowired
    private LoginAttemptRepository repository;

    public static String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    // Throws AccountLockedException while the account is locked.
    public void assertNotLocked(String email) {
        Attempt attempt = repository.find(normalize(email));
        long remaining = remainingLockMillis(attempt, System.currentTimeMillis());
        if (remaining > 0) {
            throw new AccountLockedException(remaining);
        }
    }

    public void recordFailure(String email) {
        String key = normalize(email);
        long now = System.currentTimeMillis();
        Attempt next = afterFailure(repository.find(key), now);
        repository.save(key, next.failedCount(), next.lockedUntilMillis());
        repository.deleteExpired(now);
    }

    public void recordSuccess(String email) {
        repository.delete(normalize(email));
    }

    // A completed "forgot password" reset proves the owner has the mailbox, so it also lifts the lock.
    public void clear(String email) {
        repository.delete(normalize(email));
    }

    // Time left on the lock; 0 when there is none (or it has run out).
    static long remainingLockMillis(Attempt attempt, long now) {
        if (attempt == null || attempt.lockedUntilMillis() <= now) {
            return 0;
        }
        return attempt.lockedUntilMillis() - now;
    }

    // The new state after one more wrong password. A lock that already ran
    // out starts the count again from zero.
    static Attempt afterFailure(Attempt before, long now) {
        int count = 0;
        if (before != null && !(before.lockedUntilMillis() > 0 && before.lockedUntilMillis() <= now)) {
            count = before.failedCount();
        }
        count++;
        if (count >= MAX_FAILURES) {
            return new Attempt(count, now + LOCK_MILLIS);
        }
        return new Attempt(count, 0);
    }

    // "5 שעות", "45 דקות" - for the message the customer sees.
    public static String describe(long millis) {
        long minutes = Math.max(1, (millis + 59_999) / 60_000);
        long hours = minutes / 60;
        long restMinutes = minutes % 60;
        if (hours == 0) {
            return minutes + " דקות";
        }
        if (restMinutes == 0) {
            return hours == 1 ? "שעה" : hours + " שעות";
        }
        return (hours == 1 ? "שעה" : hours + " שעות") + " ו-" + restMinutes + " דקות";
    }
}
