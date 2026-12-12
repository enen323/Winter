package com.example.campuspass.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class BenefitVO {

    private Long grantId;

    private Long activityId;

    private String activityName;

    private String benefitType;

    private String benefitCode;

    private Integer status;

    private LocalDateTime grantTime;
}
