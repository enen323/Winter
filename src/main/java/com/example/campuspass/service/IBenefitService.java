package com.example.campuspass.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.example.campuspass.dto.BizEventDTO;
import com.example.campuspass.dto.Result;
import com.example.campuspass.entity.BenefitGrant;
import com.example.campuspass.vo.BenefitVO;

import java.util.List;

/**
 * 权益发放流水。
 */
public interface IBenefitService extends IService<BenefitGrant> {

    Result<List<BenefitVO>> listMyBenefits();

    Result<List<BenefitVO>> listMyBenefitsOfActivity(Long activityId);

    /**
     * 发放一张入场码。幂等键为 eventId，重复调用不新增流水。
     */
    void grant(BizEventDTO event);

    /**
     * 回收某用户在该活动的有效凭证（用于取消报名、活动取消）。
     */
    void revoke(Long userId, Long activityId);

    /**
     * 批量回收某活动的所有有效凭证（用于活动取消）。
     */
    void revokeByActivity(Long activityId);

    /**
     * 把已结束活动的有效凭证置为过期（status=2）。返回处理条数。
     */
    int expireByEndedActivities();
}
