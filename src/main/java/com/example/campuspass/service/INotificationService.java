package com.example.campuspass.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.example.campuspass.dto.Result;
import com.example.campuspass.entity.Notification;
import com.example.campuspass.vo.NotificationVO;
import com.example.campuspass.vo.PageResultVO;
import jakarta.validation.constraints.Min;

/**
 * 站内通知：分页列表、未读数、标记已读。
 */
public interface INotificationService extends IService<Notification> {

    Result<PageResultVO<NotificationVO>> pageMyNotifications(@Min(1) Integer pages);

    Result<Long> countUnread();

    Result<Void> markRead(Long notificationId);

    Result<Void> markAllRead();
}
