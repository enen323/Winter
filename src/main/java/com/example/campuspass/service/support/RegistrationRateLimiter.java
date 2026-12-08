package com.example.campuspass.service.support;

import com.example.campuspass.config.TokenBucketProperties;
import com.example.campuspass.exception.ErrorCode;
import com.example.campuspass.utils.RedisConstants;
import com.example.campuspass.utils.lua_execute.ExecuteTokenBucket;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import static com.example.campuspass.exception.BusinessException.error;

@Slf4j
@Component
public class RegistrationRateLimiter {
    private final ExecuteTokenBucket executeTokenBucket;
    private final TokenBucketProperties properties;

    public RegistrationRateLimiter(ExecuteTokenBucket executeTokenBucket, TokenBucketProperties properties) {
        this.executeTokenBucket = executeTokenBucket;
        this.properties = properties;
    }

    public void requireToken(Long activityId) {
        if (!properties.isEnabled()) {
            return;
        }

        String key = RedisConstants.REGISTRATION_RATE_LIMIT_KEY_PREFIX + activityId;
        Long result;
        try {
            result = executeTokenBucket.execute(key, properties.getCapacity(),
                    properties.getRefillPerSecond(), System.currentTimeMillis());
        } catch (Exception e) {
            log.error("令牌桶执行异常, key={}", key, e);
            error(ErrorCode.INTERNAL_ERROR, "服务器异常");
            return;
        }

        if (result == null || result == -1L || result == -2L) {
            log.error("令牌桶返回异常, key={}, result={}", key, result);
            error(ErrorCode.INTERNAL_ERROR, "服务器异常");
            return;
        }
        if (result == 0L) {
            log.warn("报名被限流, activityId={}, capacity={}, refill={}",
                    activityId, properties.getCapacity(), properties.getRefillPerSecond());
            error(ErrorCode.TOO_MANY_REQUESTS, "报名请求过于频繁，请稍后重试");
        }
    }
}
