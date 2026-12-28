package com.example.security.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Remembers the answer given to a request that carried an Idempotency-Key, so the same request
 * sent again (a double click, a retry after a dropped connection) gets the same answer without
 * being carried out twice. Lives in Redis for a day. Fails open like the other Redis helpers:
 * with Redis down nothing is remembered and requests simply run (OrderLock still keeps them
 * one at a time).
 */
@Component
public class IdempotencyStore {

    static final String PREFIX = "users:idem:";

    /** What was answered the first time. */
    public record Stored(int status, String contentType, String body) {}

    @Autowired(required = false)
    private StringRedisTemplate redis;
    @Autowired(required = false)
    private RedisGate gate;
    @Value("${idempotency.enabled:true}")
    private boolean enabled;
    @Value("${idempotency.ttl-hours:24}")
    private long ttlHours;

    private boolean usable() {
        return enabled && redis != null && (gate == null || gate.available());
    }

    public Stored find(String key) {
        if (!usable()) {
            return null;
        }
        try {
            String raw = redis.opsForValue().get(PREFIX + key);
            if (raw == null) {
                return null;
            }
            // status \n content type \n body
            int a = raw.indexOf('\n');
            int b = raw.indexOf('\n', a + 1);
            return new Stored(Integer.parseInt(raw.substring(0, a)), raw.substring(a + 1, b), raw.substring(b + 1));
        } catch (Exception e) {
            failed("idempotency read", e);
            return null;
        }
    }

    public void save(String key, Stored stored) {
        if (!usable()) {
            return;
        }
        try {
            String raw = stored.status() + "\n" + (stored.contentType() == null ? "" : stored.contentType()) + "\n" + stored.body();
            redis.opsForValue().set(PREFIX + key, raw, Duration.ofHours(ttlHours));
        } catch (Exception e) {
            failed("idempotency write", e);
        }
    }

    private void failed(String what, Exception e) {
        if (gate != null) {
            gate.failed(what, e);
        }
    }
}
