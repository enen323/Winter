package com.example.campuspass.service.support;

import cn.hutool.json.JSONUtil;
import com.example.campuspass.dto.BizEventDTO;
import com.example.campuspass.entity.Activity;
import com.example.campuspass.entity.EventOutbox;
import com.example.campuspass.entity.Registration;
import com.example.campuspass.mapper.EventOutboxMapper;
import com.example.campuspass.service.IActivityService;
import com.example.campuspass.service.IRegistrationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 阶段 3 存量权益事件补偿任务。
 *
 * <p>阶段 3 埋点后，benefit.grant 消息已投递到 RabbitMQ，但当时 BenefitConsumer 尚未实现，
 * direct 交换机丢弃了无队列绑定的消息。outbox 记录完整保留，本任务找出"已投递但无消费凭证"
 * 的事件，排除活动取消/报名失效后重新投递。发放幂等由 biz_key 保证，重复执行无副作用。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BenefitCompensationTask {

    private static final int BATCH_SIZE = 100;
    private static final int LOOKBACK_DAYS = 7;

    private final EventOutboxMapper eventOutboxMapper;
    private final IActivityService activityService;
    private final IRegistrationService registrationService;
    private final RabbitTemplate rabbitTemplate;

    @Scheduled(initialDelay = 30, fixedDelay = 1, timeUnit = TimeUnit.HOURS)
    public void compensate() {
        LocalDateTime since = LocalDateTime.now().minusDays(LOOKBACK_DAYS);
        List<EventOutbox> pending = eventOutboxMapper.findUnconsumedBenefits(since, BATCH_SIZE);
        if (pending.isEmpty()) {
            return;
        }

        int resent = 0;
        for (EventOutbox record : pending) {
            BizEventDTO event = JSONUtil.toBean(record.getMessageBody(), BizEventDTO.class);
            if (event == null || !shouldResend(event)) {
                continue;
            }
            try {
                rabbitTemplate.convertAndSend("campuspass.direct", "benefit.grant", record.getMessageBody());
                resent++;
            } catch (Exception e) {
                log.error("补偿重发权益事件 {} 失败", event.getEventId(), e);
            }
        }
        if (resent > 0) {
            log.info("阶段3存量权益事件补偿重发 {} 条", resent);
        }
    }

    /** 活动已取消或用户已无有效报名时，不再补发券 */
    private boolean shouldResend(BizEventDTO event) {
        if (event.getActivityId() == null || event.getUserId() == null) {
            return false;
        }
        Activity activity = activityService.getById(event.getActivityId());
        if (activity == null || activity.getStatus() == null || activity.getStatus() != 1) {
            return false;
        }
        Registration registration = registrationService.lambdaQuery()
                .eq(Registration::getActivityId, event.getActivityId())
                .eq(Registration::getUserId, event.getUserId())
                .eq(Registration::getStatus, 0)
                .one();
        return registration != null;
    }
}
