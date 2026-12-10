package com.example.campuspass.controller;

import com.example.campuspass.dto.Result;
import com.example.campuspass.service.INotificationService;
import com.example.campuspass.vo.NotificationVO;
import com.example.campuspass.vo.PageResultVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Min;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/notification")
@Tag(name = "站内通知")
public class NotificationController {

    @Autowired
    private INotificationService notificationService;

    @Operation(description = "分页查询我的站内通知")
    @GetMapping("/mine")
    public Result<PageResultVO<NotificationVO>> pageMyNotifications(@Min(1) @RequestParam("pages") Integer pages) {
        return notificationService.pageMyNotifications(pages);
    }

    @Operation(description = "查询我的未读通知数")
    @GetMapping("/unread-count")
    public Result<Long> countUnread() {
        return notificationService.countUnread();
    }

    @Operation(description = "将单条通知标记为已读")
    @PostMapping("/{notificationId}/read")
    public Result<Void> markRead(@PathVariable("notificationId") Long notificationId) {
        return notificationService.markRead(notificationId);
    }

    @Operation(description = "将我的全部未读通知标记为已读")
    @PostMapping("/read-all")
    public Result<Void> markAllRead() {
        return notificationService.markAllRead();
    }
}
