package com.example.campuspass.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.example.campuspass.entity.EventFailed;

/**
 * 失败事件记录与重放。阶段 2 补落库、重放等接口。
 */
public interface IEventFailedService extends IService<EventFailed> {

}
