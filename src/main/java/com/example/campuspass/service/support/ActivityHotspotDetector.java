package com.example.campuspass.service.support;

import com.example.campuspass.config.HotspotProperties;
import com.example.campuspass.utils.RedisConstants;
import com.example.campuspass.utils.lua_execute.ExecuteHotspot;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

/**
 * 活动详情热点探测器。
 *
 * <p>埋点 {@link #record(Long)} 只做本地 ConcurrentHashMap 累加，不放任何 Redis 调用，
 * 保证读链路不受探测影响。定时 {@link #refresh()} 每 windowMs 一轮：先上报本实例计数到当前桶，
 * 再聚合最近 windowBuckets 个桶取 Top-N，并删除窗口外桶。热点判定走本地不可变白名单。</p>
 */
@Slf4j
@Component
public class ActivityHotspotDetector {

    private final ExecuteHotspot executeHotspot;
    private final HotspotProperties properties;

    private final ConcurrentHashMap<Long, LongAdder> localCounter = new ConcurrentHashMap<>();

    /** 当前热点白名单，整体替换、读无锁。 */
    private volatile Set<Long> hotActivityIds = Set.of();

    /** 最近一次榜单快照，供观测接口读取。 */
    private volatile List<HotspotEntry> topEntries = List.of();

    private final AtomicLong lastBucketId = new AtomicLong(-1L);
    private final AtomicLong lastReportPairs = new AtomicLong(0L);
    private final AtomicLong lastStaleRemoved = new AtomicLong(0L);
    private final AtomicLong refreshFailures = new AtomicLong(0L);

    private final AtomicLong l1Hits = new AtomicLong(0L);
    private final AtomicLong l1Misses = new AtomicLong(0L);

    public ActivityHotspotDetector(ExecuteHotspot executeHotspot, HotspotProperties properties) {
        this.executeHotspot = executeHotspot;
        this.properties = properties;
    }

    /** 读链路埋点：仅本地累加，无 Redis 调用。 */
    public void record(Long activityId) {
        if (activityId == null) {
            return;
        }
        localCounter.computeIfAbsent(activityId, ignored -> new LongAdder()).increment();
    }

    /** 热点判定：一次 HashSet 查找。探测器关闭时一律返回 false。 */
    public boolean isHot(Long activityId) {
        return properties.isEnabled() && activityId != null && hotActivityIds.contains(activityId);
    }

    public void recordL1Hit() {
        l1Hits.incrementAndGet();
    }

    public void recordL1Miss() {
        l1Misses.incrementAndGet();
    }

    /**
     * 定时刷新：上报 + 聚合 + 清理，串行在同一任务内。异常整体吞掉并计数，
     * 保留上一轮白名单，绝不影响业务读链路。
     */
    @Scheduled(fixedDelayString = "${campus-pass.hotspot.window-ms:10000}")
    public void refresh() {
        if (!properties.isEnabled()) {
            return;
        }
        try {
            long bucketId = currentBucketId();
            lastBucketId.set(bucketId);
            report(bucketId);
            aggregate(bucketId);
        } catch (Exception e) {
            refreshFailures.incrementAndGet();
            log.warn("热点探测刷新失败，保留上一轮白名单", e);
        }
    }

    /** 当前桶 id。抽出以便测试注入固定值。 */
    protected long currentBucketId() {
        return System.currentTimeMillis() / properties.getWindowMs();
    }

    /** 临时榜单 key 基名。抽出以便测试断言。 */
    protected String resultKey() {
        return RedisConstants.HOTSPOT_KEY;
    }

    private void report(long bucketId) {
        if (localCounter.isEmpty()) {
            lastReportPairs.set(0L);
            return;
        }
        List<String> pairs = new ArrayList<>();
        for (Map.Entry<Long, LongAdder> entry : localCounter.entrySet()) {
            pairs.add(String.valueOf(entry.getKey()));
            pairs.add(String.valueOf(entry.getValue().sum()));
        }
        String bucketKey = RedisConstants.HOTSPOT_BUCKET_KEY_PREFIX + bucketId;
        Long written = executeHotspot.report(bucketKey, properties.getBucketTtlSeconds(), pairs);
        if (written == null || written < 0L) {
            throw new IllegalStateException("热点上报脚本返回异常: " + written);
        }
        lastReportPairs.set(written);
        localCounter.clear();
    }

