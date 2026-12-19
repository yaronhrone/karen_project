package com.example.security.model;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public class Order {
    private int id;
    @JsonProperty("user_email")
    private String userEmail;
    private Status status;
    @JsonProperty("order_date")
    private LocalDate orderDate;
    // Optional - set only when advanced to IN_PROGRESS (see
    // OrderService.advanceOrderStatus). Null for most orders.
    @JsonProperty("ready_by")
    private LocalDate readyBy;
    // Actual moment Keren advanced the order to READY/SENT (server-side, set
    // in OrderRepository via NOW() - not user-entered like ready_by above).
    @JsonProperty("ready_at")
    private LocalDate readyAt;
    @JsonProperty("sent_at")
    private LocalDate sentAt;
    // Optional free-text remark the customer typed when sending the order.
    private String note;
    @JsonProperty("total_price")
    private BigDecimal totalPrice;
    // Coupon the order used and the percent that applied (null: none). The
    // subtotal is the price before the discount - computed for display, not stored.
    // Null for a pickup. For a delivery: the place, address, note and the fee that is part of the total.
    private OrderDelivery delivery;
    @JsonProperty("coupon_code")
    private String couponCode;
    @JsonProperty("discount_percent")
    private Integer discountPercent;
    // Fixed shekels off, for a fixed-amount coupon (then discountPercent is null).
    @JsonProperty("discount_amount")
    private java.math.BigDecimal discountAmount;
    @JsonProperty("subtotal_price")
    private BigDecimal subtotalPrice;
    @JsonProperty("address_shipping")
    private String addressShipping;
    @JsonProperty("order_items")
    private List<OrderItem> orderItems;

    public Order(int id, String userEmail, Status status, LocalDate orderDate, BigDecimal totalPrice, String addressShipping, List<OrderItem> orderItems) {
        this.id = id;
        this.userEmail = userEmail;
        this.status = status;
        this.orderDate = orderDate;
        this.totalPrice = totalPrice;
        this.addressShipping = addressShipping;
        this.orderItems = orderItems;
    }

    public List<OrderItem> getOrderItems() {
        return orderItems;
    }

    public String getAddressShipping() {
        return addressShipping;
    }

    public void setAddressShipping(String addressShipping) {
        this.addressShipping = addressShipping;
    }

    public void setOrderItems(List<OrderItem> orderItems) {
        this.orderItems = orderItems;
    }

    public Order() {
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getUserEmail() {
        return userEmail;
    }

    public void setUserEmail(String userEmail) {
        this.userEmail = userEmail;
    }

    public Order(String userEmail) {
        this.userEmail = userEmail;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    public LocalDate getOrderDate() {
        return orderDate;
    }

    public void setOrderDate(LocalDate orderDate) {
        this.orderDate = orderDate;
    }

    public LocalDate getReadyBy() {
        return readyBy;
    }

    public void setReadyBy(LocalDate readyBy) {
        this.readyBy = readyBy;
    }

    public LocalDate getReadyAt() {
        return readyAt;
    }

    public void setReadyAt(LocalDate readyAt) {
        this.readyAt = readyAt;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public LocalDate getSentAt() {
        return sentAt;
    }

    public void setSentAt(LocalDate sentAt) {
        this.sentAt = sentAt;
    }

    public BigDecimal getTotalPrice() {
        return totalPrice;
    }

    public void setTotalPrice(BigDecimal totalPrice) {
        this.totalPrice = totalPrice;
    }

    public String getCouponCode() {
        return couponCode;
    }

    public void setCouponCode(String couponCode) {
        this.couponCode = couponCode;
    }

    public Integer getDiscountPercent() {
        return discountPercent;
    }

    public OrderDelivery getDelivery() {
        return delivery;
    }

    public void setDelivery(OrderDelivery delivery) {
        this.delivery = delivery;
    }

    public java.math.BigDecimal getDiscountAmount() {
        return discountAmount;
    }

    public void setDiscountAmount(java.math.BigDecimal discountAmount) {
        this.discountAmount = discountAmount;
    }

    public void setDiscountPercent(Integer discountPercent) {
        this.discountPercent = discountPercent;
    }

    public BigDecimal getSubtotalPrice() {
        return subtotalPrice;
    }

    public void setSubtotalPrice(BigDecimal subtotalPrice) {
        this.subtotalPrice = subtotalPrice;
    }

    @Override
    public String toString() {
        return "Order{" +
                "id=" + id +
                ", userEmail='" + userEmail + '\'' +
                ", status=" + status +
                ", orderDate=" + orderDate +
                ", readyBy=" + readyBy +
                ", readyAt=" + readyAt +
                ", sentAt=" + sentAt +
                ", totalPrice=" + totalPrice +
                ", addressShipping='" + addressShipping + '\'' +
                ", orderItems=" + orderItems +
                '}';
    }
}
