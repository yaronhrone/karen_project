package com.example.security.model;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDate;

// What Keren's promotions page sends (the "promotion" part of the multipart request).
public record PromotionRequest(
        String title,
        String text,
        @JsonProperty("coupon_code") String couponCode,
        @JsonProperty("item_id") Integer itemId,
        Boolean active,
        @JsonProperty("valid_from") LocalDate validFrom,
        @JsonProperty("valid_until") LocalDate validUntil,
        @JsonProperty("sort_order") Integer sortOrder) {
}
