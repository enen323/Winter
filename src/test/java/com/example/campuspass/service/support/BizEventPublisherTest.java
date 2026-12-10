package com.example.campuspass.service.support;

import cn.hutool.json.JSONUtil;
import com.example.campuspass.dto.BizEventDTO;
import com.example.campuspass.entity.EventOutbox;
import com.example.campuspass.service.IEventOutboxService;
import com.example.campuspass.utils.enums.BizEventType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * 事件发布器：一个业务动作写几条 outbox、共享 eventId、信封内容与重试初始状态。
 */
class BizEventPublisherTest {

    private IEventOutboxService eventOutboxService;

    private BizEventPublisher publisher;

    @BeforeEach
    void setUp() {
        eventOutboxService = mock(IEventOutboxService.class);
        publisher = new BizEventPublisher(eventOutboxService);
    }

    @SuppressWarnings("unchecked")
    private List<EventOutbox> captureOutboxRows() {
        ArgumentCaptor<Collection<EventOutbox>> captor = ArgumentCaptor.forClass(Collection.class);
        verify(eventOutboxService).saveBatch(captor.capture());
        return List.copyOf(captor.getValue());
    }

    @Test
    void writesTwoOutboxRowsForBenefitEvent() {
        BizEventDTO event = BizEventDTO.of(BizEventType.REGISTRATION_SUCCESS, 1001L, 46L, "校园歌手大赛");

        publisher.publishInTx(event);

        List<EventOutbox> rows = captureOutboxRows();
        assertEquals(2, rows.size());
        assertEquals(List.of(BizEventType.NOTIFICATION_ROUTING_KEY, BizEventType.BENEFIT_ROUTING_KEY),
                rows.stream().map(EventOutbox::getRoutingKey).toList());
        // 同一个业务动作的两条记录共享 eventId，但各自独立投递与追踪
        assertEquals(1, rows.stream().map(EventOutbox::getEventId).distinct().count());
        assertEquals(event.getEventId(), rows.get(0).getEventId());
        for (EventOutbox row : rows) {
            assertEquals("REGISTRATION_SUCCESS", row.getEventType());
            assertEquals(0, row.getStatus());
            assertEquals(0, row.getRetryCount());
            assertNotNull(row.getNextRetryTime());
            assertFalse(row.getNextRetryTime().isAfter(LocalDateTime.now()));
            assertNull(row.getPublishedAt());
            BizEventDTO decoded = JSONUtil.toBean(row.getMessageBody(), BizEventDTO.class);
            assertEquals(event.getEventId(), decoded.getEventId());
            assertEquals(1001L, decoded.getUserId());
            assertEquals(46L, decoded.getActivityId());
        }
    }

    @Test
    void writesSingleOutboxRowWhenBenefitNotGranted() {
        BizEventDTO event = BizEventDTO.of(BizEventType.WAITLIST_JOINED, 1001L, 46L, "校园歌手大赛");

        publisher.publishInTx(event);

        List<EventOutbox> rows = captureOutboxRows();
        assertEquals(1, rows.size());
        assertEquals(BizEventType.NOTIFICATION_ROUTING_KEY, rows.get(0).getRoutingKey());
    }

    @Test
    void keepsPayloadInEnvelopeForConsumerRendering() {
        BizEventDTO event = BizEventDTO.of(BizEventType.ACTIVITY_CANCELLED, null, 46L, "校园歌手大赛");
        event.setPayload(Map.of("userIds", List.of(1, 2, 3)));

        publisher.publishInTx(event);

        String body = captureOutboxRows().get(0).getMessageBody();
        BizEventDTO decoded = JSONUtil.toBean(body, BizEventDTO.class);
        assertEquals(3, ((List<?>) decoded.getPayload().get("userIds")).size());
    }

    @Test
    void returnsGeneratedOutboxIds() {
        BizEventDTO event = BizEventDTO.of(BizEventType.WAITLIST_CANCELLED, 1001L, 46L, "校园歌手大赛");

        List<Long> ids = publisher.publishInTx(event);

        // 主键由数据库自增，单测环境下 saveBatch 是 mock，返回列表长度即可保证调用契约
        assertEquals(1, ids.size());
        verify(eventOutboxService).saveBatch(anyCollection());
    }
}
