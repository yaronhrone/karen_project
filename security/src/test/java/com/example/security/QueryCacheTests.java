package com.example.security;

import com.example.security.model.Coupon;
import com.example.security.service.QueryCache;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

// The cache's promises: it returns what the database would, it never makes a
// request fail when Redis misbehaves, and a stored value is replaced after evict().
class QueryCacheTests {
    private StringRedisTemplate redis;
    private ValueOperations<String, String> ops;
    private QueryCache cache;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        cache = new QueryCache();
        ReflectionTestUtils.setField(cache, "redis", redis);
        ReflectionTestUtils.setField(cache, "mapper", new ObjectMapper().registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS));
        ReflectionTestUtils.setField(cache, "enabled", true);
        ReflectionTestUtils.setField(cache, "ttlMinutes", 10L);
    }

    private static final TypeReference<List<String>> LIST = new TypeReference<>() { };

    @Test
    void missLoadsFromTheDatabaseAndStoresWithATtl() {
        when(ops.get("users:k")).thenReturn(null);
        assertThat(cache.get("k", LIST, () -> List.of("a"))).containsExactly("a");
        verify(ops).set(eq("users:k"), eq("[\"a\"]"), eq(Duration.ofMinutes(10)));
    }

    @Test
    void hitSkipsTheDatabase() {
        when(ops.get("users:k")).thenReturn("[\"cached\"]");
        AtomicInteger loads = new AtomicInteger();
        assertThat(cache.get("k", LIST, () -> { loads.incrementAndGet(); return List.of("db"); })).containsExactly("cached");
        assertThat(loads.get()).isZero();
    }

    @Test
    void aBrokenRedisNeverBreaksTheRequest() {
        when(ops.get(anyString())).thenThrow(new RuntimeException("connection refused"));
        doThrow(new RuntimeException("connection refused")).when(ops).set(anyString(), anyString(), any(Duration.class));
        doThrow(new RuntimeException("connection refused")).when(redis).delete(anyString());
        assertThat(cache.get("k", LIST, () -> List.of("db"))).containsExactly("db");
        cache.evict("k"); // must not throw
    }

    @Test
    void unreadableCachedTextFallsBackToTheDatabase() {
        when(ops.get("users:k")).thenReturn("this is not json");
        assertThat(cache.get("k", LIST, () -> List.of("db"))).containsExactly("db");
    }

    @Test
    void nothingIsStoredWhenThereIsNoValue() {
        when(ops.get("users:k")).thenReturn(null);
        assertThat(cache.get("k", LIST, () -> null)).isNull();
        verify(ops, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void switchedOffMeansNoRedisAtAll() {
        ReflectionTestUtils.setField(cache, "enabled", false);
        assertThat(cache.get("k", LIST, () -> List.of("db"))).containsExactly("db");
        cache.evict("k");
        verifyNoInteractions(redis);
    }

    @Test
    void evictDeletesTheNamespacedKey() {
        cache.evict("a", "b");
        verify(redis).delete("users:a");
        verify(redis).delete("users:b");
    }

    @Test
    void aCouponSurvivesTheRoundTripThroughJson() throws Exception {
        Coupon c = new Coupon("OPENING10", 0, new BigDecimal("20.50"), LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31),
                true, 2, 50, "x");
        ObjectMapper m = new ObjectMapper().registerModule(new JavaTimeModule()).disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        String json = m.writeValueAsString(c);
        assertThat(m.readValue(json, Coupon.class)).isEqualTo(c);
        Coupon open = new Coupon("OPENING10", 10, LocalDate.of(2026, 12, 31), true);
        assertThat(m.readValue(m.writeValueAsString(open), Coupon.class)).isEqualTo(open);
    }
}
