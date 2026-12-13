package com.example.security.repository;

import com.example.security.model.Coupon;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class CouponRepository {
    @Autowired
    private JdbcTemplate jdbcTemplate;

    public Coupon find(String code) {
        List<Coupon> found = jdbcTemplate.query(
                "SELECT code, percent, valid_until, active FROM coupons WHERE code = ?",
                (rs, rowNum) -> new Coupon(rs.getString("code"), rs.getInt("percent"),
                        rs.getDate("valid_until").toLocalDate(), rs.getBoolean("active")),
                code);
        return found.isEmpty() ? null : found.getFirst();
    }

    public boolean isUsedBy(String code, String userEmail) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM coupon_uses WHERE code = ? AND user_email = ?", Integer.class, code, userEmail);
        return count != null && count > 0;
    }

    // The UNIQUE (code, user_email) key refuses a second use - the caller gets
    // a DuplicateKeyException even when two requests arrive at the same time.
    public void recordUse(String code, String userEmail, int orderId) {
        jdbcTemplate.update("INSERT INTO coupon_uses (code, user_email, order_id) VALUES (?, ?, ?)", code, userEmail, orderId);
    }

    public void deleteUseByOrder(int orderId) {
        jdbcTemplate.update("DELETE FROM coupon_uses WHERE order_id = ?", orderId);
    }
}
