package com.example.security.service;

import com.example.security.model.Coupon;
import com.example.security.model.CouponAdminRequest;
import com.example.security.model.CouponAdminView;
import com.example.security.repository.CouponRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

@Service
public class CouponService {
    // "Valid until 31/12/2026" means through the end of that day in Israel,
    // whatever time zone the server itself runs in.
    private static final ZoneId ISRAEL = ZoneId.of("Asia/Jerusalem");
    private static final Pattern CODE_FORMAT = Pattern.compile("^[A-Z0-9]{3,20}$");
    private static final DateTimeFormatter DAY_MONTH_YEAR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("10000");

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
        int usedByCustomer = coupon == null ? 0 : couponRepository.usesBy(code, userEmail);
        int usedInTotal = coupon == null ? 0 : couponRepository.totalUses(code);
        return check(coupon, usedByCustomer, usedInTotal, LocalDate.now(ISRAEL));
    }

    static Coupon check(Coupon coupon, int usedByCustomer, int usedInTotal, LocalDate today) {
        if (coupon == null || !coupon.active()) {
            throw new IllegalArgumentException("קוד הקופון לא קיים");
        }
        if (coupon.validFrom() != null && today.isBefore(coupon.validFrom())) {
            throw new IllegalArgumentException("הקופון עדיין לא התחיל - הוא יתחיל ב-" + coupon.validFrom().format(DAY_MONTH_YEAR));
        }
        if (today.isAfter(coupon.validUntil())) {
            throw new IllegalArgumentException("הקופון פג תוקף");
        }
        if (coupon.maxTotalUses() != null && usedInTotal >= coupon.maxTotalUses()) {
            throw new IllegalArgumentException("הקופון נגמר");
        }
        if (usedByCustomer >= coupon.maxUsesPerCustomer()) {
            throw new IllegalArgumentException(coupon.maxUsesPerCustomer() == 1
                    ? "כבר השתמשת בקופון הזה"
                    : "מיצית את מספר השימושים בקופון הזה");
        }
        return coupon;
    }

    // DuplicateKeyException when a limit was passed in the meantime - see CouponRepository.recordUse.
    public void recordUse(String code, String userEmail, int orderId) {
        Coupon coupon = couponRepository.find(code);
        if (coupon == null) {
            throw new DuplicateKeyException("unknown coupon " + code);
        }
        couponRepository.recordUse(code, userEmail, orderId, coupon.maxUsesPerCustomer(), coupon.maxTotalUses());
    }

    // The order that used a coupon was cancelled or deleted - the customer may use it again.
    public void releaseUse(int orderId) {
        couponRepository.deleteUseByOrder(orderId);
    }

    // ---- Keren's coupon page (admin only - the controller checks the role) ----

    public List<CouponAdminView> listForAdmin() {
        Map<String, Integer> uses = couponRepository.usesPerCode();
        LocalDate today = LocalDate.now(ISRAEL);
        return couponRepository.findAll().stream().map(c -> {
            int used = uses.getOrDefault(c.code(), 0);
            return new CouponAdminView(c.code(), c.percent(), c.amount(),
                    c.validFrom() == null ? null : c.validFrom().toString(), c.validUntil().toString(), c.active(),
                    c.maxUsesPerCustomer(), c.maxTotalUses(), c.description(), used, status(c, used, today));
        }).toList();
    }

    static String status(Coupon c, int usedInTotal, LocalDate today) {
        if (!c.active()) return "off";
        if (c.validFrom() != null && today.isBefore(c.validFrom())) return "scheduled";
        if (today.isAfter(c.validUntil())) return "expired";
        if (c.maxTotalUses() != null && usedInTotal >= c.maxTotalUses()) return "exhausted";
        return "active";
    }

    public void create(CouponAdminRequest request) {
        String code = normalize(request.getCode());
        if (!CODE_FORMAT.matcher(code).matches()) {
            throw new IllegalArgumentException("קוד הקופון: 3-20 תווים, אותיות גדולות באנגלית ומספרים בלבד");
        }
        if (couponRepository.find(code) != null) {
            throw new IllegalArgumentException("כבר קיים קופון עם הקוד הזה");
        }
        couponRepository.insert(build(code, request, true));
    }

    public void update(String rawCode, CouponAdminRequest request) {
        String code = normalize(rawCode);
        if (couponRepository.find(code) == null) {
            throw new IllegalArgumentException("הקופון לא נמצא");
        }
        couponRepository.update(build(code, request, request.getActive() == null || request.getActive()));
    }

    public void setActive(String rawCode, boolean active) {
        if (couponRepository.setActive(normalize(rawCode), active) == 0) {
            throw new IllegalArgumentException("הקופון לא נמצא");
        }
    }

    // Checks everything Keren typed and turns it into a Coupon, or throws a Hebrew sentence she can read.
    static Coupon build(String code, CouponAdminRequest r, boolean active) {
        boolean hasPercent = r.getPercent() != null && r.getPercent() > 0;
        boolean hasAmount = r.getAmount() != null && r.getAmount().signum() > 0;
        if (hasPercent == hasAmount) {
            throw new IllegalArgumentException("יש לבחור הנחה באחוזים או בסכום קבוע (אחד מהם)");
        }
        if (hasPercent && r.getPercent() > 100) {
            throw new IllegalArgumentException("אחוז ההנחה חייב להיות בין 1 ל-100");
        }
        if (hasAmount && r.getAmount().compareTo(MAX_AMOUNT) > 0) {
            throw new IllegalArgumentException("סכום ההנחה גבוה מדי");
        }
        LocalDate from = parseDay(r.getValidFrom(), "תאריך ההתחלה", false);
        LocalDate until = parseDay(r.getValidUntil(), "תאריך הסיום", true);
        if (from != null && until.isBefore(from)) {
            throw new IllegalArgumentException("תאריך הסיום חייב להיות אחרי תאריך ההתחלה");
        }
        int perCustomer = r.getMaxUsesPerCustomer() == null ? 1 : r.getMaxUsesPerCustomer();
        if (perCustomer < 1 || perCustomer > 100) {
            throw new IllegalArgumentException("מספר השימושים ללקוח: בין 1 ל-100");
        }
        Integer total = r.getMaxTotalUses();
        if (total != null && total < 1) {
            throw new IllegalArgumentException("מגבלת השימושים הכוללת חייבת להיות 1 לפחות (או ריקה: ללא הגבלה)");
        }
        String description = r.getDescription() == null ? null : r.getDescription().trim();
        if (description != null && description.length() > 200) {
            throw new IllegalArgumentException("ההערה ארוכה מדי - עד 200 תווים");
        }
        if (description != null && description.isEmpty()) {
            description = null;
        }
        BigDecimal amount = hasAmount ? r.getAmount().setScale(2, java.math.RoundingMode.HALF_UP) : BigDecimal.ZERO;
        return new Coupon(code, hasPercent ? r.getPercent() : 0, amount, from, until, active, perCustomer, total, description);
    }

    private static LocalDate parseDay(String text, String name, boolean required) {
        if (text == null || text.isBlank()) {
            if (required) {
                throw new IllegalArgumentException(name + " חסר");
            }
            return null;
        }
        try {
            return LocalDate.parse(text.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(name + " לא תקין");
        }
    }
}
