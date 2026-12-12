package com.example.campuspass.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.example.campuspass.dto.Result;
import com.example.campuspass.entity.EventFailed;
import com.example.campuspass.mapper.EventFailedMapper;
import com.example.campuspass.service.IEventFailedService;
import com.example.campuspass.vo.EventFailedVO;
import com.example.campuspass.vo.PageResultVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class EventFailedServiceImpl extends ServiceImpl<EventFailedMapper, EventFailed>
        implements IEventFailedService {

    private static final int PAGE_SIZE = 10;

    private final RabbitTemplate rabbitTemplate;

    @Override
    public Result<PageResultVO<EventFailedVO>> pageFailedEvents(Integer pages) {
        ActivityServiceImpl.checkIfAdmin();
        if (pages == null || pages < 1) {
            pages = 1;
        }
        Page<EventFailed> result = lambdaQuery()
                .orderByDesc(EventFailed::getCreateTime)
                .page(new Page<>(pages, PAGE_SIZE));
        PageResultVO<EventFailedVO> vo = new PageResultVO<>(
                result.getTotal(), result.getCurrent(), result.getSize(), result.getPages(),
                result.getRecords().stream().map(e -> BeanUtil.copyProperties(e, EventFailedVO.class)).toList());
        return Result.ok(vo);
    }

    @Override
    public boolean replayOne(Long failedId) {
        ActivityServiceImpl.checkIfAdmin();
        if (failedId == null) {
            return false;
        }
        EventFailed record = getById(failedId);
        if (record == null) {
            return false;
        }
        return doReplay(record);
    }

    @Override
    public int replayAllPending() {
        ActivityServiceImpl.checkIfAdmin();
        List<EventFailed> pending = lambdaQuery()
                .eq(EventFailed::getStatus, 0)
                .list();
        int success = 0;
        for (EventFailed record : pending) {
            if (doReplay(record)) {
                success++;
            }
        }
        return success;
    }

    /** 按 routing_key 重发原始消息体；成功置 status=1 并写 replay_time */
    private boolean doReplay(EventFailed record) {
        if (record.getRoutingKey() == null || record.getMessageBody() == null) {
            log.error("失败事件 {} 缺少 routingKey 或消息体，无法重放", record.getFailedId());
            return false;
        }
        try {
            rabbitTemplate.convertAndSend("campuspass.direct", record.getRoutingKey(), record.getMessageBody());
            lambdaUpdate()
                    .eq(EventFailed::getFailedId, record.getFailedId())
                    .set(EventFailed::getStatus, 1)
                    .set(EventFailed::getReplayTime, LocalDateTime.now())
                    .update();
            return true;
        } catch (Exception e) {
            log.error("失败事件 {} 重放发送异常", record.getFailedId(), e);
            return false;
        }
    }
}
