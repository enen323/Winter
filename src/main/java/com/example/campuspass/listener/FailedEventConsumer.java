package com.example.campuspass.listener;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.example.campuspass.dto.BizEventDTO;
import com.example.campuspass.entity.EventFailed;
import com.example.campuspass.service.IEventFailedService;
import com.example.campuspass.utils.enums.BizEventType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.annotation.Exchange;
import org.springframework.amqp.rabbit.annotation.Queue;
import org.springframework.amqp.rabbit.annotation.QueueBinding;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

/**
 * 业务死信消费者：通知/权益队列消费失败后经 DLX 路由到此，落 tb_event_failed 等待重放。
 *
 * <p>与报名链路的 RegistrationDeadLetterConsumer 完全隔离——那条走的是缓存/库存补偿，
 * 这条只记录失败事件供人工或管理端重放，不做业务补偿。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FailedEventConsumer {

    private final IEventFailedService eventFailedService;

    @RabbitListener(bindings = @QueueBinding(
            value = @Queue(value = "campuspass.business.dlq"),
            exchange = @Exchange(value = "campuspass.business.dlx"),
            key = {"notification.failed", "benefit.failed"}))
    public void consume(Message amqpMessage) {
        String body = new String(amqpMessage.getBody(), java.nio.charset.StandardCharsets.UTF_8);
        if (StrUtil.isBlank(body)) {
            log.error("业务死信消息为空");
            return;
        }
        BizEventDTO event;
        try {
            event = JSONUtil.toBean(body, BizEventDTO.class);
        } catch (Exception e) {
            log.error("业务死信消息解析失败: {}", body, e);
            return;
        }
        if (event == null || StrUtil.isBlank(event.getEventId())) {
            log.error("业务死信缺少 eventId: {}", body);
            return;
        }

        // 从 AMQP 的 routing key 还原原业务 routingKey：notification.failed -> notification.push
        MessageProperties props = amqpMessage.getMessageProperties();
        String receivedKey = props == null ? null : props.getReceivedRoutingKey();
        String routingKey = "notification.failed".equals(receivedKey)
                ? BizEventType.NOTIFICATION_ROUTING_KEY
                : BizEventType.BENEFIT_ROUTING_KEY;

        try {
            eventFailedService.save(new EventFailed()
                    .setEventId(event.getEventId())
                    .setEventType(event.getEventType())
                    .setRoutingKey(routingKey)
                    .setMessageBody(body)
                    .setFailReason("CONSUMER_DLQ")
                    .setFailSource("CONSUMER_DLQ")
                    .setRetryCount(0)
                    .setStatus(0));
        } catch (DuplicateKeyException e) {
            log.warn("业务死信 eventId={} 已记录，跳过重复落库", event.getEventId());
        }
    }
}
