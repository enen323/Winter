package com.example.campuspass.service.support;

import cn.hutool.core.util.StrUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * 活动详情 L1 缓存失效订阅者。
 *
 * <p>写路径发布 activityId 到 {@code activity:cache:invalidate} 频道，所有实例（含发布方）
 * 收到后清除本实例 L1 中该活动的缓存。Pub/Sub 消息可能丢失，L1 的 20s TTL 是最终兜底。</p>
 */
@Slf4j
@Component
public class CacheInvalidationListener implements MessageListener {

    private final ActivityDetailMultiCache multiCache;

    public CacheInvalidationListener(ActivityDetailMultiCache multiCache) {
        this.multiCache = multiCache;
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        if (message == null || message.getBody() == null) {
            return;
        }
        String body = new String(message.getBody(), StandardCharsets.UTF_8);
        handle(body);
    }

    /** 处理频道消息体。抽出以便单测直接调用，无需构造 Redis Message。 */
    public void handle(String payload) {
        if (StrUtil.isBlank(payload) || !StrUtil.isNumeric(payload)) {
            log.warn("收到非法缓存失效消息，忽略: {}", payload);
            return;
        }
        try {
            Long activityId = Long.valueOf(payload);
            multiCache.invalidate(activityId);
            log.debug("L1 缓存失效: activityId={}", activityId);
        } catch (NumberFormatException e) {
            log.warn("缓存失效消息 activityId 溢出，忽略: {}", payload);
        }
    }
}
