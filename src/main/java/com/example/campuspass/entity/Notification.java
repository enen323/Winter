package com.example.campuspass.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

@TableName("tb_notification")
@Data
@Accessors(chain = true)
public class Notification {

    @TableId(value = "notification_id", type = IdType.AUTO)
    private Long notificationId;

    private Long userId;

    private String type;

    private String title;

    private String content;

    private Long activityId;

    private String bizKey;

    /**
     * 0未读 1已读
     */
    private Integer isRead;

    private LocalDateTime createTime;

    private LocalDateTime readTime;
}
