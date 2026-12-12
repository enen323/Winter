package com.example.campuspass.service.support;

import com.example.campuspass.config.HotspotProperties;
import com.example.campuspass.utils.RedisConstants;
import com.example.campuspass.utils.lua_execute.ExecuteHotspot;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ActivityDetailMultiCacheTest {

    private static final long ACTIVITY_ID = 46L;
    private static final String JSON = "{\"activityId\":46,\"activityName\":\"test\"}";

    private Cache<Long, String> newCache() {
        return Caffeine.newBuilder().maximumSize(500).expireAfterWrite(Duration.ofSeconds(20)).build();
    }

    private HotspotProperties properties() {
        HotspotProperties properties = new HotspotProperties();
        properties.setEnabled(true);
        return properties;
    }

    /** isHot 恒返回指定值的 detector；计数仍走真实 AtomicLong。 */
    private ActivityHotspotDetector detector(boolean hot) {
        return new ActivityHotspotDetector(new ExecuteHotspot(), properties()) {
            @Override
            public boolean isHot(Long activityId) {
                return hot;
            }
        };
    }

    @Test
    void hotMissLoadsAndBackfillsL1() {
        Cache<Long, String> cache = newCache();
        ActivityHotspotDetector detector = detector(true);
        ActivityDetailMultiCache multiCache = new ActivityDetailMultiCache(cache, detector);
        AtomicInteger loaderCalls = new AtomicInteger();

        String first = multiCache.get(ACTIVITY_ID, id -> {
            loaderCalls.incrementAndGet();
            return JSON;
        });
        String second = multiCache.get(ACTIVITY_ID, id -> {
            loaderCalls.incrementAndGet();
            return JSON;
        });

        assertEquals(JSON, first);
        assertEquals(JSON, second);
        assertEquals(1, loaderCalls.get(), "回填后第二次应命中 L1，不再回源");
        assertEquals(JSON, cache.getIfPresent(ACTIVITY_ID));
        assertEquals(1L, detector.snapshot().getL1Hits());
        assertEquals(1L, detector.snapshot().getL1Misses());
        assertEquals(0.5, detector.snapshot().getL1HitRate(), 0.0001);
    }

    @Test
    void nonHotBypassesL1Entirely() {
        Cache<Long, String> cache = newCache();
        ActivityHotspotDetector detector = detector(false);
        ActivityDetailMultiCache multiCache = new ActivityDetailMultiCache(cache, detector);
        AtomicInteger loaderCalls = new AtomicInteger();

        multiCache.get(ACTIVITY_ID, id -> {
            loaderCalls.incrementAndGet();
            return JSON;
        });
        multiCache.get(ACTIVITY_ID, id -> {
            loaderCalls.incrementAndGet();
            return JSON;
        });

        assertEquals(2, loaderCalls.get(), "非热点每次都回源");
        assertNull(cache.getIfPresent(ACTIVITY_ID), "非热点不写 L1");
        assertEquals(0L, detector.snapshot().getL1Hits());
        assertEquals(0L, detector.snapshot().getL1Misses());
    }

    @Test
    void hotHitOnPrepopulatedL1SkipsLoader() {
        Cache<Long, String> cache = newCache();
        cache.put(ACTIVITY_ID, JSON);
        ActivityHotspotDetector detector = detector(true);
        ActivityDetailMultiCache multiCache = new ActivityDetailMultiCache(cache, detector);
        AtomicInteger loaderCalls = new AtomicInteger();

        String result = multiCache.get(ACTIVITY_ID, id -> {
            loaderCalls.incrementAndGet();
            return "should-not-be-used";
        });

        assertEquals(JSON, result);
        assertEquals(0, loaderCalls.get());
        assertEquals(1L, detector.snapshot().getL1Hits());
    }

    @Test
    void notFoundIsNotCachedInL1() {
        Cache<Long, String> cache = newCache();
        ActivityDetailMultiCache multiCache = new ActivityDetailMultiCache(cache, detector(true));
        AtomicInteger loaderCalls = new AtomicInteger();

        String first = multiCache.get(ACTIVITY_ID, id -> {
            loaderCalls.incrementAndGet();
            return RedisConstants.CACHE_NOT_FOUND_VALUE;
        });
        String second = multiCache.get(ACTIVITY_ID, id -> {
            loaderCalls.incrementAndGet();
            return RedisConstants.CACHE_NOT_FOUND_VALUE;
        });

        assertEquals(RedisConstants.CACHE_NOT_FOUND_VALUE, first);
        assertEquals(RedisConstants.CACHE_NOT_FOUND_VALUE, second);
        assertEquals(2, loaderCalls.get(), "空值标记不写 L1，每次回源由 Redis 空值缓存兜底");
        assertNull(cache.getIfPresent(ACTIVITY_ID));
    }

    @Test
    void invalidateRemovesSingleActivityFromL1() {
        Cache<Long, String> cache = newCache();
        ActivityDetailMultiCache multiCache = new ActivityDetailMultiCache(cache, detector(true));
        multiCache.get(ACTIVITY_ID, id -> JSON);
        multiCache.get(99L, id -> "99-json");
        assertEquals(JSON, cache.getIfPresent(ACTIVITY_ID));

        multiCache.invalidate(ACTIVITY_ID);

        assertNull(cache.getIfPresent(ACTIVITY_ID));
        assertEquals("99-json", cache.getIfPresent(99L), "失效单个活动不影响其他条目");
    }

    @Test
    void nullValueIsNotCachedInL1() {
        Cache<Long, String> cache = newCache();
        ActivityDetailMultiCache multiCache = new ActivityDetailMultiCache(cache, detector(true));
        AtomicInteger loaderCalls = new AtomicInteger();

        multiCache.get(ACTIVITY_ID, id -> {
            loaderCalls.incrementAndGet();
            return null;
        });
        multiCache.get(ACTIVITY_ID, id -> {
            loaderCalls.incrementAndGet();
            return null;
        });

        assertEquals(2, loaderCalls.get());
        assertNull(cache.getIfPresent(ACTIVITY_ID));
    }
}
