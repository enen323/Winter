package com.example.campuspass.config;

import jakarta.validation.constraints.Min;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

@Data
@Validated
@Component
@ConfigurationProperties(prefix = "campus-pass.rate-limit.registration")
public class TokenBucketProperties {
    @Min(1)
    private long capacity = 100L;

    @Min(1)
    private long refillPerSecond = 20L;

    private boolean enabled = true;
}
