## 1. 基础设施搭建（Docker Compose）

- [ ] 1.1 创建 `coupon-module/docker-compose.yml`，定义所有中间件服务及严格命名
  - MySQL: `coupon-mysql` (端口 3307)
  - Redis Cluster: `coupon-redis-node1/2/3` (端口 6380-6382)
  - RocketMQ NameServer: `coupon-rocketmq-nameserver` (端口 9876)
  - RocketMQ Broker: `coupon-rocketmq-broker` (端口 10911)
  - TiDB: `coupon-tidb-pd`, `coupon-tidb-tikv`, `coupon-tidb-server`
  - Doris FE: `coupon-doris-fe` (端口 8030)
  - Doris BE: `coupon-doris-be` (端口 8040)
  - XXL-Job Admin: `coupon-xxl-job-admin` (端口 8082)
  - XXL-Job Executor: 内嵌在 coupon-module 中
- [ ] 1.2 编写 `init-scripts/schema.sql`，创建 MySQL 256 张分表（`coupon_instance_00` ~ `coupon_instance_255`）
- [ ] 1.3 编写 `init-scripts/tidb-schema.sql`，创建 TiDB 归档表 `coupon_instance_archive`
- [ ] 1.4 编写 `init-scripts/doris-schema.sql`，创建 Doris 宽表 `coupon_instance_wide`
- [ ] 1.5 验证 Docker Compose 一键启动成功，所有服务健康检查通过

## 2. 模块初始化

- [ ] 2.1 创建 `coupon-module/` Maven 模块，继承根 pom.xml
- [ ] 2.2 配置 `coupon-module/pom.xml`，引入依赖：Spring Boot Web, MyBatis-Plus, Redisson, RocketMQ Spring Boot Starter, Caffeine, XXL-Job Core, MySQL Driver, Doris JDBC, TiDB JDBC
- [ ] 2.3 配置 `coupon-module/src/main/resources/application.yml`，包含所有中间件连接信息（严格使用上述 Docker 服务名）
- [ ] 2.4 创建模块包结构：`meet.coupon.*`（controller / service / mapper / entity / config / util / job / mq）
- [ ] 2.5 配置 MyBatis-Plus 动态数据源（MySQL 主库 + TiDB 归档库 + Doris 宽表库）

## 3. 券模板中心（coupon-template）

- [ ] 3.1 设计券模板表 `coupon_template`，支持：id, name, type, amount, threshold, valid_type, start_time, end_time, total_stock, limit_per_user, applicable_scope, stack_rules, status, create_time, update_time
- [ ] 3.2 实现模板 CRUD 接口（Controller + Service + Mapper）
- [ ] 3.3 实现模板状态机流转（待发放 → 发放中 → 已暂停 → 已结束 → 已作废）
- [ ] 3.4 实现模板查询接口（按条件筛选 + 分页）
- [ ] 3.5 实现 Caffeine + Redis 两级缓存，模板变更后主动刷新
- [ ] 3.6 实现缓存预热接口（运营后台调用）

## 4. 分段库存（coupon-inventory）

- [ ] 4.1 实现 Redis 分段库存初始化：每个模板创建时生成 1024 个 slot Key
- [ ] 4.2 实现 Lua 扣减脚本：`local stock = redis.call('hget', KEYS[1], ARGV[1]); if stock > 0 then ... end`
- [ ] 4.3 实现扣减逻辑：随机选 slot → Lua 扣减 → 为 0 时重试（最多3次）
- [ ] 4.4 实现库存回滚逻辑：INCR + 防重 Set（防止重复回滚）
- [ ] 4.5 实现库存查询接口（运营后台查看实时剩余库存）

## 5. 异步落库与 MQ（coupon-inventory）

- [ ] 5.1 配置 RocketMQ Producer，开启事务消息
- [ ] 5.2 实现事务消息监听器：`executeLocalTransaction`（Redis 扣减确认）+ `checkLocalTransaction`（回查）
- [ ] 5.3 实现 MQ 消费者：监听 `coupon_instance_create` Topic，异步写 MySQL
- [ ] 5.4 实现幂等校验：消费者端通过 `requestId` 防重
- [ ] 5.5 实现死信队列处理：消费失败 3 次后进入死信队列，记录告警日志

## 6. 领券引擎（coupon-distribution）

- [ ] 6.1 实现领券接口 `/api/coupon/claim`，流程：风控校验 → 限领校验 → 库存扣减 → 发 MQ
- [ ] 6.2 实现限领校验：用户+模板维度 Redis SetNX，查询已领取数量
- [ ] 6.3 实现"我的券"查询接口 `/api/coupon/my`，支持状态筛选 + 分页
- [ ] 6.4 实现热数据 + Doris 归档数据合并查询（未使用走 MySQL，历史走 Doris）
- [ ] 6.5 实现发放渠道管理：平台直发、活动发券（关联 activity 表）

## 7. 券状态机（coupon-redemption）

