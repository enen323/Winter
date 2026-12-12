package com.example.campuspass.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class EventFailedVO {

    private Long failedId;

    private String eventId;

    private String eventType;

    private String routingKey;

    private String failReason;

    private String failSource;

    private Integer retryCount;

    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime replayTime;
}
