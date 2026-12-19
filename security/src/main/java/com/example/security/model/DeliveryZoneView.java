package com.example.security.model;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.util.List;

// One delivery area for Keren's page: its price, minimum order and places.
public record DeliveryZoneView(
        int id,
        String name,
        BigDecimal price,
        @JsonProperty("min_order") BigDecimal minOrder,
        boolean active,
        List<String> cities) {
}
