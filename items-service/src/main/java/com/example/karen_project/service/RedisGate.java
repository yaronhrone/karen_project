package com.example.karen_project.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * A circuit breaker for Redis. Redis is only a cache here: when it is down the site must be as
 * fast as it is without it. After one failed call nobody asks Redis again for COOLDOWN_MILLIS,
 * so a dead Redis costs one quick failure instead of a wait on every call.
 */
@Component
public class RedisGate {

    private static final Logger log = LoggerFactory.getLogger(RedisGate.class);
    static final long COOLDOWN_MILLIS = 30_000;

    private volatile long closedUntil;

    public boolean available() {
        return System.currentTimeMillis() >= closedUntil;
    }

    public void failed(String what, Exception e) {
        boolean wasAvailable = available();
        closedUntil = System.currentTimeMillis() + COOLDOWN_MILLIS;
        if (wasAvailable) {
            log.warn("Redis unavailable ({}): skipping it for {} s - {}", what, COOLDOWN_MILLIS / 1000, e.toString());
        }
    }
}
