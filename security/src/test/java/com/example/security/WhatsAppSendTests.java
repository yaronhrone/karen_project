package com.example.security;

import com.example.security.model.CustomUser;
import com.example.security.model.Order;
import com.example.security.model.OrderDelivery;
import com.example.security.model.Status;
import com.example.security.service.WhatsAppNotificationService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

// Sends a new-order notification against a stand-in GreenAPI server and checks
// what arrives: the address (instance id and token in the path) and the message,
// including the coupon lines.
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:whatsappSendTestDb",
        "jwt.secret=fZSqH+uXR6rlIy8iA8i4pjExx+Z/wnI1jUmQYXxgBwE="
})
class WhatsAppSendTests {

    private static final List<String> requests = new CopyOnWriteArrayList<>();
    private static final HttpServer server = startServer();

    private static HttpServer startServer() {
        try {
            HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            s.createContext("/", exchange -> {
                String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath() + "\n" + body);
                byte[] reply = "{\"idMessage\":\"TEST\"}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, reply.length);
                exchange.getResponseBody().write(reply);
                exchange.close();
            });
            s.start();
            return s;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void greenApi(DynamicPropertyRegistry registry) {
        registry.add("green-api.id-instance", () -> "7107123456");
        registry.add("green-api.api-token-instance", () -> "TESTTOKEN");
        registry.add("green-api.keren-phone", () -> "972500000000");
        registry.add("green-api.api-url", () -> "http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterAll
    static void stop() {
        server.stop(0);
    }

    @Autowired
    private WhatsAppNotificationService service;

    @BeforeEach
    void clear() {
        requests.clear();
    }

    @Test
    void newOrderMessageReachesTheInstanceAddressWithCouponLines() {
        Order order = new Order();
        order.setId(77);
        order.setUserEmail("buyer@example.com");
        order.setStatus(Status.RECEIVED);
        order.setOrderItems(new ArrayList<>());
        order.setCouponCode("OPENING10");
        order.setDiscountPercent(10);
        order.setSubtotalPrice(new BigDecimal("108.00"));
        order.setTotalPrice(new BigDecimal("97.00"));
        CustomUser customer = new CustomUser();
        customer.setFirstName("Test");
        customer.setLastName("Buyer");
        customer.setPhone("0501234567");

        service.sendNewOrderNotification(order, customer);

        assertThat(requests).hasSize(1);
        String request = requests.getFirst();
        assertThat(request).startsWith("POST /waInstance7107123456/sendMessage/TESTTOKEN");
        assertThat(request).contains("972500000000@c.us");
        assertThat(request).contains("OPENING10");
        assertThat(request).contains("97.00");
    }

    @Test
    void deliveryOrderMessageHasPlaceAddressNoteAndFee() {
        Order order = new Order();
        order.setId(78);
        order.setUserEmail("buyer@example.com");
        order.setStatus(Status.RECEIVED);
        order.setOrderItems(new ArrayList<>());
        order.setDelivery(new OrderDelivery("בית עובד", null, "להתקשר מהשער", new BigDecimal("35.00")));
        order.setTotalPrice(new BigDecimal("135.00"));
        CustomUser customer = new CustomUser();
        customer.setPhone("0501234567");

        service.sendNewOrderNotification(order, customer);

        String request = requests.getFirst();
        assertThat(request).contains("בית עובד").contains("ללא כתובת").contains("להתקשר מהשער").contains("35.00").contains("135.00");
        assertThat(request).doesNotContain("איסוף עצמי");
    }

    @Test
    void pickupOrderMessageSaysPickup() {
        Order order = new Order();
        order.setId(79);
        order.setUserEmail("buyer@example.com");
        order.setStatus(Status.RECEIVED);
        order.setOrderItems(new ArrayList<>());
        order.setTotalPrice(new BigDecimal("100.00"));
        service.sendNewOrderNotification(order, new CustomUser());
        assertThat(requests.getFirst()).contains("איסוף עצמי");
    }
}
