package com.example.security.repository;

import com.example.security.model.DeliveryOption;
import com.example.security.model.DeliveryZoneView;
import com.example.security.model.OrderDelivery;
import com.example.security.service.QueryCache;
import com.fasterxml.jackson.core.type.TypeReference;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.*;

@Repository
public class DeliveryRepository {
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private QueryCache cache;

    static final String OPTIONS_KEY = "delivery:options";

    // ---- what the customer can pick ----

    // Shown on every order page and changed only by Keren (every change below evicts it).
    // The price actually charged is always read fresh by optionFor().
    public List<DeliveryOption> activeOptions() {
        return cache.get(OPTIONS_KEY, new TypeReference<List<DeliveryOption>>() { }, this::loadActiveOptions);
    }

    private List<DeliveryOption> loadActiveOptions() {
        return jdbcTemplate.query(
                "SELECT c.city, z.price, z.min_order FROM delivery_cities c JOIN delivery_zones z ON z.id = c.zone_id "
                        + "WHERE z.active = TRUE ORDER BY c.city",
                (rs, n) -> new DeliveryOption(rs.getString("city"), rs.getBigDecimal("price"), rs.getBigDecimal("min_order")));
    }

    // The price and minimum for this place, or null when it is not served (unknown or its area is switched off).
    public DeliveryOption optionFor(String city) {
        List<DeliveryOption> found = jdbcTemplate.query(
                "SELECT c.city, z.price, z.min_order FROM delivery_cities c JOIN delivery_zones z ON z.id = c.zone_id "
                        + "WHERE c.city = ? AND z.active = TRUE",
                (rs, n) -> new DeliveryOption(rs.getString("city"), rs.getBigDecimal("price"), rs.getBigDecimal("min_order")),
                city);
        return found.isEmpty() ? null : found.getFirst();
    }

    // ---- the delivery of one order ----

    public void save(int orderId, OrderDelivery d) {
        int updated = jdbcTemplate.update("UPDATE order_delivery SET city = ?, address = ?, note = ?, fee = ? WHERE order_id = ?",
                d.city(), d.address(), d.note(), d.fee(), orderId);
        if (updated == 0) {
            jdbcTemplate.update("INSERT INTO order_delivery (order_id, city, address, note, fee) VALUES (?, ?, ?, ?, ?)",
                    orderId, d.city(), d.address(), d.note(), d.fee());
        }
    }

    public void delete(int orderId) {
        jdbcTemplate.update("DELETE FROM order_delivery WHERE order_id = ?", orderId);
    }

    public OrderDelivery find(int orderId) {
        List<OrderDelivery> found = jdbcTemplate.query(
                "SELECT city, address, note, fee FROM order_delivery WHERE order_id = ?", MAPPER, orderId);
        return found.isEmpty() ? null : found.getFirst();
    }

    public Map<Integer, OrderDelivery> findForOrders(Collection<Integer> orderIds) {
        Map<Integer, OrderDelivery> result = new HashMap<>();
        if (orderIds.isEmpty()) {
            return result;
        }
        String marks = String.join(",", Collections.nCopies(orderIds.size(), "?"));
        jdbcTemplate.query("SELECT order_id, city, address, note, fee FROM order_delivery WHERE order_id IN (" + marks + ")",
                rs -> {
                    result.put(rs.getInt("order_id"), new OrderDelivery(rs.getString("city"), rs.getString("address"),
                            rs.getString("note"), rs.getBigDecimal("fee")));
                }, orderIds.toArray());
        return result;
    }

    // The customer's most recent delivery - used to fill the form in for them next time.
    public OrderDelivery lastOf(String userEmail) {
        List<OrderDelivery> found = jdbcTemplate.query(
                "SELECT d.city, d.address, d.note, d.fee FROM order_delivery d JOIN orders o ON o.id = d.order_id "
                        + "WHERE o.user_email = ? ORDER BY o.id DESC LIMIT 1", MAPPER, userEmail);
        return found.isEmpty() ? null : found.getFirst();
    }

    private static final org.springframework.jdbc.core.RowMapper<OrderDelivery> MAPPER = (rs, n) ->
            new OrderDelivery(rs.getString("city"), rs.getString("address"), rs.getString("note"), rs.getBigDecimal("fee"));

    // ---- Keren's delivery page ----

    public List<DeliveryZoneView> zones() {
        Map<Integer, List<String>> cities = new HashMap<>();
        jdbcTemplate.query("SELECT zone_id, city FROM delivery_cities ORDER BY city", rs -> {
            cities.computeIfAbsent(rs.getInt("zone_id"), k -> new ArrayList<>()).add(rs.getString("city"));
        });
        return jdbcTemplate.query("SELECT id, name, price, min_order, active FROM delivery_zones ORDER BY id",
                (rs, n) -> new DeliveryZoneView(rs.getInt("id"), rs.getString("name"), rs.getBigDecimal("price"),
                        rs.getBigDecimal("min_order"), rs.getBoolean("active"),
                        cities.getOrDefault(rs.getInt("id"), List.of())));
    }

    public int createZone(String name, BigDecimal price, BigDecimal minOrder) {
        org.springframework.jdbc.support.KeyHolder keys = new org.springframework.jdbc.support.GeneratedKeyHolder();
        jdbcTemplate.update(con -> {
            var ps = con.prepareStatement("INSERT INTO delivery_zones (name, price, min_order) VALUES (?, ?, ?)",
                    new String[]{"id"});
            ps.setString(1, name);
            ps.setBigDecimal(2, price);
            ps.setBigDecimal(3, minOrder);
            return ps;
        }, keys);
        cache.evict(OPTIONS_KEY);
        return keys.getKey().intValue();
    }

    public int updateZone(int id, String name, BigDecimal price, BigDecimal minOrder, boolean active) {
        int changed = jdbcTemplate.update("UPDATE delivery_zones SET name = ?, price = ?, min_order = ?, active = ? WHERE id = ?",
                name, price, minOrder, active, id);
        cache.evict(OPTIONS_KEY);
        return changed;
    }

    public boolean zoneExists(int id) {
        Integer n = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM delivery_zones WHERE id = ?", Integer.class, id);
        return n != null && n > 0;
    }

    public boolean cityExists(String city) {
        Integer n = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM delivery_cities WHERE city = ?", Integer.class, city);
        return n != null && n > 0;
    }

    public void addCity(String city, int zoneId) {
        jdbcTemplate.update("INSERT INTO delivery_cities (city, zone_id) VALUES (?, ?)", city, zoneId);
        cache.evict(OPTIONS_KEY);
    }

    public int removeCity(String city) {
        int removed = jdbcTemplate.update("DELETE FROM delivery_cities WHERE city = ?", city);
        cache.evict(OPTIONS_KEY);
        return removed;
    }
}
