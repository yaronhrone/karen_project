package com.example.security.service;

import com.example.security.repository.LoginAttemptRepository.Attempt;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

// The lock: 5 wrong passwords, then 5 hours without trying.
class LoginAttemptRulesTests {

    private static final long NOW = 1_800_000_000_000L;
    private static final long FIVE_HOURS = Duration.ofHours(5).toMillis();

    @Test
    void theFifthWrongPasswordLocksTheAccountForFiveHours() {
        Attempt state = null;
        for (int i = 1; i <= 4; i++) {
            state = LoginAttemptService.afterFailure(state, NOW);
            assertThat(state.failedCount()).isEqualTo(i);
            assertThat(state.lockedUntilMillis()).isZero();
        }
        state = LoginAttemptService.afterFailure(state, NOW);
        assertThat(state.failedCount()).isEqualTo(5);
        assertThat(state.lockedUntilMillis()).isEqualTo(NOW + FIVE_HOURS);
    }

    @Test
    void fourFailuresDoNotLock() {
        Attempt four = new Attempt(4, 0);
        assertThat(LoginAttemptService.remainingLockMillis(four, NOW)).isZero();
    }

    @Test
    void aLockedAccountReportsTheTimeLeft() {
        Attempt locked = new Attempt(5, NOW + Duration.ofHours(2).toMillis());
        assertThat(LoginAttemptService.remainingLockMillis(locked, NOW)).isEqualTo(Duration.ofHours(2).toMillis());
    }

    @Test
    void afterFiveHoursTheAccountIsOpenAndCountsFromZero() {
        Attempt locked = new Attempt(5, NOW);
        long later = NOW + FIVE_HOURS + 1;
        assertThat(LoginAttemptService.remainingLockMillis(locked, later)).isZero();
        Attempt next = LoginAttemptService.afterFailure(locked, later);
        assertThat(next.failedCount()).isEqualTo(1);
        assertThat(next.lockedUntilMillis()).isZero();
    }

    @Test
    void emailsAreComparedWithoutCaseOrSpaces() {
        assertThat(LoginAttemptService.normalize("  Keren@Gmail.COM ")).isEqualTo("keren@gmail.com");
        assertThat(LoginAttemptService.normalize(null)).isEmpty();
    }

    @Test
    void remainingTimeIsDescribedInHebrew() {
        assertThat(LoginAttemptService.describe(Duration.ofHours(5).toMillis())).isEqualTo("5 שעות");
        assertThat(LoginAttemptService.describe(Duration.ofHours(1).toMillis())).isEqualTo("שעה");
        assertThat(LoginAttemptService.describe(Duration.ofMinutes(90).toMillis())).isEqualTo("שעה ו-30 דקות");
        assertThat(LoginAttemptService.describe(Duration.ofMinutes(150).toMillis())).isEqualTo("2 שעות ו-30 דקות");
        assertThat(LoginAttemptService.describe(Duration.ofMinutes(40).toMillis())).isEqualTo("40 דקות");
    }
}
