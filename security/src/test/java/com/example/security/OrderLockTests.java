package com.example.security;

import com.example.security.service.OrderLock;
import com.example.security.service.RedisGate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// The lock's promises: one holder per customer at a time, a waiter gets in when the holder is
// done, Redis is asked for a 30 second lock and only ever releases its own, and Redis trouble
// never stops a customer.
class OrderLockTests {

    private StringRedisTemplate redis;
    private ValueOperations<String, String> ops;
    private OrderLock lock;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        lock = lockWith(redis, true, 1);
    }

    private static OrderLock lockWith(StringRedisTemplate redis, boolean useRedis, long waitSeconds) {
        OrderLock l = new OrderLock();
        ReflectionTestUtils.setField(l, "redis", redis);
        ReflectionTestUtils.setField(l, "gate", new RedisGate());
        ReflectionTestUtils.setField(l, "enabled", true);
        ReflectionTestUtils.setField(l, "useRedis", useRedis);
        ReflectionTestUtils.setField(l, "ttlSeconds", 30L);
        ReflectionTestUtils.setField(l, "waitSeconds", waitSeconds);
        return l;
    }

    @Test
    void onlyOneThreadAtATimeInsideTheSameCustomersLock() throws Exception {
        OrderLock inProcess = lockWith(null, false, 10);
        int[] counter = {0};            // deliberately not atomic: the lock is what keeps it exact
        AtomicInteger inside = new AtomicInteger();
        AtomicInteger overlaps = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(16);
        List<Future<?>> done = new ArrayList<>();
        for (int i = 0; i < 64; i++) {
            done.add(pool.submit(() -> {
                try (OrderLock.Handle h = inProcess.acquire("Dana@Example.com")) {
                    if (inside.incrementAndGet() > 1) overlaps.incrementAndGet();
                    int v = counter[0];
                    Thread.sleep(1);
                    counter[0] = v + 1;
                    inside.decrementAndGet();
                }
                return null;
            }));
        }
        for (Future<?> f : done) f.get(30, TimeUnit.SECONDS);
        pool.shutdown();
        assertThat(overlaps.get()).isZero();
        assertThat(counter[0]).isEqualTo(64);
    }

    @Test
    void theSameCustomerIsMatchedIgnoringCaseAndSpaces() throws Exception {
        OrderLock inProcess = lockWith(null, false, 1);
        try (OrderLock.Handle first = inProcess.acquire("dana@example.com")) {
            CountDownLatch gotIt = new CountDownLatch(1);
            Thread other = new Thread(() -> {
                try (OrderLock.Handle h = inProcess.acquire("  DANA@example.com ")) {
                    gotIt.countDown();
                } catch (OrderLock.BusyException busy) {
                    // expected: the first holder still has it
                }
            });
            other.start();
            other.join(3000);
            assertThat(gotIt.getCount()).isEqualTo(1);
        }
    }

    @Test
    void aWaiterGetsInAsSoonAsTheHolderIsDone() throws Exception {
        OrderLock inProcess = lockWith(null, false, 5);
        OrderLock.Handle first = inProcess.acquire("dana@example.com");
        ExecutorService pool = Executors.newSingleThreadExecutor();
        Future<Boolean> waiter = pool.submit(() -> {
            try (OrderLock.Handle h = inProcess.acquire("dana@example.com")) {
                return true;
            }
        });
        Thread.sleep(150);
        assertThat(waiter.isDone()).isFalse();
        first.close();
        assertThat(waiter.get(3, TimeUnit.SECONDS)).isTrue();
        pool.shutdown();
    }

    @Test
    void whenTheHolderTakesTooLongTheWaiterIsToldItIsBusy() throws Exception {
        OrderLock inProcess = lockWith(null, false, 0);
        try (OrderLock.Handle first = inProcess.acquire("dana@example.com")) {
            ExecutorService pool = Executors.newSingleThreadExecutor();
            Future<?> waiter = pool.submit(() -> inProcess.acquire("dana@example.com"));
            assertThatThrownBy(() -> waiter.get(3, TimeUnit.SECONDS)).hasCauseInstanceOf(OrderLock.BusyException.class);
            pool.shutdown();
        }
    }

    @Test
    void differentCustomersDoNotWaitForEachOther() throws Exception {
        OrderLock inProcess = lockWith(null, false, 0);
        try (OrderLock.Handle a = inProcess.acquire("a@example.com")) {
            ExecutorService pool = Executors.newSingleThreadExecutor();
            // Pick a second customer that does not share a stripe with the first.
            String other = null;
            for (int i = 0; i < 1000 && other == null; i++) {
                String candidate = "other" + i + "@example.com";
                if (Math.floorMod(candidate.hashCode(), 256) != Math.floorMod("a@example.com".hashCode(), 256)) other = candidate;
            }
            String second = other;
            assertThat(pool.submit(() -> { try (OrderLock.Handle h = inProcess.acquire(second)) { return true; } })
                    .get(3, TimeUnit.SECONDS)).isTrue();
            pool.shutdown();
        }
    }

    @Test
    void theSameThreadCanTakeItAgainWithoutDeadlock() {
        OrderLock inProcess = lockWith(null, false, 1);
        try (OrderLock.Handle outer = inProcess.acquire("dana@example.com");
             OrderLock.Handle inner = inProcess.acquire("dana@example.com")) {
            assertThat(inner).isNotNull();
        }
    }

    @Test
    void redisIsAskedForA30SecondLockAndReleasedByItsOwnToken() {
        when(ops.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        try (OrderLock.Handle h = lock.acquire("Dana@example.com")) {
            verify(ops).setIfAbsent(eq("users:lock:order:dana@example.com"), anyString(), eq(Duration.ofSeconds(30)));
        }
        @SuppressWarnings("unchecked")
        org.mockito.ArgumentCaptor<List<String>> keys = org.mockito.ArgumentCaptor.forClass(List.class);
        org.mockito.ArgumentCaptor<Object> token = org.mockito.ArgumentCaptor.forClass(Object.class);
        verify(redis).execute(any(RedisScript.class), keys.capture(), token.capture());
        assertThat(keys.getValue()).containsExactly("users:lock:order:dana@example.com");
        assertThat(token.getValue()).isInstanceOf(String.class);
    }

    @Test
    void theTokenReleasedIsTheOneThatWasStored() {
        org.mockito.ArgumentCaptor<String> stored = org.mockito.ArgumentCaptor.forClass(String.class);
        when(ops.setIfAbsent(anyString(), stored.capture(), any(Duration.class))).thenReturn(true);
        lock.acquire("dana@example.com").close();
        org.mockito.ArgumentCaptor<Object> released = org.mockito.ArgumentCaptor.forClass(Object.class);
        verify(redis).execute(any(RedisScript.class), anyList(), released.capture());
        assertThat(released.getValue()).isEqualTo(stored.getValue());
    }

    @Test
    void closingTwiceReleasesOnce() {
        when(ops.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        OrderLock.Handle h = lock.acquire("dana@example.com");
        h.close();
        h.close();
        verify(redis, times(1)).execute(any(RedisScript.class), anyList(), any());
    }

    @Test
    void aLockHeldElsewhereInRedisMakesUsWaitThenGiveUpAsBusy() {
        when(ops.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(false);
        OrderLock quick = lockWith(redis, true, 0);
        assertThatThrownBy(() -> quick.acquire("dana@example.com")).isInstanceOf(OrderLock.BusyException.class);
        // and the in-process lock was given back, so a later request is not stuck behind a failure
        when(ops.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        try (OrderLock.Handle h = quick.acquire("dana@example.com")) {
            assertThat(h).isNotNull();
        }
    }

    @Test
    void aWaiterTakesTheRedisLockOnceItIsFreed() {
        when(ops.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(false, false, true);
        try (OrderLock.Handle h = lockWith(redis, true, 5).acquire("dana@example.com")) {
            verify(ops, times(3)).setIfAbsent(anyString(), anyString(), any(Duration.class));
        }
    }

    @Test
    void redisFailingNeverStopsTheCustomerAndIsNotRetriedStraightAway() {
        when(ops.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenThrow(new RuntimeException("Redis command timed out"));
        for (int i = 0; i < 3; i++) {
            try (OrderLock.Handle h = lock.acquire("dana@example.com")) {
                assertThat(h).isNotNull();
            }
        }
        verify(ops, times(1)).setIfAbsent(anyString(), anyString(), any(Duration.class));
        verify(redis, never()).execute(any(RedisScript.class), anyList(), any());
    }

    @Test
    void aFailingReleaseIsSwallowedTheTtlFreesIt() {
        when(ops.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        when(redis.execute(any(RedisScript.class), anyList(), any())).thenThrow(new RuntimeException("gone"));
        lock.acquire("dana@example.com").close();
        try (OrderLock.Handle again = lock.acquire("dana@example.com")) {
            assertThat(again).isNotNull();
        }
    }

    @Test
    void disabledOrBlankOwnerTakesNoLock() {
        OrderLock off = lockWith(redis, true, 1);
        ReflectionTestUtils.setField(off, "enabled", false);
        off.acquire("dana@example.com").close();
        lock.acquire(null).close();
        lock.acquire("  ").close();
        verify(ops, never()).setIfAbsent(anyString(), anyString(), any(Duration.class));
    }
}
