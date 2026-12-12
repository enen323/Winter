package com.example.campuspass.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.example.campuspass.dto.Result;
import com.example.campuspass.entity.Notification;
import com.example.campuspass.exception.ErrorCode;
import com.example.campuspass.mapper.NotificationMapper;
import com.example.campuspass.service.INotificationService;
import com.example.campuspass.vo.NotificationVO;
import com.example.campuspass.vo.PageResultVO;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

import static com.example.campuspass.exception.BusinessException.error;
import static com.example.campuspass.utils.RefreshInterceptor.USER_THREAD_LOCAL;

@Service
public class NotificationServiceImpl extends ServiceImpl<NotificationMapper, Notification>
        implements INotificationService {

    private static final int PAGE_SIZE = 10;

    @Override
    public Result<PageResultVO<NotificationVO>> pageMyNotifications(Integer pages) {
        if (pages == null || pages < 1) {
            error(ErrorCode.PARAMETER_INVALID, "页码必须大于零");
        }
        Page<Notification> result = lambdaQuery()
                .eq(Notification::getUserId, currentUserId())
                .orderByDesc(Notification::getCreateTime)
                .page(new Page<>(pages, PAGE_SIZE));
        PageResultVO<NotificationVO> vo = new PageResultVO<>(
                result.getTotal(), result.getCurrent(), result.getSize(), result.getPages(),
                result.getRecords().stream().map(n -> BeanUtil.copyProperties(n, NotificationVO.class)).toList());
        return Result.ok(vo);
    }

    @Override
    public Result<Long> countUnread() {
        Long count = lambdaQuery()
                .eq(Notification::getUserId, currentUserId())
                .eq(Notification::getIsRead, 0)
                .count();
        return Result.ok(count);
    }

    @Override
    public Result<Void> markRead(Long notificationId) {
        if (notificationId == null) {
            error(ErrorCode.PARAMETER_INVALID, "通知id不能为空");
        }
        Long userId = currentUserId();
        Notification notification = lambdaQuery()
                .eq(Notification::getNotificationId, notificationId)
                .eq(Notification::getUserId, userId)
                .one();
        if (notification == null) {
            error(ErrorCode.NOTIFICATION_NOT_FOUND, "通知不存在");
        }
        if (notification.getIsRead() == 0) {
            lambdaUpdate()
                    .eq(Notification::getNotificationId, notificationId)
                    .eq(Notification::getUserId, userId)
                    .set(Notification::getIsRead, 1)
                    .set(Notification::getReadTime, LocalDateTime.now())
                    .update();
        }
        return Result.ok();
    }

    @Override
    public Result<Void> markAllRead() {
        lambdaUpdate()
                .eq(Notification::getUserId, currentUserId())
                .eq(Notification::getIsRead, 0)
                .set(Notification::getIsRead, 1)
                .set(Notification::getReadTime, LocalDateTime.now())
                .update();
        return Result.ok();
    }

    private Long currentUserId() {
        if (USER_THREAD_LOCAL.get() == null || USER_THREAD_LOCAL.get().getUserId() == null) {
            error(ErrorCode.AUTH_REQUIRED, "请先登录");
        }
        return USER_THREAD_LOCAL.get().getUserId();
    }
}
