package com.example.campuspass.service.support;

import com.example.campuspass.utils.RedisConstants;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.junit.jupiter.api.Assertions.*;

class CacheInvalidationPublisherTest {

    private static class StubRedisTemplate extends StringRedisTemplate {
        private String channel;
        private Object message;
        private RuntimeException exception;
        private int calls;

        private StubRedisTemplate() {
        }

        private StubRedisTemplate(RuntimeException exception) {
            this.exception = exception;
        }

        @Override
        public Long convertAndSend(String channel, Object message) {
            calls++;
            this.channel = channel;
            this.message = message;
            if (exception != null) {
                throw exception;
            }
            return 1L;
        }
    }

    @Test
    void publishesActivityIdToInvalidateChannel() {
        StubRedisTemplate stub = new StubRedisTemplate();
        CacheInvalidationPublisher publisher = new CacheInvalidationPublisher(stub);

        publisher.publish(46L);

        assertEquals(1, stub.calls);
        assertEquals(RedisConstants.ACTIVITY_CACHE_INVALIDATE_CHANNEL, stub.channel);
        assertEquals("46", stub.message);
    }

    @Test
    void redisFailureIsSwallowed() {
        StubRedisTemplate stub = new StubRedisTemplate(new IllegalStateException("redis down"));
        CacheInvalidationPublisher publisher = new CacheInvalidationPublisher(stub);

        assertDoesNotThrow(() -> publisher.publish(46L));
        assertEquals(1, stub.calls);
    }
}
