package com.example.campuspass.listener;

import cn.hutool.json.JSONUtil;
import com.example.campuspass.dto.BizEventDTO;
import com.example.campuspass.service.IBenefitService;
import com.example.campuspass.utils.enums.BizEventType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 权益消费者：事件类型到发券/回收动作的分发。
 *
 * <p>发券本身的幂等（先查 + uk_benefit_biz）在集成验收里核对，这里只守分发契约。</p>
 */
class BenefitConsumerTest {

    private IBenefitService benefitService;

    private BenefitConsumer consumer;

    private BizEventDTO event(BizEventType type) {
        return BizEventDTO.of(type, 1001L, 46L, "校园歌手大赛");
    }

    @BeforeEach
    void setUp() {
        benefitService = mock(IBenefitService.class);
        consumer = new BenefitConsumer(benefitService);
    }

    @Test
    void grantsOnRegistrationSuccess() {
        BizEventDTO event = event(BizEventType.REGISTRATION_SUCCESS);

        consumer.consume(JSONUtil.toJsonStr(event));

        verify(benefitService).grant(event);
    }

    @Test
    void grantsOnWaitlistPromoted() {
        BizEventDTO event = event(BizEventType.WAITLIST_PROMOTED);

        consumer.consume(JSONUtil.toJsonStr(event));

        verify(benefitService).grant(event);
    }

    @Test
    void revokesByUserAndActivityOnCancellation() {
        BizEventDTO event = event(BizEventType.REGISTRATION_CANCELLED);

        consumer.consume(JSONUtil.toJsonStr(event));

        verify(benefitService).revoke(1001L, 46L);
        verify(benefitService, never()).grant(any());
    }

    @Test
    void revokesWholeActivityOnActivityCancelled() {
        BizEventDTO event = BizEventDTO.of(BizEventType.ACTIVITY_CANCELLED, null, 46L, "校园歌手大赛");

        consumer.consume(JSONUtil.toJsonStr(event));

        verify(benefitService).revokeByActivity(46L);
    }

    @Test
    void ignoresEventTypesWithoutBenefitAction() {
        // 加入候补/取消候补不该发放权益，否则会出现"没名额却拿到入场码"
        for (BizEventType type : new BizEventType[]{BizEventType.WAITLIST_JOINED, BizEventType.WAITLIST_CANCELLED}) {
            consumer.consume(JSONUtil.toJsonStr(event(type)));
        }

        verifyNoInteractions(benefitService);
    }

    @Test
    void rejectsMessageWithoutEventType() {
        BizEventDTO event = event(BizEventType.REGISTRATION_SUCCESS);
        event.setEventType(null);

        assertThrows(IllegalArgumentException.class, () -> consumer.consume(JSONUtil.toJsonStr(event)));
        verifyNoInteractions(benefitService);
    }
}
