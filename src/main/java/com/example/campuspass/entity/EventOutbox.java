package com.example.campuspass.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

@TableName("tb_event_outbox")
@Data
@Accessors(chain = true)
public class EventOutbox {

    @TableId(value = "outbox_id", type = IdType.AUTO)
    private Long outboxId;

    private String eventId;

    private String eventType;

    private String routingKey;

    private String messageBody;

    /**
     * 0待投递 1已投递 2重试耗尽
     */
    private Integer status;

    private LocalDateTime nextRetryTime;

    private Integer retryCount;

    private LocalDateTime publishedAt;

    private LocalDateTime createTime;
}
