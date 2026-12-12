package com.example.campuspass.listener;

import cn.hutool.json.JSONUtil;
import com.example.campuspass.dto.BizEventDTO;
import com.example.campuspass.entity.Notification;
import com.example.campuspass.service.INotificationService;
import com.example.campuspass.utils.enums.BizEventType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 站内信消费者：落库字段、活动取消的逐用户展开、幂等与异常传播。
 */
class NotificationConsumerTest {

    private INotificationService notificationService;

    private NotificationConsumer consumer;

    @BeforeEach
    void setUp() {
        notificationService = mock(INotificationService.class);
        consumer = new NotificationConsumer(notificationService);
    }

    @SuppressWarnings("unchecked")
    private List<Notification> captureSavedRows() {
        ArgumentCaptor<Collection<Notification>> captor = ArgumentCaptor.forClass(Collection.class);
        verify(notificationService).saveBatch(captor.capture());
        return List.copyOf(captor.getValue());
    }

    private BizEventDTO singleUserEvent(BizEventType type) {
        BizEventDTO event = BizEventDTO.of(type, 1001L, 46L, "校园歌手大赛");
        return event;
    }

    @Test
    void savesOneNotificationWithEventDerivedFields() {
        BizEventDTO event = singleUserEvent(BizEventType.WAITLIST_JOINED);

        consumer.consume(JSONUtil.toJsonStr(event));

        List<Notification> rows = captureSavedRows();
        assertEquals(1, rows.size());
        Notification row = rows.get(0);
        assertEquals(1001L, row.getUserId());
        assertEquals("WAITLIST_JOINED", row.getType());
        assertEquals(event.getEventId() + ":1001", row.getBizKey());
        assertEquals(46L, row.getActivityId());
        assertEquals(0, row.getIsRead());
        assertEquals("已加入候补", row.getTitle());
        assertTrue(row.getContent().contains("校园歌手大赛"));
    }

    @Test
    void expandsActivityLevelEventToEveryUserId() {
        BizEventDTO event = BizEventDTO.of(BizEventType.ACTIVITY_CANCELLED, null, 46L, "校园歌手大赛");
        event.setPayload(Map.of("userIds", List.of(1, 2, 3)));

        consumer.consume(JSONUtil.toJsonStr(event));

        List<Notification> rows = captureSavedRows();
        assertEquals(3, rows.size());
        assertEquals(List.of(1L, 2L, 3L), rows.stream().map(Notification::getUserId).toList());
        // bizKey 带 userId，避免一个活动级事件被 uk_notification_biz 判为重复
        assertEquals(3, rows.stream().map(Notification::getBizKey).distinct().count());
    }

    @Test
    void treatsDuplicateKeyAsConsumed() {
        // 重复投递时唯一键冲突视为幂等成功，不能抛异常导致无限进 DLQ
        when(notificationService.saveBatch(anyCollection()))
                .thenThrow(new DuplicateKeyException("uk_notification_biz"));

        BizEventDTO event = singleUserEvent(BizEventType.REGISTRATION_SUCCESS);

        assertDoesNotThrow(() -> consumer.consume(JSONUtil.toJsonStr(event)));
    }

    @Test
    void propagatesUnexpectedFailureSoMessageGoesToDlq() {
        when(notificationService.saveBatch(anyCollection()))
                .thenThrow(new IllegalStateException("db down"));

        BizEventDTO event = singleUserEvent(BizEventType.REGISTRATION_SUCCESS);

        assertThrows(IllegalStateException.class, () -> consumer.consume(JSONUtil.toJsonStr(event)));
    }

    @Test
    void rejectsMessageWithoutEventId() {
        BizEventDTO event = singleUserEvent(BizEventType.REGISTRATION_SUCCESS);
        event.setEventId(null);

        assertThrows(IllegalArgumentException.class, () -> consumer.consume(JSONUtil.toJsonStr(event)));
        verify(notificationService, never()).saveBatch(anyCollection());
    }

    @Test
    void skipsWhenNoReceiverResolved() {
        BizEventDTO event = BizEventDTO.of(BizEventType.ACTIVITY_CANCELLED, null, 46L, "校园歌手大赛");
        event.setPayload(Map.of());

        assertDoesNotThrow(() -> consumer.consume(JSONUtil.toJsonStr(event)));
        verify(notificationService, never()).saveBatch(anyCollection());
    }
}
