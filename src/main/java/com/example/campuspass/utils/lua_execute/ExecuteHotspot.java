package com.example.campuspass.utils.lua_execute;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 热点探测的两个 Lua 脚本执行器：
 * - hotspot_report.lua：按桶累加本轮计数并设置兜底 TTL；
 * - hotspot_aggregate.lua：聚合最近 N 个桶取 Top-N，并清理窗口外桶。
 */
@Component
public class ExecuteHotspot {

    private static final DefaultRedisScript<Long> REPORT_SCRIPT;
    private static final DefaultRedisScript<List> AGGREGATE_SCRIPT;

    static {
        REPORT_SCRIPT = new DefaultRedisScript<>();
        REPORT_SCRIPT.setLocation(new ClassPathResource("lua/hotspot_report.lua"));
        REPORT_SCRIPT.setResultType(Long.class);

        AGGREGATE_SCRIPT = new DefaultRedisScript<>();
        AGGREGATE_SCRIPT.setLocation(new ClassPathResource("lua/hotspot_aggregate.lua"));
        AGGREGATE_SCRIPT.setResultType(List.class);
    }

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 把本轮本地计数累加到指定桶。
     *
     * @param bucketKey      当前桶 key
     * @param ttlSeconds     桶兜底 TTL
     * @param activityCounts 成对的 (activityId, count)
     * @return 写入的 pair 数
     */
    public Long report(String bucketKey, long ttlSeconds, List<String> activityCounts) {
        List<String> args = new ArrayList<>();
        args.add(String.valueOf(ttlSeconds));
        args.addAll(activityCounts);
        return stringRedisTemplate.execute(REPORT_SCRIPT, List.of(bucketKey), args.toArray(new String[0]));
    }

    /**
     * 聚合最近 windowBuckets 个桶，返回 Top-N，并删除窗口外桶与临时榜单 key。
     *
     * @param bucketKeys  最近 windowBuckets 个桶 key（顺序：从旧到新）
     * @param resultKey   临时榜单 key
     * @param topN        榜单长度
     * @param staleKeys   窗口外待删除的桶 key
     * @return (activityId, score) 交替数组，参数非法返回单元素 [-1]
     */
    @SuppressWarnings("unchecked")
    public List<String> aggregate(List<String> bucketKeys, String resultKey, int topN, List<String> staleKeys) {
        List<String> keys = new ArrayList<>(bucketKeys);
        keys.add(resultKey);
        List<String> args = new ArrayList<>();
        args.add(String.valueOf(topN));
        args.addAll(staleKeys);
        List<String> result = (List<String>) stringRedisTemplate.execute(
                AGGREGATE_SCRIPT, keys, args.toArray(new String[0]));
        return result == null ? List.of() : result;
    }
}
