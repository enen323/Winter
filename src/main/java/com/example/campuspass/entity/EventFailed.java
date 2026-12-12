package com.example.campuspass.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

@TableName("tb_event_failed")
@Data
@Accessors(chain = true)
public class EventFailed {

    @TableId(value = "failed_id", type = IdType.AUTO)
    private Long failedId;

    private String eventId;

    private String eventType;

    private String routingKey;

    private String messageBody;

    private String failReason;

    /**
     * PUBLISH_RETRY_EXHAUSTED / CONSUMER_DLQ
     */
    private String failSource;

    private Integer retryCount;

    /**
     * 0待重放 1已重放成功 2已放弃
     */
    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime replayTime;
}
