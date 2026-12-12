package com.example.campuspass.service.support;

import com.example.campuspass.utils.RedisConstants;
import com.github.benmanes.caffeine.cache.Cache;
import org.springframework.stereotype.Component;

import java.util.function.Function;

/**
 * 活动详情多级缓存读取：L1 Caffeine → L2 Redis → L3 DB。
 *
 * <p>只有被 {@link ActivityHotspotDetector} 判定为热点的活动才走 L1；非热点直接回源 Redis，
 * 避免本地缓存被冷数据占满。空值标记（NOT_FOUND）不写入 L1，保持 Redis 层空值缓存的既有语义。</p>
 */
@Component
public class ActivityDetailMultiCache {

    private final Cache<Long, String> localCache;
    private final ActivityHotspotDetector detector;

    public ActivityDetailMultiCache(Cache<Long, String> activityDetailLocalCache,
                                    ActivityHotspotDetector detector) {
        this.localCache = activityDetailLocalCache;
        this.detector = detector;
    }

    /**
     * 读取活动详情 JSON。
     *
     * @param activityId 活动 id
     * @param redisLoader 回源函数，内部封装 L2 Redis（含互斥重建与空值缓存）
     * @return JSON 字符串，不存在时为 NOT_FOUND 标记
     */
    public String get(Long activityId, Function<Long, String> redisLoader) {
        if (!detector.isHot(activityId)) {
            return redisLoader.apply(activityId);
        }
        String hit = localCache.getIfPresent(activityId);
        if (hit != null) {
            detector.recordL1Hit();
            return hit;
        }
        detector.recordL1Miss();
        String value = redisLoader.apply(activityId);
        if (value != null && !RedisConstants.CACHE_NOT_FOUND_VALUE.equals(value)) {
            localCache.put(activityId, value);
        }
        return value;
    }

    /** 供阶段 3 失效通道调用：移除单个活动的 L1 缓存。 */
    public void invalidate(Long activityId) {
        localCache.invalidate(activityId);
    }
}
