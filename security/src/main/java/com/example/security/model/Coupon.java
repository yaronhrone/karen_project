package com.example.security.model;

import java.time.LocalDate;

// A discount coupon: `percent` off the whole order, usable through
// `validUntil` (inclusive, Israel time), once per customer.
public record Coupon(String code, int percent, LocalDate validUntil, boolean active) {
}
