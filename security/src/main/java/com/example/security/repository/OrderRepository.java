package com.example.security.repository;

import com.example.security.model.Order;
import com.example.security.model.OrderItem;
import com.example.security.repository.mapper.OrderItemsMapper;
import com.example.security.repository.mapper.OrderMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;

@Repository
public class OrderRepository {
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final static String ORDER_TABLE = "orders";
    private final static String ORDER_ITEM_TABLE = "order_items";

    public Integer createOrder(Order order) {
        String sql = "INSERT INTO " + ORDER_TABLE + " (user_email, order_status, total_price , address_shipping) VALUES (?,?, ?, ?)";
        jdbcTemplate.update(sql,order.getUserEmail(), order.getStatus().name(), order.getTotalPrice(),order.getAddressShipping());
        return getAllOrderOpen(order.getUserEmail()).getFirst().getId();
    }

    public String deleteOrder(int id) {
        try {
            String sql = "DELETE FROM " + ORDER_TABLE + " WHERE id = ?";
            jdbcTemplate.update(sql, id);
        return "Order deleted successfully";
        } catch (Exception e) {
            return e.getMessage();

        }
    }
    public Order getOrderById(int id) {
        try {

        String sql = "SELECT * FROM " + ORDER_TABLE + " WHERE id = ?";
        List<Order>  orders = jdbcTemplate.query(sql, new OrderMapper(), id);
        return orders.getFirst();
        } catch (Exception e) {
            return null;
        }
    }
    public void updateTotalPriceInOrder(BigDecimal totalPrice, int orderId) {
        String sql = "UPDATE " + ORDER_TABLE + " SET total_price = ?  WHERE id = ?";
        jdbcTemplate.update(sql, totalPrice, orderId);
    }

    // Only an OPEN order (the cart) can take or lose a coupon.
    // A coupon is percent OR a fixed amount: the one that does not apply is stored as NULL.
    public void setCoupon(int orderId, String code, int percent, java.math.BigDecimal amount) {
        String sql = "UPDATE " + ORDER_TABLE + " SET coupon_code = ?, discount_percent = ?, discount_amount = ? WHERE id = ? AND order_status = 'OPEN'";
        jdbcTemplate.update(sql, code, percent > 0 ? percent : null,
                amount != null && amount.signum() > 0 ? amount : null, orderId);
    }

    public void clearCoupon(int orderId) {
        String sql = "UPDATE " + ORDER_TABLE + " SET coupon_code = NULL, discount_percent = NULL, discount_amount = NULL WHERE id = ? AND order_status = 'OPEN'";
        jdbcTemplate.update(sql, orderId);
    }

    public List<Order> getAllOrderOpen(String userEmail) {

        String sql = "SELECT * FROM " + ORDER_TABLE + " WHERE user_email = ? AND order_status = 'OPEN'";
        return jdbcTemplate.query(sql, new OrderMapper(), userEmail);
    }
    public List<Order> getAllOrderByEmail(String userEmail) {

        // ORDER BY added - without it, SQL row order is unspecified, but
        // Order.jsx assumes the LAST element of this list is the customer's
        // current/open order. id ASC (insertion order) makes that
        // deterministic instead of depending on incidental query-plan/vacuum
        // behavior.
        String sql = "SELECT * FROM " + ORDER_TABLE + " WHERE user_email = ? ORDER BY id ASC";
        return jdbcTemplate.query(sql, new OrderMapper(), userEmail);
    }
    public String changeOrderStatusToReceived(String userEmail, String note) {
        String sql = "UPDATE " + ORDER_TABLE + " SET order_status = 'RECEIVED', note = ? WHERE user_email = ? AND order_status = 'OPEN'";
        jdbcTemplate.update(sql, note, userEmail);
        return "Order status updated successfully";
    }

    // The atomic "claim" used when a customer sends an order: only one caller
    // can turn a given OPEN order into RECEIVED (the count is 0 for a second,
    // simultaneous click), so stock is taken once per order.
    public int markOrderReceived(int orderId, String note) {
        String sql = "UPDATE " + ORDER_TABLE + " SET order_status = 'RECEIVED', note = ? WHERE id = ? AND order_status = 'OPEN'";
        return jdbcTemplate.update(sql, note, orderId);
    }

    // Undoes markOrderReceived when the stock could not be taken.
    public void revertOrderToOpen(int orderId) {
        String sql = "UPDATE " + ORDER_TABLE + " SET order_status = 'OPEN', note = NULL WHERE id = ? AND order_status = 'RECEIVED'";
        jdbcTemplate.update(sql, orderId);
    }

    public void updateOrderStatus(int orderId, String status) {
        String sql = "UPDATE " + ORDER_TABLE + " SET order_status = ? WHERE id = ?";
        jdbcTemplate.update(sql, status, orderId);
    }

    // Separate from updateOrderStatus above on purpose - only the
    // RECEIVED -> IN_PROGRESS transition ever calls this. If a later
    // transition (e.g. IN_PROGRESS -> READY) also wrote ready_by, it would
    // silently overwrite an already-set value back to whatever was passed
    // (usually null) - updateOrderStatus staying untouched is what protects
    // against that.
    public void updateOrderStatusAndReadyBy(int orderId, String status, java.time.LocalDate readyBy) {
        String sql = "UPDATE " + ORDER_TABLE + " SET order_status = ?, ready_by = ? WHERE id = ?";
        jdbcTemplate.update(sql, status, readyBy, orderId);
    }