    private void aggregate(long bucketId) {
        int n = properties.getWindowBuckets();
        List<String> bucketKeys = new ArrayList<>(n);
        for (long id = bucketId - n + 1; id <= bucketId; id++) {
            bucketKeys.add(RedisConstants.HOTSPOT_BUCKET_KEY_PREFIX + id);
        }

        List<String> staleKeys = staleBucketKeys(bucketId);
        List<String> result = executeHotspot.aggregate(
                bucketKeys, resultKey(), properties.getTopN(), staleKeys);
        lastStaleRemoved.set(staleKeys.size());

        if (result != null && result.size() == 1 && "-1".equals(result.get(0))) {
            throw new IllegalStateException("热点聚合脚本参数非法");
        }

        Set<Long> ids = new LinkedHashSet<>();
        List<HotspotEntry> entries = new ArrayList<>();
        if (result != null) {
            for (int i = 0; i + 1 < result.size(); i += 2) {
                try {
                    long id = Long.parseLong(result.get(i));
                    double score = Double.parseDouble(result.get(i + 1));
                    ids.add(id);
                    entries.add(new HotspotEntry(id, score));
                } catch (NumberFormatException e) {
                    log.warn("热点榜单返回非法条目: {}, {}", result.get(i), result.get(i + 1));
                }
            }
        }
        hotActivityIds = Collections.unmodifiableSet(ids);
        topEntries = List.copyOf(entries);
    }

    /**
     * 窗口外桶 key 列表：bucketId < current - (windowBuckets - 1)。
     * 历史上限回溯 windowBuckets 个桶，足够覆盖定时任务暂停期间积累的桶。
     */
    protected List<String> staleBucketKeys(long bucketId) {
        List<String> stale = new ArrayList<>();
        long oldestInWindow = bucketId - properties.getWindowBuckets() + 1L;
        for (long id = oldestInWindow - properties.getWindowBuckets(); id < oldestInWindow; id++) {
            stale.add(RedisConstants.HOTSPOT_BUCKET_KEY_PREFIX + id);
        }
        return stale;
    }

    /** 观测快照：返回当前榜单、白名单大小与刷新统计。 */
    public HotspotSnapshot snapshot() {
        long hits = l1Hits.get();
        long misses = l1Misses.get();
        double hitRate = hits + misses == 0L ? 0.0 : (double) hits / (hits + misses);
        return new HotspotSnapshot(
                List.copyOf(topEntries),
                hotActivityIds.size(),
                lastBucketId.get(),
                lastReportPairs.get(),
                lastStaleRemoved.get(),
                refreshFailures.get(),
                properties.getWindowBuckets(),
                properties.getWindowMs(),
                properties.getTopN(),
                hits,
                misses,
                hitRate);
    }

    @Getter
    public static class HotspotEntry {
        private final Long activityId;
        private final Double score;

        public HotspotEntry(Long activityId, Double score) {
            this.activityId = activityId;
            this.score = score;
        }
    }

    @Getter
    public static class HotspotSnapshot {
        private final List<HotspotEntry> topEntries;
        private final int whiteListSize;
        private final long lastBucketId;
        private final long lastReportPairs;
        private final long lastStaleRemoved;
        private final long refreshFailures;
        private final int windowBuckets;
        private final long windowMs;
        private final int topN;
        private final long l1Hits;
        private final long l1Misses;
        private final double l1HitRate;

        public HotspotSnapshot(List<HotspotEntry> topEntries, int whiteListSize, long lastBucketId,
                               long lastReportPairs, long lastStaleRemoved, long refreshFailures,
                               int windowBuckets, long windowMs, int topN,
                               long l1Hits, long l1Misses, double l1HitRate) {
            this.topEntries = topEntries;
            this.whiteListSize = whiteListSize;
            this.lastBucketId = lastBucketId;
            this.lastReportPairs = lastReportPairs;
            this.lastStaleRemoved = lastStaleRemoved;
            this.refreshFailures = refreshFailures;
            this.windowBuckets = windowBuckets;
            this.windowMs = windowMs;
            this.topN = topN;
            this.l1Hits = l1Hits;
            this.l1Misses = l1Misses;
            this.l1HitRate = l1HitRate;
        }
    }
}
