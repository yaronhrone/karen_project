package com.example.karen_project;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.security.Key;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end through the real filter chain, controller, service and (H2) repository.
 * Redis is deliberately unreachable, so every read here also proves the cache fails open.
 */
// Own in-memory database: data.sql creates the tables with a plain CREATE TABLE, so a second
// Spring context in the same JVM (contextLoads) cannot share the default 'mydb' with this one.
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:itemsapitests")
@AutoConfigureMockMvc
class ItemsApiTests {

    @Autowired
    private MockMvc mvc;

    @Value("${jwt.secret}")
    private String secret;

    private Key key(String base64Secret) {
        return Keys.hmacShaKeyFor(Decoders.BASE64.decode(base64Secret));
    }

    private String token(String role, long validForMillis, String base64Secret) {
        return Jwts.builder()
                .setSubject("tester@test.local")
                .claim("roles", List.of(role))
                .setExpiration(new Date(System.currentTimeMillis() + validForMillis))
                .signWith(key(base64Secret), SignatureAlgorithm.HS256)
                .compact();
    }

    private String admin() { return token("ADMIN", 3_600_000, secret); }


    private final com.fasterxml.jackson.databind.ObjectMapper json = new com.fasterxml.jackson.databind.ObjectMapper();

    /** The by-name endpoint is Postgres full-text search (not available on the H2 used here), so go through the list. */
    private com.fasterxml.jackson.databind.JsonNode find(String name) throws Exception {
        String body = mvc.perform(get("/api/items/all/?page=1&size=500")).andReturn().getResponse().getContentAsString();
        for (com.fasterxml.jackson.databind.JsonNode node : json.readTree(body)) {
            if (name.equals(node.path("name").asText())) return node;
        }
        return null;
    }

    private String idOf(String name) throws Exception {
        com.fasterxml.jackson.databind.JsonNode node = find(name);
        assertTrue(node != null, "item not found: " + name);
        return node.path("id").asText();
    }

    private String uniqueName() { return "בדיקה-" + UUID.randomUUID().toString().substring(0, 8); }

    // id is absent on purpose: it is a primitive int, and the Boot 4 / Jackson 3 default
    // (FAIL_ON_NULL_FOR_PRIMITIVES) used to reject exactly this body with a 500.
    private String itemJson(String name, String extra) {
        return "{\"name\":\"" + name + "\",\"description\":\"d\",\"price\":12.5,\"category\":\"cake\","
                + "\"veg\":true,\"stock\":5,\"image\":\"x.png\",\"delete_img_id\":\"k\"" + extra + "}";
    }

    private MvcResult create(String json, String token) throws Exception {
        var request = post("/api/items").contentType(MediaType.APPLICATION_JSON).content(json);
        if (token != null) request = request.header("Authorization", "Bearer " + token);
        return mvc.perform(request).andReturn();
    }

    @Test
    void publicReadsNeedNoLoginAndWorkWithRedisDown() throws Exception {
        mvc.perform(get("/api/items/boxes")).andExpect(status().isOk());
        mvc.perform(get("/api/items/all/?page=1&size=5")).andExpect(status().isOk());
        mvc.perform(get("/api/items/get_by_category/cake/?page=1&size=5")).andExpect(status().isOk());
    }

    @Test
    void adminCanCreateAnItemWithoutAnIdAndItIsReadableBackWithEveryField() throws Exception {
        String name = uniqueName();
        MvcResult created = create(itemJson(name, ""), admin());
        assertEquals(200, created.getResponse().getStatus(), created.getResponse().getContentAsString());

        com.fasterxml.jackson.databind.JsonNode item = find(name);
        assertTrue(item != null, "created item is not in the list");
        assertEquals(12.5, item.path("price").asDouble());
        assertEquals(5, item.path("stock").asInt());
        assertEquals("k", item.path("delete_img_id").asText());
        assertEquals("cake", item.path("category").asText());
        assertEquals(true, item.path("veg").asBoolean());

        String byId = mvc.perform(get("/api/items/get-by-id/" + item.path("id").asText())).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertEquals(name, json.readTree(byId).path("name").asText());
    }

    @Test
    void unknownFieldsInTheBodyAreIgnoredNotRejected() throws Exception {
        MvcResult created = create(itemJson(uniqueName(), ",\"somethingNew\":123"), admin());
        assertEquals(200, created.getResponse().getStatus(), created.getResponse().getContentAsString());
    }

