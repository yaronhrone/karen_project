package com.example.security;

import com.example.security.model.*;
import com.example.security.repository.DeliveryRepository;
import com.example.security.service.DeliveryService;
import com.example.security.service.OrderService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Delivery against the real tables (H2): the seeded areas, fees that come from
// the table, an order's delivery row, and the total that includes the fee.
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:deliveryTestDb",
        "jwt.secret=fZSqH+uXR6rlIy8iA8i4pjExx+Z/wnI1jUmQYXxgBwE="
})
class DeliveryTests {

    @Autowired
    private DeliveryService deliveryService;
    @Autowired
    private DeliveryRepository deliveryRepository;
    @Autowired
    private OrderService orderService;
    @Autowired
    private JdbcTemplate jdbc;

    private int newOrder(String email) {
        jdbc.update("INSERT INTO users (first_name, last_name, email, phone, address, password, role, auth_provider) "
                + "SELECT 'T', 'T', ?, '0500000000', '', 'x', 'USER', 'LOCAL' WHERE NOT EXISTS (SELECT 1 FROM users WHERE email = ?)", email, email);
        jdbc.update("INSERT INTO orders (user_email, order_status, total_price, address_shipping) VALUES (?, 'OPEN', 0, '')", email);
        return jdbc.queryForObject("SELECT MAX(id) FROM orders", Integer.class);
    }

    @Test
    void theStartingPlacesAreServedAt35() {
        List<DeliveryOption> options = deliveryService.options();
        assertThat(options).extracting(DeliveryOption::city).contains("יבנה", "נס ציונה", "כפר הנגיד", "גאליה", "אירוס");
        assertThat(options).allSatisfy(o -> assertThat(o.price()).isEqualByComparingTo("35"));
    }

