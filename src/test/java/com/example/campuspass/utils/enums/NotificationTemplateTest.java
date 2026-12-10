package com.example.campuspass.utils.enums;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 通知文案模板：枚举与事件类型必须一一对应，渲染后不能残留占位符。
 */
class NotificationTemplateTest {

    private static final String ACTIVITY_NAME = "校园歌手大赛";

    @Test
    void rendersEveryEventTypeWithActivityName() {
        for (BizEventType eventType : BizEventType.values()) {
            NotificationTemplate template = NotificationTemplate.fromEventType(eventType.name());

            assertNotNull(template.getTitle());
            assertFalse(template.getTitle().isBlank());

            String content = String.format(template.getContentPattern(), ACTIVITY_NAME);
            assertTrue(content.contains(ACTIVITY_NAME), eventType + " 文案未包含活动名: " + content);
            assertFalse(content.contains("%s"), eventType + " 文案残留占位符: " + content);
        }
    }

    @Test
    void keepsTitleAndContentDistinctForEveryType() {
        for (NotificationTemplate template : NotificationTemplate.values()) {
            assertFalse(template.getContentPattern().equals(template.getTitle()));
        }
    }

    @Test
    void throwsOnUnknownEventType() {
        // 未知事件类型必须抛异常，让消息进 DLQ 而不是静默丢弃
        assertThrows(IllegalArgumentException.class, () -> NotificationTemplate.fromEventType("UNKNOWN_EVENT"));
    }

    @Test
    void rendersBlankActivityNameWhenActivityNameMissing() {
        String content = String.format(NotificationTemplate.REGISTRATION_SUCCESS.getContentPattern(), "");
        assertEquals("你已成功报名活动「」，可在「我的记录」中查看。", content);
    }
}
