package com.example.security.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * One customer, one cart operation at a time.
 *
 * Adding to the cart, changing a box, picking delivery, applying a coupon and sending the
 * order all read "the customer's open order" and then change it. Two of them at the same
 * moment (a double tap, two tabs, a slow phone retrying) both saw "no open order" and each
 * created its own - and a double send could notify Keren twice. This lock makes the second
 * request wait for the first, so it sees what the first one did.
 *
 * Two layers:
 *  - a lock inside this JVM (always): it alone is enough while there is one users-service,
 *    which is how the site runs, and it keeps working when Redis is down;
 *  - a Redis lock (SET NX with a TTL) on top: it holds across several instances and is
 *    released by the TTL if the holder dies mid-request. Redis trouble never blocks a customer:
 *    on any Redis error the request goes on with the in-JVM lock, and Redis is not tried again
 *    for a short while so a dead Redis does not add a timeout to every request.
 */
@Component
public class OrderLock {

    private static final Logger log = LoggerFactory.getLogger(OrderLock.class);
    static final String PREFIX = "users:lock:order:";
    private static final int STRIPES = 256;
    private static final long RETRY_MILLIS = 25;
    private static final long REDIS_COOLDOWN_MILLIS = 30_000;
    // Delete only if the value is still ours: after the TTL has run out somebody else may hold it.
    private static final DefaultRedisScript<Long> RELEASE = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    @Autowired(required = false)
    private StringRedisTemplate redis;
    @Value("${order-lock.enabled:true}")
    private boolean enabled;
    @Value("${order-lock.use-redis:true}")
    private boolean useRedis;
    @Value("${order-lock.ttl-seconds:30}")
    private long ttlSeconds;
    @Value("${order-lock.wait-seconds:10}")
    private long waitSeconds;

    // A fixed set of locks shared by hash, so memory does not grow with the number of customers.
    // Two customers on the same stripe only ever wait for each other for the length of one request.
    private final ReentrantLock[] local = new ReentrantLock[STRIPES];
    private volatile long redisSkipUntil;

    public OrderLock() {
        for (int i = 0; i < STRIPES; i++) {
            local[i] = new ReentrantLock();
        }
    }

    /** Thrown when the customer's previous operation did not finish within the wait. */
    public static class BusyException extends RuntimeException {
        public BusyException() {
            super("יש פעולה אחרת בהזמנה שלך שעדיין מתבצעת");
        }
    }

    /** Held until closed. Closing twice is harmless. */
    public interface Handle extends AutoCloseable {
        @Override
        void close();
    }

    private static final Handle NOOP = () -> { };

    public Handle acquire(String owner) {
        if (!enabled || owner == null || owner.isBlank()) {
            return NOOP;
        }
        String name = owner.trim().toLowerCase(Locale.ROOT);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(waitSeconds);
        ReentrantLock mine = local[Math.floorMod(name.hashCode(), STRIPES)];
        boolean nested = mine.isHeldByCurrentThread();
        try {
            if (!mine.tryLock(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS)) {
                throw new BusyException();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusyException();
        }
        String key = PREFIX + name;
        String token = nested ? null : takeRedis(key, deadline, mine);
        return new Handle() {
            private boolean open = true;

            @Override
            public synchronized void close() {
                if (!open) {
                    return;
                }
                open = false;
                try {
                    if (token != null) {
                        releaseRedis(key, token);
                    }
                } finally {
                    mine.unlock();
                }
            }
        };
    }

    /** The Redis token when the Redis lock is held, null when it is not used or Redis is unavailable. */
    private String takeRedis(String key, long deadline, ReentrantLock mine) {
        if (!useRedis || redis == null || System.currentTimeMillis() < redisSkipUntil) {
            return null;
        }
        String token = UUID.randomUUID().toString();
        try {
            while (true) {
                if (Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key, token, Duration.ofSeconds(ttlSeconds)))) {
                    return token;
                }
                if (System.nanoTime() >= deadline) {
                    mine.unlock();
                    throw new BusyException();
                }
                Thread.sleep(RETRY_MILLIS);
            }
        } catch (BusyException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            mine.unlock();
            throw new BusyException();
        } catch (Exception e) {
            redisSkipUntil = System.currentTimeMillis() + REDIS_COOLDOWN_MILLIS;
            log.warn("order lock: Redis unavailable, using the in-process lock only: {}", e.toString());
            return null;
        }
    }

    private void releaseRedis(String key, String token) {
        try {
            redis.execute(RELEASE, List.of(key), token);
        } catch (Exception e) {
            // The TTL frees it anyway.
            log.warn("order lock: could not release {}, it will expire: {}", key, e.toString());
        }
    }
}
