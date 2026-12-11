package com.example.campuspass.config;

import jakarta.validation.constraints.Min;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

@Data
@Validated
@Component
@ConfigurationProperties(prefix = "campus-pass.hotspot")
public class HotspotProperties {

    private boolean enabled = true;

    @Min(1000)
    private long windowMs = 10000L;

    @Min(2)
    private int windowBuckets = 6;

    @Min(1)
    private long bucketTtlSeconds = 300L;

    @Min(1)
    private int topN = 50;

    @Min(1)
    private long localMaxSize = 500L;

    @Min(1)
    private long localTtlSeconds = 20L;
}
