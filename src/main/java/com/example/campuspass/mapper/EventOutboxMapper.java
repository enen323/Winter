package com.example.campuspass.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.campuspass.entity.EventOutbox;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface EventOutboxMapper extends BaseMapper<EventOutbox> {

    /**
     * 分批删除投递成功且过期的记录，避免长事务锁表。
     *
     * @return 实际删除行数
     */
    @Delete("DELETE FROM tb_event_outbox WHERE status = 1 AND published_at < #{threshold} " +
            "ORDER BY published_at LIMIT #{limit}")
    int deletePublishedBefore(@Param("threshold") LocalDateTime threshold, @Param("limit") int limit);

    /**
     * 查出已投递到 benefit.grant、但在权益流水中没有对应记录的事件。
     * 用于补偿阶段 3 期间因无消费者而被丢弃的消息。
     */
    @Select("SELECT o.* FROM tb_event_outbox o " +
            "WHERE o.status = 1 AND o.routing_key = 'benefit.grant' " +
            "AND o.event_type IN ('REGISTRATION_SUCCESS', 'WAITLIST_PROMOTED') " +
            "AND o.published_at >= #{since} " +
            "AND NOT EXISTS (SELECT 1 FROM tb_benefit_grant b WHERE b.biz_key = o.event_id) " +
            "ORDER BY o.published_at LIMIT #{limit}")
    List<EventOutbox> findUnconsumedBenefits(@Param("since") LocalDateTime since, @Param("limit") int limit);
}
