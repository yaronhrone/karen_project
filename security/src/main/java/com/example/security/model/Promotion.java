package com.example.security.model;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDate;

// One card in the "מבצעים" strip on the home page. Everything but the title is
// optional: a promotion can be just a picture, just text, or text with a coupon
// code (the code is only shown to the customer - she types it in at checkout).
public record Promotion(
        int id,
        String title,
        String text,
        String image,
        @JsonProperty("delete_img_id") String deleteImgId,
        @JsonProperty("coupon_code") String couponCode,
        @JsonProperty("item_id") Integer itemId,
        boolean active,
        @JsonProperty("valid_from") LocalDate validFrom,
        @JsonProperty("valid_until") LocalDate validUntil,
        @JsonProperty("sort_order") int sortOrder,
        @JsonProperty("background_color") String backgroundColor,
        @JsonProperty("background_image") String backgroundImage,
        @JsonProperty("background_img_id") String backgroundImgId) {
}
