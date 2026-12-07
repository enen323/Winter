# 报名链路性能对比报告

## 测试目的

验证「Redis 预扣库存 + MySQL 异步落库」与「MQ 异步解耦」两项设计带来的收益，为简历中的量化指标提供真实数据来源。

## 测试方法

在同一台机器、同一分支（`experiment/perf-ab`）上，通过修改 `registerActivity` 实现做 A/B 对比：

| 组别 | 实现 | 说明 |
|---|---|---|
| before | 同步直写 | 单事务内同步完成校验、条件扣名额、写报名/候补，不经过 Redis 预扣和 MQ |
| after | Redis 预扣 + MQ 异步落库 | Lua 脚本原子预扣，RabbitMQ 异步消费落库 |

- 测试工具：JMeter 5.6.3，GUI 模式，脚本 `tests/jmeter/registration-multi-user.jmx`
- 测试账号：200 个（`tests/jmeter/perf-accounts.sql` 生成，`accounts.csv` 提供）
- 并发数：200 线程，Ramp-Up 2 秒，Sync Timer 保证同时报名
- 活动：两个独立活动，各 200 名额，避免数据互相污染
- 每组 200 个报名请求，错误率均为 0%

## 指标口径

| 指标 | 口径 | 采集方式 |
|---|---|---|
| 响应耗时 | 报名接口的 **P99**（99% Line） | JMeter 聚合报告 |
| DB CPU | `mysqld` 进程的 **%CPU 峰值**（16 核机器上单进程口径） | `pidstat -u 1`，筛选 `mysqld` 行取最大值 |

## 实测数据

### 响应耗时（报名接口）

| 指标 | before | after | 降幅 |
|---|---:|---:|---:|
| 平均 | 828 ms | 62 ms | 92.5% |
| P99 | 1323 ms | 118 ms | **91.1%** |
| 最大 | 1326 ms | 121 ms | — |
| 吞吐量 | 150.04 req/s | 1526.72 req/s | 提升 10.2 倍 |
| 错误率 | 0% | 0% | — |

### DB CPU 峰值（mysqld 进程）

| 指标 | before | after | 降幅 |
|---|---:|---:|---:|
| %CPU 峰值 | 55.00% | 26.00% | **52.7%** |
| 采样次数 | 127 | 91 | — |
| 均值 | 2.00% | 1.81% | — |

峰值出现时刻：before 13:36:51，after 13:23:59。

## 结论

| 简历原表述 | 实测值 | 差异 |
|---|---|---|
| 核心报名接口响应耗时降低 60% | 降低 91.1% | 原值偏保守 |
| 峰值时段数据库 CPU 负载下降 55% | 下降 52.7% | 原值略高 |

## 数据局限

- 单机环境，非生产容量；200 并发不代表千级 QPS。
- CPU 为 `mysqld` 单进程峰值，非整机 CPU，也非持续负载均值。
- after 组的 CPU 采样窗口覆盖到 MQ 消费完成，与 before 的同步窗口口径一致。
- 登录接口耗时不计入报名接口 P99。

## 原始文件

- `tests/results/perf-before/aggregate.csv`、`aggregation.jtl`、`cpu.log`
- `tests/results/perf-after/aggregate.csv`、`aggregation.jtl`、`cpu.log`
