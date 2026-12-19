package com.example.security.model;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;

// One place the customer can pick in the delivery form, with its fee.
public record DeliveryOption(String city, BigDecimal price, @JsonProperty("min_order") BigDecimal minOrder) {
}
