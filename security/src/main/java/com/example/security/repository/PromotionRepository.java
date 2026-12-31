package com.example.security.repository;

import com.example.security.model.Promotion;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.time.LocalDate;
import java.util.List;

@Repository
public class PromotionRepository {
    private static final String COLUMNS =
            "id, title, text, image, delete_img_id, coupon_code, item_id, active, valid_from, valid_until, sort_order, background_color, background_image, background_img_id";

    private static final RowMapper<Promotion> MAPPER = (rs, rowNum) -> {
        int itemId = rs.getInt("item_id");
        Integer item = rs.wasNull() ? null : itemId;
        Date from = rs.getDate("valid_from");
        Date until = rs.getDate("valid_until");
        return new Promotion(rs.getInt("id"), rs.getString("title"), rs.getString("text"), rs.getString("image"),
                rs.getString("delete_img_id"), rs.getString("coupon_code"), item, rs.getBoolean("active"),
                from == null ? null : from.toLocalDate(), until == null ? null : until.toLocalDate(),
                rs.getInt("sort_order"), rs.getString("background_color"), rs.getString("background_image"),
                rs.getString("background_img_id"));
    };

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // What the home page shows: switched on, started, and not past its last day.
    public List<Promotion> findActive(LocalDate today) {
        return jdbcTemplate.query("SELECT " + COLUMNS + " FROM promotions WHERE active = TRUE"
                + " AND (valid_from IS NULL OR valid_from <= ?) AND (valid_until IS NULL OR valid_until >= ?)"
                + " ORDER BY sort_order, id DESC", MAPPER, Date.valueOf(today), Date.valueOf(today));
    }

    public List<Promotion> findAll() {
        return jdbcTemplate.query("SELECT " + COLUMNS + " FROM promotions ORDER BY sort_order, id DESC", MAPPER);
    }

    public Promotion find(int id) {
        List<Promotion> found = jdbcTemplate.query("SELECT " + COLUMNS + " FROM promotions WHERE id = ?", MAPPER, id);
        return found.isEmpty() ? null : found.getFirst();
    }

    public void insert(Promotion p) {
        jdbcTemplate.update("INSERT INTO promotions (title, text, image, delete_img_id, coupon_code, item_id, active,"
                        + " valid_from, valid_until, sort_order, background_color, background_image, background_img_id)"
                        + " VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)",
                p.title(), p.text(), p.image(), p.deleteImgId(), p.couponCode(), p.itemId(), p.active(),
                p.validFrom() == null ? null : Date.valueOf(p.validFrom()),
                p.validUntil() == null ? null : Date.valueOf(p.validUntil()), p.sortOrder(),
                p.backgroundColor(), p.backgroundImage(), p.backgroundImgId());
    }

    public void update(Promotion p) {
        jdbcTemplate.update("UPDATE promotions SET title = ?, text = ?, image = ?, delete_img_id = ?, coupon_code = ?,"
                        + " item_id = ?, active = ?, valid_from = ?, valid_until = ?, sort_order = ?,"
                        + " background_color = ?, background_image = ?, background_img_id = ? WHERE id = ?",
                p.title(), p.text(), p.image(), p.deleteImgId(), p.couponCode(), p.itemId(), p.active(),
                p.validFrom() == null ? null : Date.valueOf(p.validFrom()),
                p.validUntil() == null ? null : Date.valueOf(p.validUntil()), p.sortOrder(),
                p.backgroundColor(), p.backgroundImage(), p.backgroundImgId(), p.id());
    }

    public void delete(int id) {
        jdbcTemplate.update("DELETE FROM promotions WHERE id = ?", id);
    }
}
