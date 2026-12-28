package com.example.karen_project;

import com.example.karen_project.model.Items;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The cache stores items as JSON in Redis (see RedisConfig). A serializer or Jackson upgrade that
 * cannot read back what it wrote would quietly turn every cache hit into an error that is
 * swallowed by the fail-open guard - so the round trip is pinned here, without needing Redis.
 */
class ItemCacheSerializationTests {

    private final GenericJackson2JsonRedisSerializer serializer = new GenericJackson2JsonRedisSerializer();

    private Items sample() {
        Items item = new Items();
        item.setId(7);
        item.setName("פרלין \"מיוחד\" 🍫");
        item.setDescription("תיאור\nבשתי שורות");
        item.setVeg(true);
        item.setCategory("chocolate");
        item.setImage("https://example.test/a.png");
        item.setPrice(new BigDecimal("12.50"));
        item.setDeleteImgId("key-1");
        item.setStock(null);
        item.setLayout("{\"cols\":3}");
        return item;
    }

    @Test
    void oneItemSurvivesTheRoundTrip() {
        Items back = (Items) serializer.deserialize(serializer.serialize(sample()));
        assertEquals(sample().getName(), back.getName());
        assertEquals(sample().getDescription(), back.getDescription());
        assertEquals(0, new BigDecimal("12.50").compareTo(back.getPrice()));
        assertEquals(sample().getDeleteImgId(), back.getDeleteImgId());
        assertEquals(sample().getLayout(), back.getLayout());
        assertEquals(true, back.getVeg());
        assertEquals(null, back.getStock());
    }

    @Test
    @SuppressWarnings("unchecked")
    void aPageOfItemsSurvivesTheRoundTripAsItems() {
        List<Items> back = (List<Items>) serializer.deserialize(serializer.serialize(new java.util.ArrayList<>(List.of(sample(), sample()))));
        assertEquals(2, back.size());
        assertEquals(Items.class, back.get(0).getClass());
        assertEquals(7, back.get(1).getId());
    }

    @Test
    @SuppressWarnings("unchecked")
    void anEmptyPageSurvivesTheRoundTrip() {
        List<Items> back = (List<Items>) serializer.deserialize(serializer.serialize(new java.util.ArrayList<Items>()));
        assertEquals(0, back.size());
    }
}
