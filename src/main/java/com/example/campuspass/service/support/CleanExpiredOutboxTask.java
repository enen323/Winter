package com.example.campuspass.service.support;

import com.example.campuspass.mapper.EventOutboxMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

/**
 * outbox 清理任务：只删除投递成功且超过保留期的记录。
 *
 * <p>分批删除避免长事务锁表；待投递(0)和重试耗尽(2)的记录不动——
 * 前者是待处理任务，后者是失败证据。保留期用于排查"消息发了但没消费"的问题。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CleanExpiredOutboxTask {

    private static final int BATCH_SIZE = 1000;
    private static final int RETAIN_DAYS = 7;

    private final EventOutboxMapper eventOutboxMapper;

    @Scheduled(fixedDelay = 1, timeUnit = TimeUnit.HOURS)
    public void clean() {
        LocalDateTime threshold = LocalDateTime.now().minusDays(RETAIN_DAYS);
        int total = 0;
        int deleted;
        do {
            deleted = eventOutboxMapper.deletePublishedBefore(threshold, BATCH_SIZE);
            total += deleted;
        } while (deleted == BATCH_SIZE);
        if (total > 0) {
            log.info("清理过期 outbox 记录 {} 条", total);
        }
    }
}
