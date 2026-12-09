-- 通知推送与权益发放相关表（阶段 1）
-- 由用户自行在本地 MySQL 执行；原 CampusPass.sql 不做改动。

create table tb_event_outbox
(
    outbox_id       bigint unsigned auto_increment comment 'outbox记录id'
        primary key,
    event_id        varchar(64)                            not null comment '幂等键，来自 BizEventDTO.eventId',
    event_type      varchar(40)                            not null comment '事件类型',
    routing_key     varchar(40)                            not null comment 'notification.push / benefit.grant',
    message_body    text                                   not null comment 'BizEventDTO 信封 JSON',
    status          tinyint unsigned default '0'           not null comment '0待投递 1已投递 2重试耗尽',
    next_retry_time datetime                               not null comment '下次投递时间',
    retry_count     int unsigned    default '0'            not null comment '已重试次数',
    published_at    datetime                               null comment '投递成功时间，清理依据',
    create_time     datetime default CURRENT_TIMESTAMP     not null comment '创建时间',
    constraint chk_outbox_status
        check ((`status` in (0, 1, 2)))
)
    comment '事件outbox表';

create index idx_outbox_pending
    on tb_event_outbox (status, next_retry_time);

create index idx_outbox_cleanup
    on tb_event_outbox (status, published_at);

create unique index uk_outbox_event
    on tb_event_outbox (event_id, routing_key);


create table tb_notification
(
    notification_id bigint unsigned auto_increment comment '通知id'
        primary key,
    user_id         bigint unsigned  not null comment '接收人',
    type            varchar(40)      not null comment '事件类型',
    title           varchar(100)     not null comment '通知标题',
    content         varchar(300)     not null comment '通知内容',
    activity_id     bigint unsigned  null comment '关联活动id',
    biz_key         varchar(64)      not null comment '幂等键：eventId 或 activityId+type',
    is_read         tinyint unsigned default '0' not null comment '是否已读：0未读 1已读',
    create_time     datetime default CURRENT_TIMESTAMP not null comment '创建时间',
    read_time       datetime         null comment '阅读时间',
    constraint chk_notification_read
        check ((`is_read` in (0, 1)))
)
    comment '站内通知';

create index idx_notification_user_read
    on tb_notification (user_id, is_read, create_time);

create unique index uk_notification_biz
    on tb_notification (user_id, biz_key, type);


create table tb_benefit_grant
(
    grant_id       bigint unsigned auto_increment comment '权益流水id'
        primary key,
    user_id        bigint unsigned  not null comment '用户id',
    activity_id    bigint unsigned  not null comment '活动id',
    benefit_type   varchar(20)      not null comment '权益类型：ADMISSION_CODE',
    biz_key        varchar(64)      not null comment 'eventId，幂等键',
    benefit_code   varchar(32)      not null comment '入场码',
    status         tinyint unsigned default '0' not null comment '0有效 1已回收 2已过期',
    grant_time     datetime default CURRENT_TIMESTAMP not null comment '发放时间',
    revoke_time    datetime         null comment '回收时间',
    constraint chk_benefit_status
        check ((`status` in (0, 1, 2)))
)
    comment '权益发放流水';

create index idx_benefit_user
    on tb_benefit_grant (user_id, status);

create index idx_benefit_activity
    on tb_benefit_grant (activity_id, status);

create unique index uk_benefit_biz
    on tb_benefit_grant (user_id, activity_id, benefit_type, biz_key);

create unique index uk_benefit_code
    on tb_benefit_grant (benefit_code);


create table tb_event_failed
(
    failed_id      bigint unsigned auto_increment comment '失败记录id'
        primary key,
    event_id       varchar(64)      not null comment '幂等键，来自 BizEventDTO.eventId',
    event_type     varchar(40)      not null comment '事件类型',
    routing_key    varchar(40)      not null comment 'notification.push / benefit.grant',
    message_body   text             not null comment '原始消息 JSON，用于重放',
    fail_reason    varchar(500)     null comment '失败原因/异常摘要',
    fail_source    varchar(20)      not null comment 'PUBLISH_RETRY_EXHAUSTED / CONSUMER_DLQ',
    retry_count    int unsigned     default '0' not null comment '已重试次数',
    status         tinyint unsigned default '0' not null comment '0待重放 1已重放成功 2已放弃',
    create_time    datetime default CURRENT_TIMESTAMP not null comment '创建时间',
    replay_time    datetime         null comment '最近一次重放时间',
    constraint chk_event_failed_status
        check ((`status` in (0, 1, 2)))
)
    comment '事件失败记录与重放表';

create index idx_event_failed_status
    on tb_event_failed (status, create_time);

create unique index uk_event_failed
    on tb_event_failed (event_id, fail_source);
