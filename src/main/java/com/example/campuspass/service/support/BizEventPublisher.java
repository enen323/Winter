package com.example.campuspass.service.support;

import cn.hutool.json.JSONUtil;
import com.example.campuspass.dto.BizEventDTO;
import com.example.campuspass.entity.EventOutbox;
import com.example.campuspass.service.IEventOutboxService;
import com.example.campuspass.utils.enums.BizEventType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 事件发布器：把事件信封写入 outbox 表，与业务数据在同一个数据库事务中提交。
 *
 * <p>MANDATORY 强制调用方必须已经开启事务——否则 outbox 记录会独立提交，
 * 破坏"业务数据与事件凭证同生共死"的原子性。调用方在事务外调用会直接抛异常。</p>
 */
@Component
@RequiredArgsConstructor
public class BizEventPublisher {

    private final IEventOutboxService eventOutboxService;

    @Transactional(propagation = Propagation.MANDATORY)
    public List<Long> publishInTx(BizEventDTO event) {
        BizEventType type = BizEventType.valueOf(event.getEventType());
        List<String> routingKeys = new ArrayList<>();
        routingKeys.add(BizEventType.NOTIFICATION_ROUTING_KEY);
        if (type.isGrantBenefit()) {
            routingKeys.add(BizEventType.BENEFIT_ROUTING_KEY);
        }

        String body = JSONUtil.toJsonStr(event);
        LocalDateTime now = LocalDateTime.now();
        List<EventOutbox> records = new ArrayList<>(routingKeys.size());
        for (String routingKey : routingKeys) {
            records.add(new EventOutbox()
                    .setEventId(event.getEventId())
                    .setEventType(event.getEventType())
                    .setRoutingKey(routingKey)
                    .setMessageBody(body)
                    .setStatus(0)
                    .setNextRetryTime(now)
                    .setRetryCount(0));
        }
        eventOutboxService.saveBatch(records);

        List<Long> ids = new ArrayList<>(records.size());
        for (EventOutbox record : records) {
            ids.add(record.getOutboxId());
        }
        return ids;
    }
}
