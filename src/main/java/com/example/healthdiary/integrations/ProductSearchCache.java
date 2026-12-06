package com.example.healthdiary.integrations;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
class ProductSearchCache {
    private static final Duration TTL = Duration.ofHours(1);
    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final boolean enabled;

    ProductSearchCache(StringRedisTemplate redis, ObjectMapper json,
                       @Value("${diary.product.cache.enabled:false}") boolean enabled) {
        this.redis = redis;
        this.json = json;
        this.enabled = enabled;
    }

    JsonNode find(String url) {
        if (!enabled) return null;
        try {
            String value = redis.opsForValue().get(key(url));
            if (value != null) {
                JsonNode cached = json.readTree(value);
                if (cached.path("products").isArray()) return cached;
            }
        } catch (DataAccessException | JacksonException unavailable) {
            // A cache miss or outage falls back to the product catalog.
        }
        return null;
    }

    void store(String url, JsonNode data) {
        if (!enabled) return;
        try {
            redis.opsForValue().set(key(url), data.toString(), TTL);
        } catch (DataAccessException unavailable) {
            // Catalog results are usable even when the cache is unavailable.
        }
    }

    private static String key(String url) {
        return "healthdiary:products:v1:" + UUID.nameUUIDFromBytes(url.getBytes(StandardCharsets.UTF_8));
    }
}