    // ready_at/sent_at: the actual moment each stage happened, stamped by the
    // database itself (NOW()) rather than passed in from the app - avoids
    // any clock-skew question between app server and DB. Same
    // one-method-per-transition separation as updateOrderStatusAndReadyBy
    // above, for the same reason: a later status change must never
    // overwrite an already-set timestamp from an earlier one.
    public void updateOrderStatusAndReadyAt(int orderId, String status) {
        String sql = "UPDATE " + ORDER_TABLE + " SET order_status = ?, ready_at = NOW() WHERE id = ?";
        jdbcTemplate.update(sql, status, orderId);
    }

    public void updateOrderStatusAndSentAt(int orderId, String status) {
        String sql = "UPDATE " + ORDER_TABLE + " SET order_status = ?, sent_at = NOW() WHERE id = ?";
        jdbcTemplate.update(sql, status, orderId);
    }

    // Keren's "active orders" inbox in Admin - orders she still needs to act
    // on (already sent by the customer, not yet marked ready/shipped).
    public List<Order> getOrdersByStatuses(List<String> statuses) {
        // order_date is a plain DATE (see OrderMapper's .toLocalDate()), so
        // same-day orders had no deterministic relative order before - id
        // DESC as a tie-breaker makes "newest first" actually true within a
        // day too (id is auto-increment, a reliable recency signal - same
        // reasoning already applied to getAllOrderByEmail).
        String placeholders = String.join(",", statuses.stream().map(s -> "?").toArray(String[]::new));
        String sql = "SELECT * FROM " + ORDER_TABLE + " WHERE order_status IN (" + placeholders + ") ORDER BY order_date DESC, id DESC";
        return jdbcTemplate.query(sql, new OrderMapper(), statuses.toArray());
    }

    // Order Items

    public List<OrderItem> getOrderItems(int orderId) {
        String sql = "SELECT * FROM " + ORDER_ITEM_TABLE + " WHERE order_id = ? ORDER BY id";
        return jdbcTemplate.query(sql, new OrderItemsMapper(), orderId);
    }

    public void addOrderItem(OrderItem orderItem) {
        String sql = "INSERT INTO " + ORDER_ITEM_TABLE + " (order_id, product_id ,quantity ,price) VALUES (?, ?, ?,?)";
        jdbcTemplate.update(sql, orderItem.getOrderId(), orderItem.getProductId(), orderItem.getQuantity(),orderItem.getPrice());
    }
    // A box line always gets its own row (never merged into an existing one by
    // product_id): two boxes of the same size usually hold different chocolates.
    public void addBoxOrderItem(OrderItem orderItem, String compositionJson) {
        String sql = "INSERT INTO " + ORDER_ITEM_TABLE + " (order_id, product_id, quantity, price, composition) VALUES (?, ?, ?, ?, ?)";
        jdbcTemplate.update(sql, orderItem.getOrderId(), orderItem.getProductId(), orderItem.getQuantity(), orderItem.getPrice(), compositionJson);
    }

    public int updateBoxComposition(int orderId, int orderItemId, String compositionJson) {
        String sql = "UPDATE " + ORDER_ITEM_TABLE + " SET composition = ? WHERE order_id = ? AND id = ? AND composition IS NOT NULL";
        return jdbcTemplate.update(sql, compositionJson, orderId, orderItemId);
    }

    // Deleting by order_item id, scoped to the order, so one box line can go
    // without touching another line that shares its product_id.
    public int deleteOrderItemById(int orderId, int orderItemId) {
        String sql = "DELETE FROM " + ORDER_ITEM_TABLE + " WHERE order_id = ? AND id = ? AND composition IS NOT NULL";
        return jdbcTemplate.update(sql, orderId, orderItemId);
    }

    public void updateOrderItem(OrderItem orderItem) {
        String sql = "UPDATE " + ORDER_ITEM_TABLE + " SET  quantity = ? - 1  WHERE order_id = ? AND product_id = ? ";
        jdbcTemplate.update(sql, orderItem.getQuantity(), orderItem.getOrderId(), orderItem.getProductId());

    }

    public List<OrderItem> getOrderItemsByOrderId(int orderId) {
        String sql = "SELECT * FROM " + ORDER_ITEM_TABLE + " WHERE order_id = ? ORDER BY id";
        return jdbcTemplate.query(sql, new OrderItemsMapper(), orderId);
    }
public void deleteOrderItemsByOrderId(int orderId, int productId) {
    String sql = "DELETE FROM " + ORDER_ITEM_TABLE + " WHERE order_id = ? AND product_id = ? ";
    jdbcTemplate.update(sql, orderId, productId);
}
    public Integer getProductQuantityFromOrder(int orderId, int productId) {
        try {
        String sql = "SELECT quantity FROM " + ORDER_ITEM_TABLE + " WHERE order_id = ? AND product_id = ? ";
        return jdbcTemplate.queryForObject(sql, Integer.class, orderId, productId);
        } catch (Exception e) {
            return 0;
        }
    }
    public void deleteAllOrderItemsByOrderId(int orderId) {
        String sql = "DELETE FROM " + ORDER_ITEM_TABLE + " WHERE order_id = ?";
        jdbcTemplate.update(sql, orderId);
    }
    public void addQuantityToOrderItem(int orderId, int productId) {
        String sql = "UPDATE " + ORDER_ITEM_TABLE + " SET quantity = quantity + 1 WHERE order_id = ? AND product_id = ? ";
        jdbcTemplate.update(sql, orderId, productId);

    }

}
