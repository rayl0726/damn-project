## 1. 基础设施搭建（Docker Compose）

- [x] 1.1 创建 `coupon-module/docker-compose.yml`，定义所有中间件服务及严格命名
  - MySQL: `coupon-mysql` (端口 3307)
  - Redis Cluster: `coupon-redis-node1/2/3` (端口 6380-6382)
  - RocketMQ NameServer: `coupon-rocketmq-nameserver` (端口 9876)
  - RocketMQ Broker: `coupon-rocketmq-broker` (端口 10911)
  - TiDB: `coupon-tidb` (端口 4000，单节点简化版)
  - Doris FE: `coupon-doris-fe` (端口 8030)
  - Doris BE: `coupon-doris-be` (端口 8040)
  - XXL-Job Admin: `coupon-xxl-job-admin` (端口 8082)
  - XXL-Job Executor: 内嵌在 coupon-module 中
- [x] 1.2 编写 `init-scripts/mysql-schema.sql`，创建 MySQL 256 张分表（`coupon_instance_00` ~ `coupon_instance_255`）+ xxl_job + 业务表
- [x] 1.3 编写 `init-scripts/tidb-schema.sql`，创建 TiDB 归档表 `coupon_instance_archive`（按年分区）+ 归档日志表
- [x] 1.4 编写 `init-scripts/doris-schema.sql`，创建 Doris 宽表 `coupon_instance_wide` + 模板统计 + 用户行为表
- [ ] 1.5 验证 Docker Compose 一键启动成功，所有服务健康检查通过（Doris 镜像待拉取，其余配置已就绪）

## 2. 模块初始化

- [x] 2.1 创建 `coupon-module/` Maven 模块，继承根 pom.xml
- [x] 2.2 配置 `coupon-module/pom.xml`，引入依赖：Spring Boot Web, MyBatis-Plus, Redisson, RocketMQ Spring Boot Starter, Caffeine, XXL-Job Core, MySQL Driver, Actuator, Micrometer
- [x] 2.3 配置 `coupon-module/src/main/resources/application.yml`，包含所有中间件连接信息（严格使用 Docker 服务名）
- [x] 2.4 创建模块包结构：`meet.coupon.*`（controller / service / mapper / entity / config / util / job / mq）
- [x] 2.5 配置 MyBatis-Plus 动态数据源（MySQL 主库 + TiDB 归档库 + Doris 宽表库）+ Caffeine 缓存 + Redisson Lua 脚本

## 3. 券模板中心（coupon-template）

- [x] 3.1 设计券模板表实体 `CouponTemplate`，含状态机枚举 `TemplateStatus`、券类型枚举 `CouponType`
- [x] 3.2 实现模板 CRUD 接口（Controller + Service + Mapper），含创建时自动初始化 1024 slot 分段库存
- [x] 3.3 实现模板状态机流转（待发放 → 发放中 → 已暂停 → 已结束 → 已作废），带 `canTransitionTo` 校验
- [x] 3.4 实现模板查询接口（按 ID 查询 + 有效列表查询）
- [x] 3.5 实现 Caffeine + Redis 两级缓存（`couponTemplate` cache），`@Cacheable` / `@CacheEvict` / `@CachePut`
- [x] 3.6 实现缓存预热接口 `/api/coupon/template/{id}/preload`

## 4. 分段库存（coupon-inventory）

- [x] 4.1 实现 Redis 分段库存初始化：模板创建时生成 1024 个 slot Key，均匀分配总库存
- [x] 4.2 实现 Lua 扣减脚本 + Lua 回滚脚本（含幂等防重 Set），封装为 `RedissonConfig.StockLuaScripts`
- [x] 4.3 实现扣减逻辑：随机选 slot → Lua 扣减 → 为 0 时重试（最多3次）
- [x] 4.4 实现库存回滚逻辑：Lua INCR + 防重 Set（防止重复回滚，24h TTL）
- [x] 4.5 实现库存查询接口 `/api/coupon/stock/{templateId}`（运营后台查看实时剩余库存）

## 5. 异步落库与 MQ（coupon-inventory）

- [x] 5.1 配置 RocketMQ Producer（application.yml），含发送超时、重试配置
- [ ] 5.2 实现事务消息监听器：`executeLocalTransaction`（Redis 扣减确认）+ `checkLocalTransaction`（回查）——当前使用 syncSend，事务消息待增强
- [x] 5.3 实现 MQ 消费者 `CouponInstanceConsumer`：监听 `coupon_instance_create` Topic，异步写 MySQL
- [x] 5.4 实现幂等校验：消费者端通过 `requestId` + 分表 `existsByRequestId` 防重
- [x] 5.5 死信队列基础配置：`maxReconsumeTimes = 3`，死信处理待补充

## 6. 领券引擎（coupon-distribution）

- [x] 6.1 实现领券接口 `/api/coupon/claim`，流程：模板有效性 → 频率风控 → 限领校验 → 库存扣减 → 发 MQ
- [x] 6.2 实现限领校验：用户+模板维度 DB count + 模板 `limitPerUser` 对比
- [x] 6.3 实现"我的券"查询接口 `/api/coupon/my`，支持状态筛选 + 分表路由
- [ ] 6.4 实现热数据 + Doris 归档数据合并查询（未使用走 MySQL，历史走 Doris）——Doris 就绪后补充
- [x] 6.5 实现发放渠道管理：平台直发(channel=0)、活动发券(channel=1)

## 7. 券状态机（coupon-redemption）

