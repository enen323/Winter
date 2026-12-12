package com.example.campuspass.utils.lua_execute;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class ExecuteTokenBucket {
    private static final DefaultRedisScript<Long> TOKEN_BUCKET_SCRIPT;

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    static {
        TOKEN_BUCKET_SCRIPT = new DefaultRedisScript<>();
        TOKEN_BUCKET_SCRIPT.setLocation(new ClassPathResource("lua/token_bucket.lua"));
        TOKEN_BUCKET_SCRIPT.setResultType(Long.class);
    }

    public Long execute(String key, long capacity, long refillPerSecond, long nowMillis) {
        return stringRedisTemplate.execute(TOKEN_BUCKET_SCRIPT, List.of(key),
                String.valueOf(capacity), String.valueOf(refillPerSecond),
                String.valueOf(nowMillis), "1");
    }
}
