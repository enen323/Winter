package com.example.campuspass.utils.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 通知/权益事件类型。
 *
 * <p>消费者直接按本枚举的 name() 选择文案模板或权益动作，不再引入第二套子类型编码。
 * grantBenefit 决定该事件是否同时投递到 benefit.grant 队列。</p>
 */
@AllArgsConstructor
@Getter
public enum BizEventType {

    REGISTRATION_SUCCESS("报名成功", true),
    WAITLIST_JOINED("加入候补", false),
    WAITLIST_PROMOTED("候补转正", true),
    REGISTRATION_CANCELLED("取消报名", true),
    WAITLIST_CANCELLED("取消候补", false),
    ACTIVITY_CANCELLED("活动取消", true);

    private final String description;

    /** 是否需要发放/回收权益，false 只发站内信 */
    private final boolean grantBenefit;

    public static final String NOTIFICATION_ROUTING_KEY = "notification.push";
    public static final String BENEFIT_ROUTING_KEY = "benefit.grant";
}
