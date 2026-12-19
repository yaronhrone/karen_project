package com.example.security.repository;

import com.example.security.model.Coupon;
import com.example.security.service.QueryCache;
import com.fasterxml.jackson.core.type.TypeReference;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.util.List;
import java.util.Map;

@Repository
public class CouponRepository {
    private static final String COLUMNS =
            "code, percent, amount, valid_from, valid_until, active, max_uses_per_customer, max_total_uses, description";

    private static final RowMapper<Coupon> MAPPER = (rs, rowNum) -> {
        Date from = rs.getDate("valid_from");
        int maxTotal = rs.getInt("max_total_uses");
        Integer maxTotalUses = rs.wasNull() ? null : maxTotal;
        return new Coupon(rs.getString("code"), rs.getInt("percent"), rs.getBigDecimal("amount"),
                from == null ? null : from.toLocalDate(), rs.getDate("valid_until").toLocalDate(),
                rs.getBoolean("active"), rs.getInt("max_uses_per_customer"), maxTotalUses, rs.getString("description"));
    };

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private QueryCache cache;

    private static String key(String code) {
        return "coupon:" + code;
    }

    // The definition (dates, discount, limits) is cached; how many times it was used is not - see usesBy/totalUses.
    // A code that does not exist is not cached (null is never stored), so a new coupon works at once.
    public Coupon find(String code) {
        return cache.get(key(code), new TypeReference<Coupon>() { }, () -> {
            List<Coupon> found = jdbcTemplate.query("SELECT " + COLUMNS + " FROM coupons WHERE code = ?", MAPPER, code);
            return found.isEmpty() ? null : found.getFirst();
        });
    }

    public List<Coupon> findAll() {
        return jdbcTemplate.query("SELECT " + COLUMNS + " FROM coupons ORDER BY valid_until DESC, code", MAPPER);
    }

    // How many times each coupon was used, by everyone.
    public Map<String, Integer> usesPerCode() {
        return jdbcTemplate.query("SELECT code, COUNT(*) AS n FROM coupon_uses GROUP BY code",
                rs -> {
                    Map<String, Integer> counts = new java.util.HashMap<>();
                    while (rs.next()) {
                        counts.put(rs.getString("code"), rs.getInt("n"));
                    }
                    return counts;
                });
    }

    public int usesBy(String code, String userEmail) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM coupon_uses WHERE code = ? AND user_email = ?", Integer.class, code, userEmail);
        return count == null ? 0 : count;
    }

    public int totalUses(String code) {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM coupon_uses WHERE code = ?", Integer.class, code);
        return count == null ? 0 : count;
    }

    // Records the use, then counts again: if the limits were passed because two
    // orders went through at once, this use is taken back and the caller gets a
    // DuplicateKeyException (the order is then reverted and the customer told).
    public void recordUse(String code, String userEmail, int orderId, int maxPerCustomer, Integer maxTotal) {
        jdbcTemplate.update("INSERT INTO coupon_uses (code, user_email, order_id) VALUES (?, ?, ?)", code, userEmail, orderId);
        boolean overCustomer = usesBy(code, userEmail) > maxPerCustomer;
        boolean overTotal = maxTotal != null && totalUses(code) > maxTotal;
        if (overCustomer || overTotal) {
            deleteUseByOrder(orderId);
            throw new DuplicateKeyException("coupon limit reached for " + code);
        }
    }

    public void deleteUseByOrder(int orderId) {
        jdbcTemplate.update("DELETE FROM coupon_uses WHERE order_id = ?", orderId);
    }

    public void insert(Coupon c) {
        jdbcTemplate.update("INSERT INTO coupons (code, percent, amount, valid_from, valid_until, active, "
                        + "max_uses_per_customer, max_total_uses, description) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                c.code(), c.percent(), c.amount(), c.validFrom() == null ? null : Date.valueOf(c.validFrom()),
                Date.valueOf(c.validUntil()), c.active(), c.maxUsesPerCustomer(), c.maxTotalUses(), c.description());
        cache.evict(key(c.code()));
    }

    public int update(Coupon c) {
        int changed = jdbcTemplate.update("UPDATE coupons SET percent = ?, amount = ?, valid_from = ?, valid_until = ?, active = ?, "
                        + "max_uses_per_customer = ?, max_total_uses = ?, description = ? WHERE code = ?",
                c.percent(), c.amount(), c.validFrom() == null ? null : Date.valueOf(c.validFrom()),
                Date.valueOf(c.validUntil()), c.active(), c.maxUsesPerCustomer(), c.maxTotalUses(), c.description(), c.code());
        cache.evict(key(c.code()));
        return changed;
    }

    public int setActive(String code, boolean active) {
        int changed = jdbcTemplate.update("UPDATE coupons SET active = ? WHERE code = ?", active, code);
        cache.evict(key(code));
        return changed;
    }
}
