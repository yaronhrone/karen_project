package com.example.security.model;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;

// One row of Keren's coupon list: the coupon, how many times it was used, and
// a status word worked out on the server ("active" / "scheduled" / "expired" / "exhausted" / "off").
public record CouponAdminView(
        String code,
        int percent,
        BigDecimal amount,
        @JsonProperty("valid_from") String validFrom,
        @JsonProperty("valid_until") String validUntil,
        boolean active,
        @JsonProperty("max_uses_per_customer") int maxUsesPerCustomer,
        @JsonProperty("max_total_uses") Integer maxTotalUses,
        String description,
        @JsonProperty("used_count") int usedCount,
        String status) {
}
