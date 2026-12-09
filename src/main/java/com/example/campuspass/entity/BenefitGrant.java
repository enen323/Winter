package com.example.campuspass.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

@TableName("tb_benefit_grant")
@Data
@Accessors(chain = true)
public class BenefitGrant {

    @TableId(value = "grant_id", type = IdType.AUTO)
    private Long grantId;

    private Long userId;

    private Long activityId;

    /**
     * 权益类型：ADMISSION_CODE
     */
    private String benefitType;

    private String bizKey;

    private String benefitCode;

    /**
     * 0有效 1已回收 2已过期
     */
    private Integer status;

    private LocalDateTime grantTime;

    private LocalDateTime revokeTime;
}
