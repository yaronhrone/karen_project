package com.example.security;

import com.example.security.model.Coupon;
import com.example.security.service.CouponService;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// The rules of the OPENING10 launch coupon: 10%, through 31/12/2026, once per customer.
class CouponRulesTests {

    private static final Coupon OPENING10 = new Coupon("OPENING10", 10, LocalDate.of(2026, 12, 31), true);

    private static Coupon check(Coupon coupon, boolean used, LocalDate today) throws Exception {
        return check(coupon, used ? 1 : 0, 0, today);
    }

    private static Coupon check(Coupon coupon, int usedByCustomer, int usedInTotal, LocalDate today) throws Exception {
        Method check = CouponService.class.getDeclaredMethod("check", Coupon.class, int.class, int.class, LocalDate.class);
        check.setAccessible(true);
        try {
            return (Coupon) check.invoke(null, coupon, usedByCustomer, usedInTotal, today);
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw (Exception) e.getCause();
        }
    }

    private static BigDecimal discounted(String subtotal, Integer percent) throws Exception {
        Class<?> service = Class.forName("com.example.security.service.OrderService");
        Method method = service.getDeclaredMethod("discounted", BigDecimal.class, Integer.class);
        method.setAccessible(true);
        return (BigDecimal) method.invoke(null, new BigDecimal(subtotal), percent);
    }

    @Test
    void usableOnTheLastDay() throws Exception {
        assertThat(check(OPENING10, false, LocalDate.of(2026, 12, 31))).isEqualTo(OPENING10);
    }

    @Test
    void expiredFromTheNextDay() {
        assertThatThrownBy(() -> check(OPENING10, false, LocalDate.of(2027, 1, 1)))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("הקופון פג תוקף");
    }

    @Test
    void notUsableTwiceByTheSameCustomer() {
        assertThatThrownBy(() -> check(OPENING10, true, LocalDate.of(2026, 12, 20)))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("כבר השתמשת בקופון הזה");
    }

    @Test
    void unknownOrSwitchedOffCodeIsRefused() {
        assertThatThrownBy(() -> check(null, false, LocalDate.of(2026, 12, 20)))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("קוד הקופון לא קיים");
        Coupon off = new Coupon("OPENING10", 10, LocalDate.of(2026, 12, 31), false);
        assertThatThrownBy(() -> check(off, false, LocalDate.of(2026, 12, 20)))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("קוד הקופון לא קיים");
    }

    @Test
    void codeIsCaseAndSpaceInsensitive() {
        assertThat(CouponService.normalize("  opening10 ")).isEqualTo("OPENING10");
        assertThat(CouponService.normalize(null)).isEmpty();
    }

    @Test
    void priceAfterTenPercentIsCutDownToWholeShekels() throws Exception {
        assertThat(discounted("200.00", 10)).isEqualByComparingTo("180.00");
        assertThat(discounted("108.00", 10)).isEqualByComparingTo("97.00");   // 97.20
        assertThat(discounted("54.00", 10)).isEqualByComparingTo("48.00");    // 48.60
        assertThat(discounted("99.90", 10)).isEqualByComparingTo("89.00");    // 89.91
        assertThat(discounted("1.00", 10)).isEqualByComparingTo("0.00");      // 0.90 - never more than the price
    }

    @Test
    void aPriceWithoutACouponIsNotRounded() throws Exception {
        assertThat(discounted("99.90", null)).isEqualByComparingTo("99.90");
        assertThat(discounted("99.90", 0)).isEqualByComparingTo("99.90");
    }
}