    @Test
    void aPlaceOutsideTheListIsRefused() {
        assertThatThrownBy(() -> deliveryService.requireServed("תל אביב"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("אין משלוח");
        assertThatThrownBy(() -> deliveryService.requireServed("  "))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("לבחור ישוב");
        assertThat(deliveryService.requireServed("  יבנה ").city()).isEqualTo("יבנה");
    }

    @Test
    void deliveryRowIsSavedFoundAndRemovedWithItsOrder() {
        int id = newOrder("d1@example.com");
        deliveryRepository.save(id, new OrderDelivery("יבנה", null, "להתקשר", new BigDecimal("35.00")));
        deliveryRepository.save(id, new OrderDelivery("נס ציונה", "הרצל 5", null, new BigDecimal("35.00")));
        OrderDelivery d = deliveryRepository.find(id);
        assertThat(d.city()).isEqualTo("נס ציונה");
        assertThat(d.address()).isEqualTo("הרצל 5");
        assertThat(deliveryRepository.lastOf("d1@example.com").city()).isEqualTo("נס ציונה");
        assertThat(deliveryRepository.findForOrders(List.of(id))).containsKey(id);
        jdbc.update("DELETE FROM orders WHERE id = ?", id);
        assertThat(deliveryRepository.find(id)).isNull();
    }

    @Test
    void theTotalIncludesTheFeeAndAPickupHasNone() {
        int pickup = newOrder("d2@example.com");
        int delivery = newOrder("d2@example.com");
        deliveryRepository.save(delivery, new OrderDelivery("יבנה", null, null, new BigDecimal("35.00")));
        Order p = orderService.getOrderByIdForAdmin(pickup);
        Order d = orderService.getOrderByIdForAdmin(delivery);
        assertThat(p.getDelivery()).isNull();
        assertThat(p.getTotalPrice()).isEqualByComparingTo("0");
        assertThat(d.getDelivery().city()).isEqualTo("יבנה");
        assertThat(d.getTotalPrice()).isEqualByComparingTo("35");
    }

    @Test
    void aMinimumOrderBlocksDeliveryBelowIt() throws Exception {
        var m = DeliveryService.class.getDeclaredMethod("checkMinimum", DeliveryOption.class, BigDecimal.class);
        m.setAccessible(true);
        DeliveryOption option = new DeliveryOption("יבנה", new BigDecimal("35"), new BigDecimal("100"));
        m.invoke(null, option, new BigDecimal("100"));
        assertThatThrownBy(() -> {
            try {
                m.invoke(null, option, new BigDecimal("99"));
            } catch (java.lang.reflect.InvocationTargetException e) {
                throw e.getCause();
            }
        }).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("100");
    }

    @Test
    void keranCanAddAPlaceAndChangeThePriceAndItTakesEffectAtOnce() {
        DeliveryZoneRequest zone = new DeliveryZoneRequest();
        zone.setName("אזור בדיקה");
        zone.setPrice(new BigDecimal("50"));
        int zoneId = deliveryService.createZone(zone);
        deliveryService.addCity(zoneId, "עיר בדיקה");
        assertThat(deliveryService.requireServed("עיר בדיקה").price()).isEqualByComparingTo("50");
        assertThatThrownBy(() -> deliveryService.addCity(zoneId, "עיר בדיקה")).isInstanceOf(IllegalArgumentException.class);

        zone.setPrice(new BigDecimal("42"));
        zone.setMinOrder(new BigDecimal("100"));
        deliveryService.updateZone(zoneId, zone);
        assertThat(deliveryService.requireServed("עיר בדיקה").price()).isEqualByComparingTo("42");
        assertThat(deliveryService.requireServed("עיר בדיקה").minOrder()).isEqualByComparingTo("100");

        zone.setActive(false);
        deliveryService.updateZone(zoneId, zone);
        assertThatThrownBy(() -> deliveryService.requireServed("עיר בדיקה")).isInstanceOf(IllegalArgumentException.class);
        deliveryService.removeCity("עיר בדיקה");
        assertThat(deliveryService.zones().stream().flatMap(z -> z.cities().stream())).doesNotContain("עיר בדיקה");
    }

    @Test
    void invalidZoneFormsAreRefused() {
        DeliveryZoneRequest bad = new DeliveryZoneRequest();
        bad.setName("x");
        bad.setPrice(new BigDecimal("-1"));
        assertThatThrownBy(() -> deliveryService.createZone(bad)).isInstanceOf(IllegalArgumentException.class);
        bad.setPrice(null);
        assertThatThrownBy(() -> deliveryService.createZone(bad)).isInstanceOf(IllegalArgumentException.class);
    }

    // Ways someone might try to slip a place (or text) in that is not on Keren's list.
    @Test
    void hostileOrLookAlikePlacesAreAllRefused() {
        String[] attempts = {
                "תל אביב", "YAVNE", "yavne", "יבנה%", "%", "_", "יבנ_", "יבנה' OR '1'='1", "'; DROP TABLE delivery_cities; --",
                "יבנה\u200b", "\u200fיבנה", "יַבְנֶה", "יבנה\u00a0", "בית-עובד", "ביתעובד", "יבנה, ישראל", "יבנה (35)",
                "<script>alert(1)</script>", "נס  ציונה2", "א".repeat(5000), "ישוב אחר", "__other",
        };
        java.util.List<String> accepted = new java.util.ArrayList<>();
        for (String attempt : attempts) {
            try {
                deliveryService.requireServed(attempt);
                accepted.add(attempt.chars().mapToObj(c -> String.format("U+%04X", c)).limit(12)
                        .collect(java.util.stream.Collectors.joining(" ")));
            } catch (IllegalArgumentException expected) {
                // refused, as it should be
            }
        }
        assertThat(accepted).as("accepted by mistake").isEmpty();
        // The tables are still there and still full.
        assertThat(deliveryService.options()).hasSizeGreaterThanOrEqualTo(10);
        // Harmless variations are accepted and come back as the list's own spelling.
        assertThat(deliveryService.requireServed("\tבית   עובד\n").city()).isEqualTo("בית עובד");
        // Control characters at the edges are trimmed away; what is stored is the list's own spelling.
        assertThat(deliveryService.requireServed("יבנה\u0000").city()).isEqualTo("יבנה");
    }

    @Test
    void hostileAddressAndNoteAreKeptAsPlainTextOrRefusedWhenTooLong() {
        DeliveryOption yavne = deliveryService.requireServed("יבנה");
        String nasty = "'); DELETE FROM orders; -- <b>x</b> ${jndi:ldap://x}";
        OrderDelivery d = DeliveryService.build(yavne, new DeliveryRequest("יבנה", nasty, nasty));
        int id = newOrder("hostile@example.com");
        deliveryRepository.save(id, d);
        assertThat(deliveryRepository.find(id).address()).isEqualTo(nasty);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM orders WHERE id = ?", Integer.class, id)).isEqualTo(1);
        // Missing fields are fine (no address is allowed); the fee always comes from the table.
        OrderDelivery bare = DeliveryService.build(yavne, new DeliveryRequest("יבנה", null, null));
        assertThat(bare.address()).isNull();
        assertThat(bare.fee()).isEqualByComparingTo("35");
        assertThatThrownBy(() -> DeliveryService.build(yavne, new DeliveryRequest("יבנה", "א".repeat(256), null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DeliveryService.build(yavne, new DeliveryRequest("יבנה", null, "א".repeat(301))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aDeactivatedAreaStopsBeingServed() {
        DeliveryZoneRequest r = new DeliveryZoneRequest();
        r.setName("אזור זמני"); r.setPrice(new BigDecimal("50")); r.setMinOrder(BigDecimal.ZERO); r.setActive(true);
        int zone = deliveryService.createZone(r);
        deliveryService.addCity(zone, "מקום זמני");
        assertThat(deliveryService.requireServed("מקום זמני").price()).isEqualByComparingTo("50");
        r.setActive(false);
        deliveryService.updateZone(zone, r);
        assertThatThrownBy(() -> deliveryService.requireServed("מקום זמני")).isInstanceOf(IllegalArgumentException.class);
        // The same place cannot be listed twice, even with odd spacing.
        assertThatThrownBy(() -> deliveryService.addCity(zone, " יבנה ")).isInstanceOf(IllegalArgumentException.class);
    }
}
