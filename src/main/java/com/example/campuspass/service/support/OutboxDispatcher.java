package com.example.campuspass.service.support;

import com.example.campuspass.entity.EventFailed;
import com.example.campuspass.entity.EventOutbox;
import com.example.campuspass.service.IEventFailedService;
import com.example.campuspass.service.IEventOutboxService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * outbox 投递任务：把待投递的事件发到 RabbitMQ。
 *
 * <p>投递成功置 status=1 并写 published_at；失败按 2^n × 30s 递增退避，
 * 超过 5 次转 tb_event_failed。发送与状态更新不放在一个事务——发 MQ 成功但
 * 更新状态失败会导致重复投递，靠消费者幂等兜底（at-least-once 语义）。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxDispatcher {

    private static final int BATCH_SIZE = 100;
    private static final int MAX_RETRY = 5;
    private static final int RETRY_BASE_SECONDS = 30;

    private final IEventOutboxService eventOutboxService;
    private final IEventFailedService eventFailedService;
    private final RabbitTemplate rabbitTemplate;

    @Scheduled(fixedDelay = 1000)
    public void dispatch() {
        List<EventOutbox> pending = eventOutboxService.lambdaQuery()
                .eq(EventOutbox::getStatus, 0)
                .le(EventOutbox::getNextRetryTime, LocalDateTime.now())
                .orderByAsc(EventOutbox::getNextRetryTime)
                .last("LIMIT " + BATCH_SIZE)
                .list();
        if (pending.isEmpty()) {
            return;
        }

        for (EventOutbox record : pending) {
            try {
                rabbitTemplate.convertAndSend("campuspass.direct", record.getRoutingKey(), record.getMessageBody());
                eventOutboxService.lambdaUpdate()
                        .eq(EventOutbox::getOutboxId, record.getOutboxId())
                        .set(EventOutbox::getStatus, 1)
                        .set(EventOutbox::getPublishedAt, LocalDateTime.now())
                        .update();
            } catch (Exception e) {
                handleFailure(record, e);
            }
        }
    }

    private void handleFailure(EventOutbox record, Exception e) {
        int nextRetry = record.getRetryCount() + 1;
        if (nextRetry > MAX_RETRY) {
            saveFailedRecord(record, nextRetry, e);
            eventOutboxService.lambdaUpdate()
                    .eq(EventOutbox::getOutboxId, record.getOutboxId())
                    .set(EventOutbox::getStatus, 2)
                    .update();
            log.error("outbox记录{}投递重试耗尽，转失败表", record.getOutboxId(), e);
            return;
        }

        long delaySeconds = (1L << record.getRetryCount()) * RETRY_BASE_SECONDS;
        eventOutboxService.lambdaUpdate()
                .eq(EventOutbox::getOutboxId, record.getOutboxId())
                .set(EventOutbox::getRetryCount, nextRetry)
                .set(EventOutbox::getNextRetryTime, LocalDateTime.now().plusSeconds(delaySeconds))
                .update();
        log.warn("outbox记录{}投递失败，第{}次重试，{}秒后再次投递", record.getOutboxId(), nextRetry, delaySeconds, e);
    }

    private void saveFailedRecord(EventOutbox record, int retryCount, Exception e) {
        try {
            eventFailedService.save(new EventFailed()
                    .setEventId(record.getEventId())
                    .setEventType(record.getEventType())
                    .setRoutingKey(record.getRoutingKey())
                    .setMessageBody(record.getMessageBody())
                    .setFailReason("PUBLISH_RETRY_EXHAUSTED: " + e.getMessage())
                    .setFailSource("PUBLISH_RETRY_EXHAUSTED")
                    .setRetryCount(retryCount)
                    .setStatus(0));
        } catch (org.springframework.dao.DuplicateKeyException duplicate) {
            log.warn("失败记录 eventId={} 已存在，跳过", record.getEventId());
        }
    }
}
