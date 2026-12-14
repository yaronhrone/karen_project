package com.example.security.service;

import com.example.security.model.Coupon;
import com.example.security.model.CouponAdminRequest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// What Keren's coupon page can create, and how such a coupon behaves.
class CouponAdminRulesTests {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 20);

    private static Coupon coupon(LocalDate from, LocalDate until, int perCustomer, Integer total) {
        return new Coupon("SPRING5", 0, new BigDecimal("20.00"), from, until, true, perCustomer, total, null);
    }

    private static CouponAdminRequest request(Integer percent, String amount, String from, String until) {
        CouponAdminRequest r = new CouponAdminRequest();
        r.setPercent(percent);
        r.setAmount(amount == null ? null : new BigDecimal(amount));
        r.setValidFrom(from);
        r.setValidUntil(until);
        return r;
    }

    @Test
    void notUsableBeforeItsStartDate() {
        Coupon c = coupon(LocalDate.of(2026, 12, 25), LocalDate.of(2026, 12, 31), 1, null);
        assertThatThrownBy(() -> CouponService.check(c, 0, 0, DAY))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("עדיין לא התחיל").hasMessageContaining("25/12/2026");
        assertThat(CouponService.check(c, 0, 0, LocalDate.of(2026, 12, 25))).isEqualTo(c);
    }

    @Test
    void aCouponForSeveralUsesStopsAtTheLimit() {
        Coupon c = coupon(null, LocalDate.of(2026, 12, 31), 3, null);
        assertThat(CouponService.check(c, 2, 2, DAY)).isEqualTo(c);
        assertThatThrownBy(() -> CouponService.check(c, 3, 3, DAY))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("מיצית את מספר השימושים בקופון הזה");
    }

    @Test
    void theTotalCapStopsEveryone() {
        Coupon c = coupon(null, LocalDate.of(2026, 12, 31), 1, 50);
        assertThat(CouponService.check(c, 0, 49, DAY)).isEqualTo(c);
        assertThatThrownBy(() -> CouponService.check(c, 0, 50, DAY))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("הקופון נגמר");
    }

    @Test
    void statusWordsForTheList() {
        LocalDate end = LocalDate.of(2026, 12, 31);
        assertThat(CouponService.status(coupon(null, end, 1, null), 0, DAY)).isEqualTo("active");
        assertThat(CouponService.status(coupon(LocalDate.of(2026, 12, 25), end, 1, null), 0, DAY)).isEqualTo("scheduled");
        assertThat(CouponService.status(coupon(null, LocalDate.of(2026, 12, 1), 1, null), 0, DAY)).isEqualTo("expired");
        assertThat(CouponService.status(coupon(null, end, 1, 5), 5, DAY)).isEqualTo("exhausted");
        assertThat(CouponService.status(new Coupon("X1", 10, end, false), 0, DAY)).isEqualTo("off");
    }

    @Test
    void fixedAmountTakesShekelsOffAndNeverGoesBelowZero() throws Exception {
        var m = OrderService.class.getDeclaredMethod("discounted", BigDecimal.class, Integer.class, BigDecimal.class);
        m.setAccessible(true);
        assertThat((BigDecimal) m.invoke(null, new BigDecimal("120.00"), null, new BigDecimal("20.00"))).isEqualByComparingTo("100.00");
        assertThat((BigDecimal) m.invoke(null, new BigDecimal("99.90"), null, new BigDecimal("20.00"))).isEqualByComparingTo("79.00");
        assertThat((BigDecimal) m.invoke(null, new BigDecimal("15.00"), null, new BigDecimal("20.00"))).isEqualByComparingTo("0.00");
    }

    @Test
    void theFormMustChooseExactlyOneKindOfDiscount() {
        assertThatThrownBy(() -> CouponService.build("ABC", request(10, "20", null, "2026-12-31"), true))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CouponService.build("ABC", request(null, null, null, "2026-12-31"), true))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CouponService.build("ABC", request(150, null, null, "2026-12-31"), true))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("1 ל-100");
        Coupon pct = CouponService.build("ABC", request(15, null, null, "2026-12-31"), true);
        assertThat(pct.percent()).isEqualTo(15);
        assertThat(pct.isFixedAmount()).isFalse();
        Coupon fixed = CouponService.build("ABC", request(null, "25", "2026-12-01", "2026-12-31"), true);
        assertThat(fixed.isFixedAmount()).isTrue();
        assertThat(fixed.percent()).isZero();
        assertThat(fixed.validFrom()).isEqualTo(LocalDate.of(2026, 12, 1));
    }

    @Test
    void datesAndLimitsAreChecked() {
        assertThatThrownBy(() -> CouponService.build("ABC", request(10, null, "2026-12-31", "2026-12-01"), true))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("אחרי תאריך ההתחלה");
        assertThatThrownBy(() -> CouponService.build("ABC", request(10, null, null, null), true))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("תאריך הסיום");
        assertThatThrownBy(() -> CouponService.build("ABC", request(10, null, null, "31/12/2026"), true))
                .isInstanceOf(IllegalArgumentException.class);
        CouponAdminRequest zeroUses = request(10, null, null, "2026-12-31");
        zeroUses.setMaxUsesPerCustomer(0);
        assertThatThrownBy(() -> CouponService.build("ABC", zeroUses, true)).isInstanceOf(IllegalArgumentException.class);
    }
}
