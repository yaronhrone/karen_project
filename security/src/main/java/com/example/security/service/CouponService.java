package com.example.security.service;

import com.example.security.model.Coupon;
import com.example.security.repository.CouponRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;

@Service
public class CouponService {
    // "Valid until 31/12/2026" means through the end of that day in Israel,
    // whatever time zone the server itself runs in.
    private static final ZoneId ISRAEL = ZoneId.of("Asia/Jerusalem");

    @Autowired
    private CouponRepository couponRepository;

    public static String normalize(String code) {
        return code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
    }

    // Returns the coupon when this customer may use it right now, otherwise
    // throws IllegalArgumentException with the sentence the customer sees.
    public Coupon requireUsable(String rawCode, String userEmail) {
        String code = normalize(rawCode);
        if (code.isEmpty()) {
            throw new IllegalArgumentException("יש להזין קוד קופון");
        }
        Coupon coupon = couponRepository.find(code);
        boolean usedByCustomer = coupon != null && couponRepository.isUsedBy(code, userEmail);
        return check(coupon, usedByCustomer, LocalDate.now(ISRAEL));
    }

    static Coupon check(Coupon coupon, boolean usedByCustomer, LocalDate today) {
        if (coupon == null || !coupon.active()) {
            throw new IllegalArgumentException("קוד הקופון לא קיים");
        }
        if (today.isAfter(coupon.validUntil())) {
            throw new IllegalArgumentException("הקופון פג תוקף");
        }
        if (usedByCustomer) {
            throw new IllegalArgumentException("כבר השתמשת בקופון הזה");
        }
        return coupon;
    }

    public void recordUse(String code, String userEmail, int orderId) {
        couponRepository.recordUse(code, userEmail, orderId);
    }

    // The order that used a coupon was cancelled or deleted - the customer may use it again.
    public void releaseUse(int orderId) {
        couponRepository.deleteUseByOrder(orderId);
    }
}
