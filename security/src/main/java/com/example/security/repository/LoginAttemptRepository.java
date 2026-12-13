package com.example.security.repository;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class LoginAttemptRepository {
    public record Attempt(int failedCount, long lockedUntilMillis) {
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    public Attempt find(String email) {
        List<Attempt> found = jdbcTemplate.query(
                "SELECT failed_count, locked_until_ms FROM login_attempts WHERE email = ?",
                (rs, rowNum) -> new Attempt(rs.getInt("failed_count"), rs.getLong("locked_until_ms")),
                email);
        return found.isEmpty() ? null : found.getFirst();
    }

    // Insert-or-update in two steps so it works the same on H2 and Postgres.
    public void save(String email, int failedCount, long lockedUntilMillis) {
        int updated = jdbcTemplate.update(
                "UPDATE login_attempts SET failed_count = ?, locked_until_ms = ? WHERE email = ?",
                failedCount, lockedUntilMillis, email);
        if (updated == 0) {
            jdbcTemplate.update(
                    "INSERT INTO login_attempts (email, failed_count, locked_until_ms) VALUES (?, ?, ?)",
                    email, failedCount, lockedUntilMillis);
        }
    }

    public void delete(String email) {
        jdbcTemplate.update("DELETE FROM login_attempts WHERE email = ?", email);
    }

    // Housekeeping: rows whose lock is over and that have no recent failures left to count.
    public void deleteExpired(long nowMillis) {
        jdbcTemplate.update("DELETE FROM login_attempts WHERE locked_until_ms > 0 AND locked_until_ms < ?", nowMillis);
    }
}