    @Test
    void creatingRequiresAnAdminToken() throws Exception {
        String json = itemJson(uniqueName(), "");
        assertEquals(403, create(json, null).getResponse().getStatus(), "no token");
        assertEquals(403, create(json, token("USER", 3_600_000, secret)).getResponse().getStatus(), "customer token");
        assertEquals(403, create(json, token("ADMIN", -1000, secret)).getResponse().getStatus(), "expired token");
        String otherSecret = "b3RoZXItc2VjcmV0LWtleS1vdGhlci1zZWNyZXQta2V5LW90aGVyLXNlY3JldC1rZXk=";
        assertEquals(403, create(json, token("ADMIN", 3_600_000, otherSecret)).getResponse().getStatus(), "wrong signature");
        assertEquals(403, create(json, "not.a.jwt").getResponse().getStatus(), "garbage token");
    }

    @Test
    void anUnsignedAlgNoneTokenIsRefused() throws Exception {
        String unsigned = Jwts.builder().setSubject("x").claim("roles", List.of("ADMIN"))
                .setExpiration(new Date(System.currentTimeMillis() + 3_600_000)).compact();
        assertEquals(403, create(itemJson(uniqueName(), ""), unsigned).getResponse().getStatus());
    }

    @Test
    void stockEndpointsAreOnlyForTheStockServiceRole() throws Exception {
        String name = uniqueName();
        create(itemJson(name, ""), admin());
        String id = idOf(name);
        String lines = "[{\"id\":" + id + ",\"quantity\":2}]";

        mvc.perform(post("/api/items/stock/take").contentType(MediaType.APPLICATION_JSON).content(lines))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/items/stock/take").contentType(MediaType.APPLICATION_JSON).content(lines)
                .header("Authorization", "Bearer " + admin())).andExpect(status().isForbidden());

        String stockToken = token("STOCK_SERVICE", 3_600_000, secret);
        mvc.perform(post("/api/items/stock/take").contentType(MediaType.APPLICATION_JSON).content(lines)
                .header("Authorization", "Bearer " + stockToken)).andExpect(status().isOk());
        assertTrue(mvc.perform(get("/api/items/get-by-id/" + id)).andReturn().getResponse()
                .getContentAsString().contains("\"stock\":3"));

        mvc.perform(post("/api/items/stock/restore").contentType(MediaType.APPLICATION_JSON).content(lines)
                .header("Authorization", "Bearer " + stockToken)).andExpect(status().isOk());
        assertTrue(mvc.perform(get("/api/items/get-by-id/" + id)).andReturn().getResponse()
                .getContentAsString().contains("\"stock\":5"));
    }

    @Test
    void takingMoreThanTheStockIsRefusedAndNothingIsTaken() throws Exception {
        String name = uniqueName();
        create(itemJson(name, ""), admin());
        String id = idOf(name);
        String stockToken = token("STOCK_SERVICE", 3_600_000, secret);
        MvcResult result = mvc.perform(post("/api/items/stock/take").contentType(MediaType.APPLICATION_JSON)
                .content("[{\"id\":" + id + ",\"quantity\":99}]").header("Authorization", "Bearer " + stockToken)).andReturn();
        assertTrue(result.getResponse().getContentAsString().contains(name), result.getResponse().getContentAsString());
        assertTrue(mvc.perform(get("/api/items/get-by-id/" + id)).andReturn().getResponse()
                .getContentAsString().contains("\"stock\":5"));
    }

    @Test
    void negativeStockIsRefusedOnCreate() throws Exception {
        String name = uniqueName();
        create(itemJson(name, "").replace("\"stock\":5", "\"stock\":-1"), admin());
        assertEquals(null, find(name), "an item with negative stock must not be stored");
    }

    @Test
    void aMissingItemIs404AndMalformedInputIsNeverA500() throws Exception {
        mvc.perform(get("/api/items/get-by-id/99999999")).andExpect(status().isNotFound());
        int bad = mvc.perform(get("/api/items/get-by-id/abc")).andReturn().getResponse().getStatus();
        assertEquals(400, bad);
        int broken = mvc.perform(post("/api/items").contentType(MediaType.APPLICATION_JSON).content("{bad")
                .header("Authorization", "Bearer " + admin())).andReturn().getResponse().getStatus();
        assertEquals(400, broken);
    }

    @Test
    void deleteByIdNeedsAdminAndRemovesTheItem() throws Exception {
        String name = uniqueName();
        create(itemJson(name, ""), admin());
        String id = idOf(name);
        mvc.perform(delete("/api/items/delete_by_id/" + id)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/items/delete_by_id/" + id).header("Authorization", "Bearer " + admin()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/items/get-by-id/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void corsAllowsTheStorefrontOriginOnly() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options("/api/items/boxes")
                        .header("Origin", "http://localhost:3000").header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options("/api/items/boxes")
                        .header("Origin", "https://evil.example").header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden());
    }
}
