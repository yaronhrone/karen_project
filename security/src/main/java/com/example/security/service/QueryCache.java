package com.example.security.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.function.Supplier;

// A small read-through cache in Redis for data that is read often and changes
// rarely (delivery places, coupon definitions). Never for orders, stock or
// money that moves.
//
// Fails open on purpose: if Redis is down, slow, switched off, or holds
// something unreadable, the value simply comes from the database as before.
// Nothing here may ever make a request fail. Whoever changes the data must
// call evict() with the same key right after writing it.
@Component
public class QueryCache {
    private static final Logger log = LoggerFactory.getLogger(QueryCache.class);
    static final String PREFIX = "users:";

    @Autowired(required = false)
    private StringRedisTemplate redis;
    @Autowired(required = false)
    private RedisGate gate;
    @Autowired
    private ObjectMapper mapper;
    @Value("${app-cache.enabled:true}")
    private boolean enabled;
    @Value("${app-cache.ttl-minutes:10}")
    private long ttlMinutes;

    private boolean usable() {
        return enabled && redis != null && (gate == null || gate.available());
    }

    private void failed(String what, Exception e) {
        if (gate != null) {
            gate.failed(what, e);
        } else {
            log.warn("{}: {}", what, e.toString());
        }
    }

    // Redis may outlive a deploy; a migration at startup can change rows without evicting. Start clean.
    @EventListener(ApplicationReadyEvent.class)
    void clearOnStartup() {
        if (!usable()) {
            return;
        }
        try {
            var keys = redis.keys(PREFIX + "*");
            if (keys != null && !keys.isEmpty()) {
                redis.delete(keys);
            }
        } catch (Exception e) {
            failed("cache not cleared at startup", e);
        }
    }

    public <T> T get(String key, TypeReference<T> type, Supplier<T> loader) {
        if (!usable()) {
            return loader.get();
        }
        String fullKey = PREFIX + key;
        try {
            String json = redis.opsForValue().get(fullKey);
            if (json != null) {
                return mapper.readValue(json, type);
            }
        } catch (Exception e) {
            failed("cache read " + key, e);
        }
        T value = loader.get();
        if (value != null && usable()) {
            try {
                redis.opsForValue().set(fullKey, mapper.writeValueAsString(value), Duration.ofMinutes(ttlMinutes));
            } catch (Exception e) {
                failed("cache write " + key, e);
            }
        }
        return value;
    }

    // Never skipped by the gate: a skipped eviction would leave stale data for the whole TTL if
    // Redis comes back inside the cooldown. With the client failing fast it costs nothing.
    public void evict(String... keys) {
        if (!enabled || redis == null) {
            return;
        }
        for (String key : keys) {
            try {
                redis.delete(PREFIX + key);
            } catch (Exception e) {
                failed("cache evict " + key, e);
            }
        }
    }
}
