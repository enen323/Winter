package com.example.campuspass.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class NotificationVO {

    private Long notificationId;

    private String type;

    private String title;

    private String content;

    private Long activityId;

    private Integer isRead;

    private LocalDateTime createTime;

    private LocalDateTime readTime;
}
