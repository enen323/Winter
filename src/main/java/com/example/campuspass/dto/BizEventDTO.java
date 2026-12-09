package com.example.campuspass.dto;

import com.example.campuspass.utils.enums.BizEventType;
import lombok.Data;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 通知/权益事件信封。自包含，消费者不回查主表。
 *
 * <p>outbox 中 message_body 存本对象的 JSON；两个 routingKey 各存一份相同信封，
 * 由消费者按 eventType 和自身职责决定动作。</p>
 */
@Data
public class BizEventDTO {

    private String eventId;

    private String eventType;

    private Long userId;

    private Long activityId;

    /** 冗余活动名，避免消费者查活动表 */
    private String activityName;

    /** 毫秒时间戳 */
    private Long occurredAt;

    private Map<String, Object> payload = new HashMap<>();

    public static BizEventDTO of(BizEventType type, Long userId, Long activityId, String activityName) {
        BizEventDTO event = new BizEventDTO();
        event.setEventId(UUID.randomUUID().toString());
        event.setEventType(type.name());
        event.setUserId(userId);
        event.setActivityId(activityId);
        event.setActivityName(activityName);
        event.setOccurredAt(System.currentTimeMillis());
        return event;
    }
}
