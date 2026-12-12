package com.example.campuspass.utils.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 站内通知文案模板。占位符 %s 为活动名，由消费者用 String.format 填充。
 */
@AllArgsConstructor
@Getter
public enum NotificationTemplate {

    REGISTRATION_SUCCESS("报名成功", "你已成功报名活动「%s」，可在「我的记录」中查看。"),
    WAITLIST_JOINED("已加入候补", "活动「%s」名额已满，你已加入候补队列，有名额时会第一时间通知你。"),
    WAITLIST_PROMOTED("候补转正", "恭喜！你已从活动「%s」的候补队列转为正式报名。"),
    REGISTRATION_CANCELLED("报名已取消", "你已取消活动「%s」的报名。"),
    WAITLIST_CANCELLED("候补已取消", "你已取消活动「%s」的候补。"),
    ACTIVITY_CANCELLED("活动已取消", "你参与的活动「%s」已被取消，报名与候补已失效。");

    private final String title;

    private final String contentPattern;

    public static NotificationTemplate fromEventType(String eventType) {
        return NotificationTemplate.valueOf(eventType);
    }
}
