package com.example.security.model;

// What the customer picks on the order page when choosing delivery.
public record DeliveryRequest(String city, String address, String note) {
}
