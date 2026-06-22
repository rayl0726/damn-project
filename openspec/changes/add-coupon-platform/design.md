## Context

当前项目是一个 Java Maven 多模块项目，包含 `agent-module`（AI Agent 服务）和 `login-module`（认证服务）。项目基础设施已有 Prometheus + Grafana 监控体系。本次变更是新增一个独立的 `coupon-module` 优惠券发券平台模块，作为第三个 Maven 模块。

目标场景为天猫级电商平台：DAU 2000万，峰值 QPS 10万。需要支持高并发领券、用券、回滚，以及完整的运营后台能力。

## Goals / Non-Goals

**Goals:**
- 构建独立的 `coupon-module` Maven 模块，支持高并发优惠券全生命周期管理
- 支持多种券类型（满减、折扣、立减、兑换、运费）和灵活的规则配置
- 领券峰值支持 10万 QPS，通过 Redis 分段库存 + 异步落库实现
- 券状态机支持冻结/释放，配合订单支付超时自动回滚
- 支持券的叠加、互斥规则，计算最优券组合
- 整单退券能力，订单取消/退款时券状态回滚
- 三方对账（Redis/MQ/DB），差异自动修复或熔断告警
- 风控防刷（限领、频率、设备/IP/账号维度）
- 多级预算管控（活动/模板/日预算）
- 用户通知（领券成功、即将过期提醒）
- 运营后台：券效果看板、批量定向发券
- 数据存储分层：MySQL 热数据（256 分表）+ TiDB 归档 + Doris 宽表
- 所有中间件通过本地 Docker Compose 一键启动

**Non-Goals:**
- 店铺发券（二期功能，一期仅支持平台直发和活动发券）
- 部分售后退券（一期仅支持整单退券）
- 券转赠/分享功能
- 多语言/国际化
- 移动端适配（仅提供 REST API，前端不在范围内）

## Decisions

### 1. 模块结构：独立 Maven 模块

**决策**：新增 `coupon-module` 作为与 `agent-module`、`login-module` 并列的独立模块。

**理由**：
- 优惠券是独立的业务域，与 AI Agent 和认证无直接依赖
- 独立模块便于独立部署、独立扩容、独立监控
- 未来可拆分为独立微服务

**替代方案**：在 `agent-module` 内新增 package。被否，因为耦合度高，不利于未来拆分。

### 2. 库存扣减：Redis 分段库存 + Lua 原子扣减

**决策**：每个券模板分 1024 个 slot，每个 slot 是独立 Redis Key，通过 Lua 脚本原子扣减。

**理由**：
- 单 Key 会成为热点，10万 QPS 下 Redis 单分片 CPU 会打满
- 1024 个 slot 均匀分散到 Redis Cluster 多个分片，消除热点
- Lua 脚本保证扣减的原子性
- 随机选 slot，若该 slot 为 0 则重试下一个（最多 3 次）

**替代方案**：
- 数据库乐观锁：被否，高并发下冲突率极高
- Redis 单 Key + 本地缓存：被否，无法消除单分片热点

### 3. 异步落库：RocketMQ 事务消息

**决策**：Redis 扣减成功后，发送 RocketMQ 半消息（事务消息），本地事务确认后再 commit。

**理由**：
- 保证"库存扣减成功"和"券实例入库"的一致性
- 若 Redis 扣减后服务崩溃，半消息未 commit，MQ 自动回查，避免多扣
- 原生支持延迟消息（冻结超时释放 15 分钟），无需额外组件
- Java 生态成熟，Spring Boot 集成完善

**替代方案**：
- Kafka：事务消息实现复杂，无原生延迟消息
- RabbitMQ：吞吐量仅万级，不满足 10万 QPS

### 4. 热数据存储：MySQL 分 256 表

**决策**：`coupon_instance` 按 `user_id % 256` 分表。

**理由**：
- DAU 2000万，人均活跃券 5 张，单表约 39 万条，性能可控
- MySQL 8.0 的 OLTP 写入性能在 10万 QPS 下配合 Redis 预热后可行
- 分表数 256 为未来扩容留有余地（可再拆）

**替代方案**：
- TiDB 做主存储：被否，TiDB 纯 OLTP 写入 10万 QPS 需要较多调优，MySQL + Redis 更成熟

### 5. 归档存储：TiDB

**决策**：已使用/已过期/已退回的券，T+7 后从 MySQL 迁移到 TiDB。

