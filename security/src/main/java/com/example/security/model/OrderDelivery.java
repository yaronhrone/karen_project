package com.example.security.model;

import java.math.BigDecimal;

// Where a delivery order goes. An order with no OrderDelivery is a pickup.
// `address` may be empty (some places have no street or house number - the
// customer says where in `note`); `fee` is the price charged for this order.
public record OrderDelivery(String city, String address, String note, BigDecimal fee) {
}