- [ ] 7.1 设计券实例表 `coupon_instance`：id, user_id, template_id, status, order_id, create_time, use_time, expire_time, update_time
- [ ] 7.2 实现状态流转方法：claim() → use() → freeze() → release() → refund() → expire()
- [ ] 7.3 实现下单冻结：更新状态为"冻结中"，发送 RocketMQ 延迟消息（15分钟）
- [ ] 7.4 实现支付成功核销：状态变为"已使用"，记录 order_id 和 use_time
- [ ] 7.5 实现支付超时释放：延迟消息触发，状态回滚为"未使用"

## 8. 核销规则引擎（coupon-redemption）

- [ ] 8.1 设计叠加规则配置表 `coupon_stack_rule`：定义哪些 type 可以叠加
- [ ] 8.2 设计互斥规则：同一 type 内按面额选最优
- [ ] 8.3 实现最优券组合算法：给定订单金额 + 用户券列表，返回减免金额最大的组合
- [ ] 8.4 实现核销校验接口：校验券有效性（有效期/门槛/适用商品）

## 9. 整单退券（coupon-redemption）

- [ ] 9.1 实现退券接口 `/api/coupon/refund`，接收 order_id
- [ ] 9.2 查询订单关联的所有已使用券，状态回滚为"未使用"
- [ ] 9.3 退券幂等校验：已退回的券不能再次退回（通过状态判断）
- [ ] 9.4 退券后库存回滚：Redis INCR + 记录回滚流水

## 10. 风控与预算（coupon-risk-control）

- [ ] 10.1 实现频率限制：用户 1分钟5张 / IP 1小时50张 / 设备 1天100张（Redisson RateLimiter）
- [ ] 10.2 实现滑块验证码触发：频率超限时返回验证码挑战
- [ ] 10.3 设计预算表 `coupon_budget`：activity_budget, template_budget, daily_budget
- [ ] 10.4 实现预算扣减与熔断：发放时扣减预算，预算 <= 0 时暂停模板
- [ ] 10.5 实现预算看板接口：实时展示各维度预算消耗

## 11. 对账系统（coupon-reconciliation）

- [ ] 11.1 实现 Redis 流水记录：每次扣减/回滚写 Redis Stream 或 Hash
- [ ] 11.2 实现 MQ 消费记录表 `coupon_mq_log`：记录消息消费状态
- [ ] 11.3 实现对账任务：每小时比对 Redis 流水 vs MQ 日志 vs DB 记录
- [ ] 11.4 实现自动修复：差异 < 0.1% 时自动补扣/补发
- [ ] 11.5 实现熔断告警：差异 >= 1% 时暂停模板 + 发送告警
- [ ] 11.6 实现券实例缺失对账：发现 Redis 有领取流水但 DB 无实例时补发

## 12. 运营后台（coupon-operations）

- [ ] 12.1 实现券效果看板接口：发券量/领取率/核销量/ROI（查询 Doris 宽表）
- [ ] 12.2 实现批量发券接口：接收用户ID列表 + 模板ID，MQ 异步拆分
- [ ] 12.3 实现人群包筛选接口：按条件（如近30天未下单）查询用户列表
- [ ] 12.4 实现用户通知：领券成功站内信、券过期前3天/1天 Push（RocketMQ 延迟消息）

## 13. 定时任务（coupon-job）

- [ ] 13.1 配置 XXL-Job Executor，注册到 Admin
- [ ] 13.2 实现过期券扫描 Job：每日凌晨2点扫描并更新状态
- [ ] 13.3 实现库存预热 Job：大促前手动触发，加载模板到缓存
- [ ] 13.4 实现 T+7 归档 Job：每日凌晨3点迁移已使用/过期/退回券到 TiDB
- [ ] 13.5 实现对账 Job：每小时执行三方对账
- [ ] 13.6 实现预算日重置 Job：每日0点重置日预算

## 14. 监控与告警

- [ ] 14.1 接入 Prometheus Micrometer，暴露优惠券业务指标：
  - `coupon_claim_total`（领券总量，按模板/状态标签）
  - `coupon_claim_latency_seconds`（领券接口延迟）
  - `coupon_stock_remaining`（库存余量，按模板标签）
  - `coupon_budget_remaining`（预算余量，按维度标签）
- [ ] 14.2 配置 Grafana Dashboard，展示核心指标
- [ ] 14.3 实现降级状态上报：Redis/MQ/DB 故障时上报 `coupon_degradation_active` 指标

## 15. 测试与压测

- [ ] 15.1 编写单元测试：Service 层核心逻辑（状态机、规则引擎、最优组合）
- [ ] 15.2 编写集成测试：领券 → 冻结 → 核销 → 退券 完整链路
- [ ] 15.3 编写压测脚本（JMeter 或自定义 Java 压测）：验证 10万 QPS 领券能力
- [ ] 15.4 验证库存准确性：10万并发领券后，Redis 库存 + DB 实例数 = 初始库存
- [ ] 15.5 验证对账准确性：压测后对账差异率为 0
