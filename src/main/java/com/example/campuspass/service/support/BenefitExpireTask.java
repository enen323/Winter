package com.example.campuspass.service.support;

import com.example.campuspass.service.IBenefitService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * 活动结束后券过期任务。
 *
 * <p>活动 endTime 过了之后，入场码不再具备入场效力，批量把有效券置为 status=2。
 * 不做通知——活动结束是自然流转，无需提醒用户。与券回收（status=1）区分：
 * 回收是用户取消/活动取消导致，过期是活动正常结束导致。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BenefitExpireTask {

    private final IBenefitService benefitService;

    @Scheduled(fixedDelay = 1, timeUnit = TimeUnit.HOURS)
    public void expire() {
        int count = benefitService.expireByEndedActivities();
        if (count > 0) {
            log.info("活动结束券过期处理 {} 条", count);
        }
    }
}
