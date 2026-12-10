package com.example.campuspass.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.RandomUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.example.campuspass.dto.BizEventDTO;
import com.example.campuspass.dto.Result;
import com.example.campuspass.entity.BenefitGrant;
import com.example.campuspass.exception.ErrorCode;
import com.example.campuspass.entity.Activity;
import com.example.campuspass.mapper.BenefitGrantMapper;
import com.example.campuspass.service.IActivityService;
import com.example.campuspass.service.IBenefitService;
import com.example.campuspass.vo.BenefitVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.example.campuspass.exception.BusinessException.error;
import static com.example.campuspass.utils.RefreshInterceptor.USER_THREAD_LOCAL;

@Slf4j
@Service
public class BenefitServiceImpl extends ServiceImpl<BenefitGrantMapper, BenefitGrant>
        implements IBenefitService {

    private static final String BENEFIT_TYPE_ADMISSION = "ADMISSION_CODE";

    @Autowired
    private IActivityService activityService;

    @Override
    public Result<List<BenefitVO>> listMyBenefits() {
        List<BenefitGrant> grants = lambdaQuery()
                .eq(BenefitGrant::getUserId, currentUserId())
                .eq(BenefitGrant::getStatus, 0)
                .orderByDesc(BenefitGrant::getGrantTime)
                .list();
        return Result.ok(toVOList(grants));
    }

    @Override
    public Result<List<BenefitVO>> listMyBenefitsOfActivity(Long activityId) {
        if (activityId == null) {
            error(ErrorCode.PARAMETER_INVALID, "活动id不能为空");
        }
        List<BenefitGrant> grants = lambdaQuery()
                .eq(BenefitGrant::getUserId, currentUserId())
                .eq(BenefitGrant::getActivityId, activityId)
                .eq(BenefitGrant::getStatus, 0)
                .orderByDesc(BenefitGrant::getGrantTime)
                .list();
        return Result.ok(toVOList(grants));
    }

    private List<BenefitVO> toVOList(List<BenefitGrant> grants) {
        if (grants.isEmpty()) {
            return List.of();
        }
        Set<Long> activityIds = grants.stream().map(BenefitGrant::getActivityId).collect(Collectors.toSet());
        Map<Long, Activity> activities = activityService.listByIds(activityIds).stream()
                .collect(Collectors.toMap(Activity::getActivityId, Function.identity(), (a, b) -> a));
        return grants.stream().map(g -> {
            BenefitVO vo = BeanUtil.copyProperties(g, BenefitVO.class);
            Activity activity = activities.get(g.getActivityId());
            vo.setActivityName(activity == null ? null : activity.getActivityName());
            return vo;
        }).toList();
    }

    @Override
    public void grant(BizEventDTO event) {
        if (event.getUserId() == null || event.getActivityId() == null) {
            log.error("权益发放事件缺少用户或活动id: {}", event.getEventId());
            throw new IllegalArgumentException("权益发放事件字段缺失");
        }
        // 先查再插做快速幂等；并发下由 uk_benefit_biz 唯一键兜底
        Long exists = lambdaQuery()
                .eq(BenefitGrant::getUserId, event.getUserId())
                .eq(BenefitGrant::getActivityId, event.getActivityId())
                .eq(BenefitGrant::getBenefitType, BENEFIT_TYPE_ADMISSION)
                .eq(BenefitGrant::getBizKey, event.getEventId())
                .count();
        if (exists > 0) {
            log.info("权益事件 {} 已发放，跳过", event.getEventId());
            return;
        }

        // 区分两种唯一键冲突：biz_key 重复=已发放(幂等成功)；benefit_code 碰撞=换码重试
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                save(new BenefitGrant()
                        .setUserId(event.getUserId())
                        .setActivityId(event.getActivityId())
                        .setBenefitType(BENEFIT_TYPE_ADMISSION)
                        .setBizKey(event.getEventId())
                        .setBenefitCode(generateCode())
                        .setStatus(0)
                        .setGrantTime(LocalDateTime.now()));
                return;
            } catch (DuplicateKeyException e) {
                Long stillExists = lambdaQuery()
                        .eq(BenefitGrant::getUserId, event.getUserId())
                        .eq(BenefitGrant::getActivityId, event.getActivityId())
                        .eq(BenefitGrant::getBizKey, event.getEventId())
                        .count();
                if (stillExists > 0) {
                    log.info("权益事件 {} 已发放或并发插入，幂等跳过", event.getEventId());
                    return;
                }
                log.warn("入场码碰撞，重新生成 eventId={}", event.getEventId());
            }
        }
        throw new IllegalStateException("入场码生成失败，eventId=" + event.getEventId());
    }

    @Override
    public void revoke(Long userId, Long activityId) {
        if (userId == null || activityId == null) {
            return;
        }
        lambdaUpdate()
                .eq(BenefitGrant::getUserId, userId)
                .eq(BenefitGrant::getActivityId, activityId)
                .eq(BenefitGrant::getStatus, 0)
                .set(BenefitGrant::getStatus, 1)
                .set(BenefitGrant::getRevokeTime, LocalDateTime.now())
                .update();
    }

    @Override
    public void revokeByActivity(Long activityId) {
        if (activityId == null) {
            return;
        }
        lambdaUpdate()
                .eq(BenefitGrant::getActivityId, activityId)
                .eq(BenefitGrant::getStatus, 0)
                .set(BenefitGrant::getStatus, 1)
                .set(BenefitGrant::getRevokeTime, LocalDateTime.now())
                .update();
    }

    @Override
    public int expireByEndedActivities() {
        // 用子查询一次更新，避免把所有活动 id 拉到内存；Mapper 返回影响行数
        return baseMapper.expireByEndedActivities(LocalDateTime.now());
    }

    /** 12 位大写字母数字，全局唯一由 uk_benefit_code 保证 */
    private String generateCode() {
        return RandomUtil.randomStringUpper(12);
    }

    private Long currentUserId() {
        if (USER_THREAD_LOCAL.get() == null || USER_THREAD_LOCAL.get().getUserId() == null) {
            error(ErrorCode.AUTH_REQUIRED, "请先登录");
        }
        return USER_THREAD_LOCAL.get().getUserId();
    }
}
