package com.example.campuspass.service.support;

import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import com.baomidou.mybatisplus.extension.conditions.update.LambdaUpdateChainWrapper;
import com.example.campuspass.entity.EventFailed;
import com.example.campuspass.entity.EventOutbox;
import com.example.campuspass.service.IEventFailedService;
import com.example.campuspass.service.IEventOutboxService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

/**
 * outbox 投递任务：成功置已投递、失败按指数退避、6 次后转失败表。
 *
 * <p>查询/更新都是 MyBatis-Plus 链式调用，这里用 RETURNS_SELF 让链式方法返回自身，
 * 只对末端 list()/update() 做断言。</p>
 */
class OutboxDispatcherTest {

    private static final String EXCHANGE = "campuspass.direct";

    private IEventOutboxService eventOutboxService;

    private IEventFailedService eventFailedService;

    private RabbitTemplate rabbitTemplate;

    private LambdaQueryChainWrapper<EventOutbox> queryChain;

    private LambdaUpdateChainWrapper<EventOutbox> updateChain;

    private OutboxDispatcher dispatcher;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        eventOutboxService = mock(IEventOutboxService.class);
        eventFailedService = mock(IEventFailedService.class);
        rabbitTemplate = mock(RabbitTemplate.class);
        queryChain = mock(LambdaQueryChainWrapper.class, withSettings().defaultAnswer(
                invocation -> invocation.getMethod().getName().equals("list")
                        ? List.of()
                        : invocation.getMock()));
        updateChain = mock(LambdaUpdateChainWrapper.class, withSettings().defaultAnswer(
                invocation -> invocation.getMethod().getReturnType() == boolean.class
                        ? true
                        : invocation.getMock()));
        when(eventOutboxService.lambdaQuery()).thenReturn(queryChain);
        when(eventOutboxService.lambdaUpdate()).thenReturn(updateChain);
        dispatcher = new OutboxDispatcher(eventOutboxService, eventFailedService, rabbitTemplate);
    }

    private EventOutbox pendingWithRetryCount(int retryCount) {
        return new EventOutbox()
                .setOutboxId(9L)
                .setEventId("event-1")
                .setEventType("REGISTRATION_SUCCESS")
                .setRoutingKey("benefit.grant")
                .setMessageBody("{\"eventId\":\"event-1\"}")
                .setStatus(0)
                .setRetryCount(retryCount);
    }

    private void givenPending(EventOutbox... records) {
        when(queryChain.list()).thenReturn(List.of(records));
    }

    @Test
    void doesNothingWhenNoPendingRecord() {
        dispatcher.dispatch();

        verify(rabbitTemplate, never()).convertAndSend(anyString(), anyString(), anyString());
    }

    @Test
    void marksPublishedWhenSendSucceeds() {
        givenPending(pendingWithRetryCount(0));

        dispatcher.dispatch();

        verify(rabbitTemplate).convertAndSend(EXCHANGE, "benefit.grant", "{\"eventId\":\"event-1\"}");
        verify(updateChain).set(any(), eq(1));
        verify(updateChain).update();
        verify(eventFailedService, never()).save(any());
    }

    @Test
    void backsOffExponentiallyWhenSendFails() {
        givenPending(pendingWithRetryCount(2));
        org.mockito.Mockito.doThrow(new AmqpConnectException(new RuntimeException("broker down")))
                .when(rabbitTemplate).convertAndSend(anyString(), anyString(), anyString());

        dispatcher.dispatch();

        // retryCount 从 2 变 3，下次投递间隔 2^2 × 30 = 120 秒
        verify(updateChain).set(any(), eq(3));
        verify(updateChain).update();
        verify(eventFailedService, never()).save(any());
    }

    @Test
    void movesToFailedTableAfterRetryExhausted() {
        givenPending(pendingWithRetryCount(5));
        org.mockito.Mockito.doThrow(new AmqpConnectException(new RuntimeException("broker down")))
                .when(rabbitTemplate).convertAndSend(anyString(), anyString(), anyString());

        dispatcher.dispatch();

        ArgumentCaptor<EventFailed> captor = ArgumentCaptor.forClass(EventFailed.class);
        verify(eventFailedService).save(captor.capture());
        EventFailed failed = captor.getValue();
        assertEquals("event-1", failed.getEventId());
        assertEquals("benefit.grant", failed.getRoutingKey());
        assertEquals("PUBLISH_RETRY_EXHAUSTED", failed.getFailSource());
        assertEquals(6, failed.getRetryCount());
        assertEquals(0, failed.getStatus());
        // outbox 置状态 2，清理任务不会删它
        verify(updateChain).set(any(), eq(2));
        verify(updateChain).update();
    }

    @Test
    void ignoresDuplicateKeyWhenRecordingFailure() {
        givenPending(pendingWithRetryCount(5));
        org.mockito.Mockito.doThrow(new AmqpConnectException(new RuntimeException("broker down")))
                .when(rabbitTemplate).convertAndSend(anyString(), anyString(), anyString());
        when(eventFailedService.save(any())).thenThrow(
                new org.springframework.dao.DuplicateKeyException("uk_event_failed"));

        // 唯一键冲突说明该事件已记过失败，不应把投递任务打挂
        dispatcher.dispatch();

        verify(updateChain).set(any(), eq(2));
    }

    @Test
    void backoffSequenceMatchesContract() {
        assertEquals(30L, OutboxDispatcher.nextRetryDelaySeconds(0));
        assertEquals(60L, OutboxDispatcher.nextRetryDelaySeconds(1));
        assertEquals(120L, OutboxDispatcher.nextRetryDelaySeconds(2));
        assertEquals(240L, OutboxDispatcher.nextRetryDelaySeconds(3));
        assertEquals(480L, OutboxDispatcher.nextRetryDelaySeconds(4));

        assertFalse(OutboxDispatcher.isRetryExhausted(5));
        assertTrue(OutboxDispatcher.isRetryExhausted(6));
    }
}
