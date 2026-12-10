package com.example.campuspass.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.example.campuspass.dto.Result;
import com.example.campuspass.entity.EventFailed;
import com.example.campuspass.vo.EventFailedVO;
import com.example.campuspass.vo.PageResultVO;

/**
 * 失败事件记录与重放。
 */
public interface IEventFailedService extends IService<EventFailed> {

    Result<PageResultVO<EventFailedVO>> pageFailedEvents(Integer pages);

    /**
     * 重放单条失败事件。成功返回 true，发送失败返回 false。
     */
    boolean replayOne(Long failedId);

    /**
     * 批量重放待重放(status=0)的事件，返回成功条数。
     */
    int replayAllPending();
}
