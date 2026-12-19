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
    @Autowired
    private ObjectMapper mapper;
    @Value("${app-cache.enabled:true}")
    private boolean enabled;
    @Value("${app-cache.ttl-minutes:10}")
    private long ttlMinutes;

    // Redis may outlive a deploy; a migration at startup can change rows without evicting. Start clean.
    @EventListener(ApplicationReadyEvent.class)
    void clearOnStartup() {
        if (!enabled || redis == null) {
            return;
        }
        try {
            var keys = redis.keys(PREFIX + "*");
            if (keys != null && !keys.isEmpty()) {
                redis.delete(keys);
            }
        } catch (Exception e) {
            log.warn("cache not cleared at startup: {}", e.toString());
        }
    }

    public <T> T get(String key, TypeReference<T> type, Supplier<T> loader) {
        if (!enabled || redis == null) {
            return loader.get();
        }
        String fullKey = PREFIX + key;
        try {
            String json = redis.opsForValue().get(fullKey);
            if (json != null) {
                return mapper.readValue(json, type);
            }
        } catch (Exception e) {
            log.warn("cache read failed for {}: {}", key, e.toString());
        }
        T value = loader.get();
        if (value != null) {
            try {
                redis.opsForValue().set(fullKey, mapper.writeValueAsString(value), Duration.ofMinutes(ttlMinutes));
            } catch (Exception e) {
                log.warn("cache write failed for {}: {}", key, e.toString());
            }
        }
        return value;
    }

    public void evict(String... keys) {
        if (!enabled || redis == null) {
            return;
        }
        for (String key : keys) {
            try {
                redis.delete(PREFIX + key);
            } catch (Exception e) {
                log.warn("cache evict failed for {}: {}", key, e.toString());
            }
        }
    }
}