**理由**：
- TiDB 兼容 MySQL 协议，迁移成本低
- 分布式水平扩展，10亿级历史数据轻松支撑
- 售后查单条历史券时，TiKV 行存毫秒级返回（Doris/CK 单条查询慢）
- 支持 HTAP（TiFlash），偶尔的分析查询也能满足

**替代方案**：
- ClickHouse：单条查询性能差，不适合售后查单条
- MySQL 归档表：数据量大会成为瓶颈

### 6. 分析宽表：Doris

**决策**：全量券数据实时同步到 Doris 宽表，用于运营看板和对账。

**理由**：
- MPP 架构，高并发聚合查询稳定（比 CK 更适合多人同时看大盘）
- 标准 MySQL 语法，学习成本低
- 实时导入性能强（Stream Load / Routine Load）
- 支持明细模型 + 聚合模型，灵活

**替代方案**：
- ClickHouse：高并发下易卡住，JOIN 性能弱
- Elasticsearch：聚合分析不如 Doris 高效

### 7. 缓存策略：Redis + Caffeine 两级缓存

**决策**：券模板信息走 Caffeine 本地缓存（1分钟 TTL）+ Redis 分布式缓存（5分钟 TTL）。

**理由**：
- 券模板查询频率极高（每次领券都要查模板规则）
- Caffeine 本地缓存避免每次走网络，QPS 提升 10 倍
- Redis 作为二级缓存，保证多节点一致性
- 大促前通过管理接口预热缓存

### 8. 降级预案：多级熔断

**决策**：中间件故障时按优先级降级：
- Redis 故障：fallback 到 MySQL 乐观锁（限流，保证可用性）
- MQ 故障：同步写 DB（牺牲性能，保证数据不丢）
- DB 主库故障：读从库，暂停写操作

**理由**：
- 优惠券是营销手段，可用性要求高但允许降级
- 多级降级保证核心链路（领券/用券）不中断

## Risks / Trade-offs

| 风险 | 影响 | 缓解措施 |
|------|------|---------|
| Redis 分段库存不均匀 | 某些 slot 先耗尽，其他 slot 还有余量，导致"有库存但领不到" | 动态监控 slot 分布，不均衡时触发库存重平衡；初始分配时按历史数据预估 |
| RocketMQ 事务消息回查超时 | 半消息长期未确认，导致库存未释放 | 设置合理的超时时间（30秒）；回查接口幂等设计 |
| MySQL 分表跨片查询 | 按 template_id、order_id 查询需要遍历 256 张表 | 异构索引表（template_id / order_id 维度）或走 Doris 宽表 |
| TiDB 本地资源占用大 | 开发机器内存/CPU 不足 | 使用最小化 Docker 部署（单 TiKV + 单 TiDB + PD）；生产环境再扩展 |
| Doris 实时导入延迟 | 宽表数据延迟几秒，对账时可能不一致 | 对账逻辑兼容延迟（比对时间窗口偏移 5 分钟） |
| 本地 Docker 组件过多 | 启动慢、资源占用高 | 提供 `docker-compose.yml` 分层启动（基础服务 + 分析服务分开） |

## Migration Plan

1. **基础设施启动**：`docker-compose up -d` 启动 MySQL、Redis、RocketMQ、TiDB、Doris、XXL-Job
2. **数据库初始化**：执行 `schema.sql` 创建 coupon 相关表（MySQL 256 分表 + TiDB 归档表 + Doris 宽表）
3. **服务启动**：启动 `coupon-module` Spring Boot 服务
4. **缓存预热**：调用管理接口预热券模板缓存
5. **压测验证**：使用 JMeter 或自定义压测脚本验证 10万 QPS 领券能力
6. **监控接入**：Prometheus 采集 coupon-module 指标，Grafana 配置业务看板

**Rollback**：
- 停止 `coupon-module` 服务
- 关闭 Docker 中间件（不影响现有 agent-module 和 login-module）

## Open Questions

- XXL-Job 调度中心是否需要独立部署，还是内嵌在 coupon-module 中？（建议独立 Docker 容器）
- 券模板变更后，Caffeine 本地缓存的刷新策略是主动推送还是依赖 TTL？（建议 TTL + 主动清除双保险）
- 批量发券的并发控制：是同步批量写入还是通过 MQ 异步拆分？（建议 MQ 异步拆分，避免阻塞）
