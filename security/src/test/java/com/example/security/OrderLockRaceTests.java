package com.example.security;

import com.example.security.model.Item;
import com.example.security.service.ItemService;
import com.example.security.service.WhatsAppNotificationService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// Through the real HTTP stack and filter chain: a double tap, two tabs or a retry must not create
// two open orders or send one order twice.
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:orderLockRaceDb",
        "jwt.secret=fZSqH+uXR6rlIy8iA8i4pjExx+Z/wnI1jUmQYXxgBwE="
})
class OrderLockRaceTests {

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

    private int call(HttpMethod method, String path, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return http.exchange(path, method, new HttpEntity<>(headers), String.class).getStatusCode().value();
    }

    private List<Integer> inParallel(int times, java.util.function.Supplier<Integer> call) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(times);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < times; i++) results.add(pool.submit(call::get));
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> f : results) statuses.add(f.get(60, TimeUnit.SECONDS));
        pool.shutdown();
        return statuses;
    }

    private void aCakeCosting(int id, String price) {
        Item cake = new Item();
        cake.setId(id);
        cake.setName("עוגה");
        cake.setCategory("cake");
        cake.setVeg(false);
        cake.setPrice(new BigDecimal(price));
        when(itemService.getItemById(id)).thenReturn(cake);
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    @Test
    void manyAddsAtOnceMakeOneOpenOrderWithEveryItemInIt() throws Exception {
        aCakeCosting(7, "100.00");
        String email = "race-add@example.com";
        String token = signUp(email);

        List<Integer> statuses = inParallel(12, () -> call(HttpMethod.POST, "/order/7", token));

        assertThat(statuses).allMatch(s -> s == 200);
        assertThat(count("SELECT COUNT(*) FROM orders WHERE user_email = ? AND order_status = 'OPEN'", email)).isEqualTo(1);
        assertThat(count("SELECT SUM(quantity) FROM order_items WHERE order_id = "
                + "(SELECT id FROM orders WHERE user_email = ? AND order_status = 'OPEN')", email)).isEqualTo(12);
    }

    @Test
    void sendingTheSameOrderManyTimesAtOnceSendsItOnce() throws Exception {
        aCakeCosting(8, "50.00");
        String email = "race-send@example.com";
        String token = signUp(email);
        call(HttpMethod.POST, "/order/8", token);

        List<Integer> statuses = inParallel(8, () -> call(HttpMethod.PUT, "/order", token));

        assertThat(statuses).allMatch(s -> s == 200);
        assertThat(count("SELECT COUNT(*) FROM orders WHERE user_email = ? AND order_status = 'RECEIVED'", email)).isEqualTo(1);
        verify(whatsApp, timeout(2000).times(1)).sendNewOrderNotification(any(), any());
    }

    @Test
    void aDifferentCustomerIsNotHeldUpByAnother() throws Exception {
        aCakeCosting(9, "10.00");
        String a = signUp("race-a@example.com");
        String b = signUp("race-b@example.com");
        inParallel(6, () -> call(HttpMethod.POST, "/order/9", a));
        inParallel(6, () -> call(HttpMethod.POST, "/order/9", b));
        assertThat(count("SELECT COUNT(*) FROM orders WHERE user_email = 'race-a@example.com' AND order_status = 'OPEN'")).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM orders WHERE user_email = 'race-b@example.com' AND order_status = 'OPEN'")).isEqualTo(1);
    }

    @Test
    void readsAreNeverLockedAndARefusedRequestTakesNoLock() throws Exception {
        String token = signUp("race-read@example.com");
        assertThat(call(HttpMethod.GET, "/order", token)).isEqualTo(200);
        assertThat(http.exchange("/order/7", HttpMethod.POST, HttpEntity.EMPTY, String.class).getStatusCode().value()).isIn(401, 403);
    }
}
