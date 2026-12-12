package com.example.campuspass.service.support;

import com.example.campuspass.config.HotspotProperties;
import com.example.campuspass.utils.lua_execute.ExecuteHotspot;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.DefaultMessage;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class CacheInvalidationListenerTest {

    private static final long ACTIVITY_ID = 46L;

    private ActivityDetailMultiCache multiCacheWith(Cache<Long, String> cache) {
        HotspotProperties properties = new HotspotProperties();
        properties.setEnabled(true);
        ActivityHotspotDetector detector = new ActivityHotspotDetector(new ExecuteHotspot(), properties) {
            @Override
            public boolean isHot(Long activityId) {
                return true;
            }
        };
        return new ActivityDetailMultiCache(cache, detector);
    }

    @Test
    void onMessageInvalidatesActivityInL1() {
        Cache<Long, String> cache = Caffeine.newBuilder().maximumSize(10)
                .expireAfterWrite(Duration.ofSeconds(20)).build();
        ActivityDetailMultiCache multiCache = multiCacheWith(cache);
        cache.put(ACTIVITY_ID, "json-46");
        cache.put(99L, "json-99");
        CacheInvalidationListener listener = new CacheInvalidationListener(multiCache);

        DefaultMessage message = new DefaultMessage(
                "activity:cache:invalidate".getBytes(StandardCharsets.UTF_8),
                String.valueOf(ACTIVITY_ID).getBytes(StandardCharsets.UTF_8));
        listener.onMessage(message, "activity:cache:invalidate".getBytes(StandardCharsets.UTF_8));

        assertNull(cache.getIfPresent(ACTIVITY_ID), "收到消息后该活动 L1 应被清除");
        assertEquals("json-99", cache.getIfPresent(99L), "其他活动不受影响");
    }

    @Test
    void handleInvalidatesFromPlainPayload() {
        Cache<Long, String> cache = Caffeine.newBuilder().maximumSize(10).build();
        ActivityDetailMultiCache multiCache = multiCacheWith(cache);
        cache.put(ACTIVITY_ID, "json-46");
        CacheInvalidationListener listener = new CacheInvalidationListener(multiCache);

        listener.handle("46");

        assertNull(cache.getIfPresent(ACTIVITY_ID));
    }

    @Test
    void ignoresMalformedPayloads() {
        Cache<Long, String> cache = Caffeine.newBuilder().maximumSize(10).build();
        ActivityDetailMultiCache multiCache = multiCacheWith(cache);
        cache.put(ACTIVITY_ID, "json-46");
        CacheInvalidationListener listener = new CacheInvalidationListener(multiCache);

        listener.handle(null);
        listener.handle("");
        listener.handle("   ");
        listener.handle("not-a-number");
        listener.handle("46abc");

        assertEquals("json-46", cache.getIfPresent(ACTIVITY_ID), "非法消息不应清缓存");
    }

    @Test
    void ignoresNullMessage() {
        Cache<Long, String> cache = Caffeine.newBuilder().maximumSize(10).build();
        CacheInvalidationListener listener = new CacheInvalidationListener(multiCacheWith(cache));

        assertDoesNotThrow(() -> listener.onMessage(null, null));
    }
}
