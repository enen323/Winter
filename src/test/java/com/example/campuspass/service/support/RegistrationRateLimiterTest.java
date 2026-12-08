package com.example.campuspass.service.support;

import com.example.campuspass.config.TokenBucketProperties;
import com.example.campuspass.exception.BusinessException;
import com.example.campuspass.utils.lua_execute.ExecuteTokenBucket;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RegistrationRateLimiterTest {

    private static final long ACTIVITY_ID = 46L;

    private static class StubExecuteTokenBucket extends ExecuteTokenBucket {
        private final Long result;
        private final RuntimeException exception;
        private int calls;
        private String key;
        private long capacity;
        private long refillPerSecond;
        private long nowMillis;

        private StubExecuteTokenBucket(Long result) {
            this.result = result;
            this.exception = null;
        }

        private StubExecuteTokenBucket(RuntimeException exception) {
            this.result = null;
            this.exception = exception;
        }

        @Override
        public Long execute(String key, long capacity, long refillPerSecond, long nowMillis) {
            calls++;
            this.key = key;
            this.capacity = capacity;
            this.refillPerSecond = refillPerSecond;
            this.nowMillis = nowMillis;
            if (exception != null) {
                throw exception;
            }
            return result;
        }
    }

    private TokenBucketProperties properties(boolean enabled) {
        TokenBucketProperties properties = new TokenBucketProperties();
        properties.setEnabled(enabled);
        properties.setCapacity(100L);
        properties.setRefillPerSecond(20L);
        return properties;
    }

    private BusinessException assertBusinessException(Runnable action, int expectedCode) {
        BusinessException exception = assertThrows(BusinessException.class, action::run);
        assertEquals(expectedCode, exception.getCode());
        return exception;
    }

    @Test
    void skipsRedisWhenDisabled() {
        StubExecuteTokenBucket stub = new StubExecuteTokenBucket(0L);
        RegistrationRateLimiter limiter = new RegistrationRateLimiter(stub, properties(false));

        assertDoesNotThrow(() -> limiter.requireToken(ACTIVITY_ID));
        assertEquals(0, stub.calls);
    }

    @Test
    void allowsRequestAndUsesActivityScopedKey() {
        StubExecuteTokenBucket stub = new StubExecuteTokenBucket(1L);
        RegistrationRateLimiter limiter = new RegistrationRateLimiter(stub, properties(true));

        assertDoesNotThrow(() -> limiter.requireToken(ACTIVITY_ID));
        assertEquals(1, stub.calls);
        assertEquals("registration:rate:activity:46", stub.key);
        assertEquals(100L, stub.capacity);
        assertEquals(20L, stub.refillPerSecond);
        assertTrue(stub.nowMillis > 0L);
    }

    @Test
    void rejectsRequestWhenBucketEmpty() {
        StubExecuteTokenBucket stub = new StubExecuteTokenBucket(0L);
        RegistrationRateLimiter limiter = new RegistrationRateLimiter(stub, properties(true));

        assertBusinessException(() -> limiter.requireToken(ACTIVITY_ID), 42900);
    }

    @Test
    void failsClosedOnAbnormalScriptResults() {
        for (Long abnormal : new Long[]{-1L, -2L, null}) {
            StubExecuteTokenBucket stub = new StubExecuteTokenBucket(abnormal);
            RegistrationRateLimiter limiter = new RegistrationRateLimiter(stub, properties(true));

            assertBusinessException(() -> limiter.requireToken(ACTIVITY_ID), 50000);
            assertEquals(1, stub.calls);
        }
    }

    @Test
    void failsClosedWhenRedisThrows() {
        StubExecuteTokenBucket stub = new StubExecuteTokenBucket(new IllegalStateException("redis down"));
        RegistrationRateLimiter limiter = new RegistrationRateLimiter(stub, properties(true));

        assertBusinessException(() -> limiter.requireToken(ACTIVITY_ID), 50000);
        assertEquals(1, stub.calls);
    }
}
