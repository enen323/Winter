package com.example.campuspass.service.support;

import com.example.campuspass.utils.RedisConstants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** 发布活动详情 L1 缓存失效消息。广播失败只记日志，由 L1 TTL 兜底。 */
@Slf4j
@Component
public class CacheInvalidationPublisher {

    private final StringRedisTemplate stringRedisTemplate;

    public CacheInvalidationPublisher(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    /** 抽出 publish 单测可 stub。 */
    public void publish(Long activityId) {
        try {
            stringRedisTemplate.convertAndSend(
                    RedisConstants.ACTIVITY_CACHE_INVALIDATE_CHANNEL, String.valueOf(activityId));
        } catch (Exception e) {
            log.error("活动{}缓存失效广播失败，依赖 L1 TTL 收敛", activityId, e);
        }
    }
}
