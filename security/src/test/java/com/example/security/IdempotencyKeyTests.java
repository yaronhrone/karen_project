package com.example.security;

import com.example.security.model.Item;
import com.example.security.service.IdempotencyStore;
import com.example.security.service.ItemService;
import com.example.security.service.WhatsAppNotificationService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// Idempotency-Key through the real HTTP stack: the same key means the same answer and the work
// is done once; no key means the old behaviour. (The store is in memory here - no Redis in tests.)
@AutoConfigureTestRestTemplate
@Import(IdempotencyKeyTests.InMemoryStore.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:idempotencyDb",
        "jwt.secret=fZSqH+uXR6rlIy8iA8i4pjExx+Z/wnI1jUmQYXxgBwE="
})
class IdempotencyKeyTests {

    @TestConfiguration
    static class InMemoryStore {
        @Bean
        @Primary
        IdempotencyStore memoryStore() {
            return new IdempotencyStore() {
                private final Map<String, Stored> map = new ConcurrentHashMap<>();
                @Override public Stored find(String key) { return map.get(key); }
                @Override public void save(String key, Stored stored) { map.put(key, stored); }
            };
        }
    }

    @Autowired
    private TestRestTemplate http;
    @Autowired
    private JdbcTemplate jdbc;
    @MockitoBean
    private ItemService itemService;
    @MockitoBean
    private WhatsAppNotificationService whatsApp;

    private final ObjectMapper json = new ObjectMapper();

    private String signUp(String email) throws Exception {
        http.postForEntity("/users/register", Map.of("first_name", "ד", "last_name", "כ", "email", email,
                "phone", "0500000000", "address", "יבנה", "password", "Sup3r$ecret"), String.class);
        JsonNode login = json.readTree(http.postForEntity("/authenticate",
                Map.of("email", email, "password", "Sup3r$ecret"), String.class).getBody());
        return login.get("jwt").asString();
    }

    private ResponseEntity<String> call(HttpMethod method, String path, String token, String key) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        if (key != null) headers.set("Idempotency-Key", key);
        return http.exchange(path, method, new HttpEntity<>(headers), String.class);
    }

    private void aCake(int id) {
        Item cake = new Item();
        cake.setId(id);
        cake.setName("עוגה");
        cake.setCategory("cake");
        cake.setVeg(false);
        cake.setPrice(new BigDecimal("100.00"));
        when(itemService.getItemById(id)).thenReturn(cake);
    }

    private int quantityInOpenOrder(String email) {
        Integer q = jdbc.queryForObject("SELECT COALESCE(SUM(quantity),0) FROM order_items WHERE order_id IN "
                + "(SELECT id FROM orders WHERE user_email = ? AND order_status = 'OPEN')", Integer.class, email);
        return q;
    }

    @Test
    void theSameKeyAddsOnlyOnceAndGetsTheSameAnswer() throws Exception {
        aCake(21);
        String email = "idem-add@example.com";
        String token = signUp(email);

        ResponseEntity<String> first = call(HttpMethod.POST, "/order/21", token, "key-add-0001");
        ResponseEntity<String> again = call(HttpMethod.POST, "/order/21", token, "key-add-0001");

        assertThat(first.getStatusCode().value()).isEqualTo(200);
        assertThat(again.getStatusCode().value()).isEqualTo(200);
        assertThat(again.getBody()).isEqualTo(first.getBody());
        assertThat(again.getHeaders().getFirst("Idempotent-Replayed")).isEqualTo("true");
        assertThat(first.getHeaders().getFirst("Idempotent-Replayed")).isNull();
        assertThat(quantityInOpenOrder(email)).isEqualTo(1);
    }

    @Test
    void aNewKeyOrNoKeyIsANewRequest() throws Exception {
        aCake(22);
        String email = "idem-new@example.com";
        String token = signUp(email);

        call(HttpMethod.POST, "/order/22", token, "key-new-0001");
        call(HttpMethod.POST, "/order/22", token, "key-new-0002");
        call(HttpMethod.POST, "/order/22", token, null);

        assertThat(quantityInOpenOrder(email)).isEqualTo(3);
    }

    @Test
    void manyCopiesAtOnceWithOneKeyDoTheWorkOnce() throws Exception {
        aCake(23);
        String email = "idem-race@example.com";
        String token = signUp(email);

        ExecutorService pool = Executors.newFixedThreadPool(10);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            results.add(pool.submit(() -> call(HttpMethod.POST, "/order/23", token, "key-race-0001").getStatusCode().value()));
        }
        for (Future<Integer> f : results) assertThat(f.get(60, TimeUnit.SECONDS)).isEqualTo(200);
        pool.shutdown();

        assertThat(quantityInOpenOrder(email)).isEqualTo(1);
    }

    @Test
    void sendingTheOrderWithTheSameKeyTwiceSendsOnce() throws Exception {
        aCake(24);
        String email = "idem-send@example.com";
        String token = signUp(email);
        call(HttpMethod.POST, "/order/24", token, "key-cart-0001");

        ResponseEntity<String> first = call(HttpMethod.PUT, "/order", token, "key-send-0001");
        ResponseEntity<String> again = call(HttpMethod.PUT, "/order", token, "key-send-0001");

        assertThat(first.getStatusCode().value()).isEqualTo(200);
        assertThat(again.getStatusCode().value()).isEqualTo(200);
        assertThat(again.getBody()).isEqualTo(first.getBody());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM orders WHERE user_email = ? AND order_status = 'RECEIVED'",
                Integer.class, email)).isEqualTo(1);
        verify(whatsApp, timeout(2000).times(1)).sendNewOrderNotification(any(), any());
    }

    @Test
    void aKeyIsNeverSharedBetweenCustomersOrActions() throws Exception {
        aCake(25);
        String a = signUp("idem-a@example.com");
        String b = signUp("idem-b@example.com");

        call(HttpMethod.POST, "/order/25", a, "key-shared-01");
        ResponseEntity<String> other = call(HttpMethod.POST, "/order/25", b, "key-shared-01");

        assertThat(other.getHeaders().getFirst("Idempotent-Replayed")).isNull();
        assertThat(quantityInOpenOrder("idem-b@example.com")).isEqualTo(1);
    }

    @Test
    void aRefusedRequestIsNotRememberedSoItCanBeRetried() throws Exception {
        String email = "idem-refused@example.com";
        String token = signUp(email);
        // 404: no such item yet
        when(itemService.getItemById(26)).thenReturn(null);
        ResponseEntity<String> refused = call(HttpMethod.POST, "/order/26", token, "key-retry-0001");
        assertThat(refused.getStatusCode().is2xxSuccessful()).isFalse();

        aCake(26);
        ResponseEntity<String> retried = call(HttpMethod.POST, "/order/26", token, "key-retry-0001");
        assertThat(retried.getStatusCode().value()).isEqualTo(200);
        assertThat(retried.getHeaders().getFirst("Idempotent-Replayed")).isNull();
    }

    @Test
    void aMalformedKeyIsRejected() throws Exception {
        aCake(27);
        String token = signUp("idem-bad@example.com");
        assertThat(call(HttpMethod.POST, "/order/27", token, "short").getStatusCode().value()).isEqualTo(400);
        assertThat(call(HttpMethod.POST, "/order/27", token, "has spaces and <tags> in it!").getStatusCode().value()).isEqualTo(400);
    }
}
