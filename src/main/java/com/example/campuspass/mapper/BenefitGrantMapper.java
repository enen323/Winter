package com.example.campuspass.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.campuspass.entity.BenefitGrant;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface BenefitGrantMapper extends BaseMapper<BenefitGrant> {

    /**
     * 把已结束活动的有效券批量置为过期。
     */
    @Update("UPDATE tb_benefit_grant SET status = 2 WHERE status = 0 " +
            "AND activity_id IN (SELECT activity_id FROM tb_activity WHERE end_time < #{now})")
    int expireByEndedActivities(@Param("now") LocalDateTime now);
}
