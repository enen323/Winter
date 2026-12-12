package com.example.campuspass.service.support;

import com.example.campuspass.mapper.EventOutboxMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * outbox 清理任务：只删已投递且过期 7 天的记录，按 1000 条分批删到不满一批为止。
 */
class CleanExpiredOutboxTaskTest {

    private static final int BATCH = 1000;

    @Test
    void keepsDeletingInBatchesUntilPartialBatch() {
        EventOutboxMapper mapper = mock(EventOutboxMapper.class);
        // 前两批满 1000 说明可能还有，第三批只有 250，循环应在此结束
        when(mapper.deletePublishedBefore(any(), eq(BATCH))).thenReturn(BATCH, BATCH, 250);

        new CleanExpiredOutboxTask(mapper).clean();

        verify(mapper, times(3)).deletePublishedBefore(any(), eq(BATCH));
    }

    @Test
    void stopsWhenBatchIsEmpty() {
        EventOutboxMapper mapper = mock(EventOutboxMapper.class);
        when(mapper.deletePublishedBefore(any(), anyInt())).thenReturn(0);

        new CleanExpiredOutboxTask(mapper).clean();

        verify(mapper).deletePublishedBefore(any(), eq(BATCH));
    }

    @Test
    void usesSevenDayRetentionWindow() {
        EventOutboxMapper mapper = mock(EventOutboxMapper.class);
        when(mapper.deletePublishedBefore(any(), anyInt())).thenReturn(0);
        LocalDateTime before = LocalDateTime.now().minusDays(7);

        new CleanExpiredOutboxTask(mapper).clean();

        ArgumentCaptor<LocalDateTime> captor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(mapper).deletePublishedBefore(captor.capture(), eq(BATCH));
        LocalDateTime threshold = captor.getValue();
        assertTrue(threshold.isAfter(before.minusMinutes(1)) && threshold.isBefore(before.plusMinutes(1)),
                "清理阈值应为 now - 7 天，实际 " + threshold);
    }
}