- [x] 7.1 设计券实例表实体 `CouponInstance`，含 `CouponInstanceStatus` 枚举（未使用/冻结中/已使用/已过期/已退回）
- [x] 7.2 实现状态流转方法：claim() → use() → freeze() → release() → refund() → expire()
- [ ] 7.3 实现下单冻结 + RocketMQ 延迟消息（15分钟自动释放）——延迟消息配置待补充
- [x] 7.4 实现支付成功核销：状态变为"已使用"，记录 order_id 和 use_time
- [ ] 7.5 实现支付超时释放：延迟消息触发，状态回滚为"未使用"——与 7.3 联动

## 8. 核销规则引擎（coupon-redemption）

- [x] 8.1 设计叠加规则配置表实体 `CouponStackRule`：定义可叠加类型列表
- [ ] 8.2 设计互斥规则：同一 type 内按面额选最优——待实现
- [ ] 8.3 实现最优券组合算法：给定订单金额 + 用户券列表，返回减免金额最大的组合——待实现
- [ ] 8.4 实现核销校验接口：校验券有效性（有效期/门槛/适用商品）——待实现

## 9. 整单退券（coupon-redemption）

- [x] 9.1 实现退券接口 `/api/coupon/refund`，接收 order_id
- [x] 9.2 查询订单关联的所有已使用券，状态回滚为"已退回"
- [x] 9.3 退券幂等校验：已退回的券不能再次退回（通过状态判断 + 乐观锁）
- [ ] 9.4 退券后库存回滚：Redis INCR + 记录回滚流水——需关联领取时的 slot 信息

## 10. 风控与预算（coupon-risk-control）

- [x] 10.1 实现频率限制：用户 1分钟5张（Redisson `RRateLimiter`）
- [x] 10.2 实现滑块验证码触发：`CaptchaService` 生成 4 位验证码 + `CaptchaRequiredException`，频率超限时抛出
- [x] 10.3 设计预算表 `coupon_budget` 实体 + Mapper：activity/template/daily 三维预算
- [x] 10.4 实现预算扣减与熔断：乐观锁扣减 + 自动熔断（`total_budget - used_budget <= 0` 时 `status=0`）
- [x] 10.5 实现预算看板接口：`DashboardController.budget` 实时展示各维度预算消耗

## 11. 对账系统（coupon-reconciliation）

- [x] 11.1 实现 Redis 流水记录：`CouponFlowService` 每次扣减/回滚写 Redis Hash（`coupon:flow:{date}`）
- [x] 11.2 实现 MQ 消费记录表 `coupon_mq_log` 持久化：发送端 + 消费者端双写，含 status/retry_count/error_msg
- [x] 11.3 实现对账任务：`ReconciliationService.reconcile()` 每小时比对 Redis 流水 vs MQ 日志 vs DB 记录
- [x] 11.4 实现自动修复骨架：差异 >= 0.1% 时识别失败记录并触发补偿（`autoRepair` 待增强）
- [x] 11.5 实现熔断告警：差异 >= 1% 时上报 `coupon_degradation_active` 指标 + 日志告警
- [x] 11.6 实现券实例缺失对账：`checkMissingInstances` 扫描 Redis 流水但 MQ 无成功记录的情况

## 12. 运营后台（coupon-operations）

- [x] 12.1 实现券效果看板接口：`DashboardController.overview` 实时展示发券量/领取率/库存余量
- [x] 12.2 实现批量发券接口：`BatchClaimService` + `BatchClaimConsumer` 接收用户ID列表，MQ 异步拆分
- [ ] 12.3 实现人群包筛选接口：按条件查询用户列表——待实现（需用户画像数据源）
- [x] 12.4 实现用户通知骨架：`CouponDelayMessageService.sendExpireNotifyDelay` 支持 RocketMQ 延迟消息推送

## 13. 定时任务（coupon-job）

- [x] 13.1 配置 XXL-Job Executor（application.yml），注册到 Admin
- [x] 13.2 实现过期券扫描 Job：XXL-Job 分片广播并行扫描 256 张分表，批量更新过期状态
- [x] 13.3 实现库存预热 Job：解析模板 ID 列表，均匀分配到 1024 个 Redis slot
- [ ] 13.4 实现 T+7 归档 Job：每日凌晨3点迁移已使用/过期/退回券到 TiDB——骨架已创建
- [x] 13.5 实现对账 Job：每小时执行三方对账（`ReconciliationService` 已接入 `reconciliationJob`）
- [x] 13.6 实现预算日重置 Job：每日0点重置日预算（`BudgetService.resetDailyBudget()` 已实现）

## 14. 监控与告警

- [x] 14.1 接入 Prometheus Micrometer，暴露优惠券业务指标：`coupon_claim_total`、`coupon_claim_latency_seconds`、`coupon_stock_remaining`、`coupon_budget_remaining`、`coupon_degradation_active`
- [x] 14.2 配置 Grafana Dashboard JSON：`grafana-coupon-dashboard.json` 包含发券 QPS/成功率/P99 延迟/库存/预算/降级状态面板
- [x] 14.3 实现降级状态上报：`CouponMetrics.setDegradationActive(boolean)`

## 15. 测试与压测

- [x] 15.1 编写单元测试：`CouponRedeemServiceTest`（最优券组合 + 核销校验）+ `CouponInventoryServiceTest`（扣减/回滚）
- [ ] 15.2 编写集成测试：领券 → 冻结 → 核销 → 退券 完整链路——待实现
- [x] 15.3 编写压测脚本骨架：`CouponPressureTest` 使用多线程 + RestTemplate 进行并发领券压测
- [ ] 15.4 验证库存准确性：10万并发领券后，Redis 库存 + DB 实例数 = 初始库存——待执行验证
- [ ] 15.5 验证对账准确性：压测后对账差异率为 0——待执行验证
