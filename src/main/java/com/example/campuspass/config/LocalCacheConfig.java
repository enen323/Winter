package com.example.campuspass.config;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/** 活动详情 L1 本地缓存。参数由 campus-pass.hotspot 配置驱动。 */
@Configuration
public class LocalCacheConfig {

    @Bean
    public Cache<Long, String> activityDetailLocalCache(HotspotProperties properties) {
        return Caffeine.newBuilder()
                .initialCapacity(100)
                .maximumSize(properties.getLocalMaxSize())
                .expireAfterWrite(Duration.ofSeconds(properties.getLocalTtlSeconds()))
                .recordStats()
                .build();
    }
}
