package com.example.campuspass.listener;

import cn.hutool.json.JSONUtil;
import com.example.campuspass.dto.BizEventDTO;
import com.example.campuspass.entity.Notification;
import com.example.campuspass.service.INotificationService;
import com.example.campuspass.utils.enums.BizEventType;
import com.example.campuspass.utils.enums.NotificationTemplate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.Argument;
import org.springframework.amqp.rabbit.annotation.Exchange;
import org.springframework.amqp.rabbit.annotation.Queue;
import org.springframework.amqp.rabbit.annotation.QueueBinding;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 站内通知消费者。
 *
 * <p>只把 DuplicateKeyException 当幂等成功；其他异常一律抛出，
 * 由容器 reject 后经 DLX 路由到业务死信队列，最终落 tb_event_failed。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationConsumer {

    private final INotificationService notificationService;

    @RabbitListener(bindings = @QueueBinding(
            value = @Queue(value = "campuspass.notification.q", arguments = {
                    @Argument(name = "x-dead-letter-exchange", value = "campuspass.business.dlx"),
                    @Argument(name = "x-dead-letter-routing-key", value = "notification.failed")}),
            exchange = @Exchange(value = "campuspass.direct"),
            key = BizEventType.NOTIFICATION_ROUTING_KEY))
    public void consume(String message) {
        BizEventDTO event = JSONUtil.toBean(message, BizEventDTO.class);
        if (event == null || event.getEventId() == null || event.getEventType() == null) {
            log.error("通知消息字段缺失: {}", message);
            throw new IllegalArgumentException("通知消息字段缺失");
        }

        NotificationTemplate template = NotificationTemplate.fromEventType(event.getEventType());
        String title = template.getTitle();
        String content = String.format(template.getContentPattern(), nullToEmpty(event.getActivityName()));

        List<Notification> rows = new ArrayList<>();
        if (event.getUserId() != null) {
            rows.add(buildRow(event, event.getUserId(), title, content));
        } else {
            // 活动取消是活动级事件，payload.userIds 展开为逐用户通知
            Object raw = event.getPayload() == null ? null : event.getPayload().get("userIds");
            for (Long userId : parseUserIds(raw)) {
                rows.add(buildRow(event, userId, title, content));
            }
        }
        if (rows.isEmpty()) {
            log.warn("通知事件 {} 无接收用户，跳过", event.getEventId());
            return;
        }

        try {
            notificationService.saveBatch(rows);
        } catch (DuplicateKeyException e) {
            log.warn("通知事件 {} 已消费，跳过重复落库", event.getEventId());
        }
    }

    private Notification buildRow(BizEventDTO event, Long userId, String title, String content) {
        return new Notification()
                .setUserId(userId)
                .setType(event.getEventType())
                .setTitle(title)
                .setContent(content)
                .setActivityId(event.getActivityId())
                .setBizKey(event.getEventId() + ":" + userId)
                .setIsRead(0);
    }

    @SuppressWarnings("unchecked")
    private List<Long> parseUserIds(Object raw) {
        if (raw instanceof List<?> list) {
            List<Long> ids = new ArrayList<>();
            for (Object item : list) {
                if (item instanceof Number number) {
                    ids.add(number.longValue());
                }
            }
            return ids;
        }
        return Collections.emptyList();
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
