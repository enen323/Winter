package com.example.campuspass.listener;

import cn.hutool.json.JSONUtil;
import com.example.campuspass.dto.BizEventDTO;
import com.example.campuspass.service.IBenefitService;
import com.example.campuspass.utils.enums.BizEventType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.Argument;
import org.springframework.amqp.rabbit.annotation.Exchange;
import org.springframework.amqp.rabbit.annotation.Queue;
import org.springframework.amqp.rabbit.annotation.QueueBinding;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * 权益消费者：发放入场码、回收入场码。
 *
 * <p>幂等由 benefitService 内部处理（先查 + 唯一键）。任何未捕获异常都会
 * 经 DLX 进入业务死信队列，最终落 tb_event_failed。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BenefitConsumer {

    private final IBenefitService benefitService;

    @RabbitListener(bindings = @QueueBinding(
            value = @Queue(value = "campuspass.benefit.q", arguments = {
                    @Argument(name = "x-dead-letter-exchange", value = "campuspass.business.dlx"),
                    @Argument(name = "x-dead-letter-routing-key", value = "benefit.failed")}),
            exchange = @Exchange(value = "campuspass.direct"),
            key = BizEventType.BENEFIT_ROUTING_KEY))
    public void consume(String message) {
        BizEventDTO event = JSONUtil.toBean(message, BizEventDTO.class);
        if (event == null || event.getEventId() == null || event.getEventType() == null) {
            log.error("权益消息字段缺失: {}", message);
            throw new IllegalArgumentException("权益消息字段缺失");
        }

        BizEventType type = BizEventType.valueOf(event.getEventType());
        switch (type) {
            case REGISTRATION_SUCCESS, WAITLIST_PROMOTED -> benefitService.grant(event);
            case REGISTRATION_CANCELLED -> benefitService.revoke(event.getUserId(), event.getActivityId());
            case ACTIVITY_CANCELLED -> benefitService.revokeByActivity(event.getActivityId());
            default -> log.warn("权益消费者收到无需处理的事件类型: {}", event.getEventType());
        }
    }
}
