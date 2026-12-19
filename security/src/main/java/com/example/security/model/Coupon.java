package com.example.security.model;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.math.BigDecimal;
import java.time.LocalDate;

// A discount coupon, either `percent` off the whole order or a fixed `amount`
// in shekels (exactly one of the two is above zero). Usable from `validFrom`
// (null: already started) through `validUntil`, both inclusive, Israel time.
// Each customer may use it `maxUsesPerCustomer` times, and `maxTotalUses`
// (null: unlimited) times by everyone together.
public record Coupon(String code, int percent, BigDecimal amount, LocalDate validFrom, LocalDate validUntil,
                     boolean active, int maxUsesPerCustomer, Integer maxTotalUses, String description) {

    // The simple percent coupon: starts now, once per customer, no total cap.
    public Coupon(String code, int percent, LocalDate validUntil, boolean active) {
        this(code, percent, BigDecimal.ZERO, null, validUntil, active, 1, null, null);
    }

    // Derived from `amount`; must not be written to (or read from) the cache or JSON.
    @JsonIgnore
    public boolean isFixedAmount() {
        return amount != null && amount.signum() > 0;
    }
}
