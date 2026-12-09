package com.example.campuspass.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.example.campuspass.entity.EventOutbox;

/**
 * 事件 outbox。阶段 2 补事务内写入、投递、清理等接口。
 */
public interface IEventOutboxService extends IService<EventOutbox> {

}
