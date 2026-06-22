## Why

当前项目仅有 AI Agent 和 Login 两个模块，缺乏营销能力。优惠券是电商平台的核心营销手段，直接影响用户转化率和 GMV。为了模拟天猫级电商平台的完整能力，需要构建一套支持高并发（10万 QPS）、2000万 DAU 的优惠券发券平台，覆盖券模板管理、发放、领取、核销、回滚、对账全链路。

## What Changes

- **新增 coupon-module Maven 模块**：独立优惠券服务，包含完整的领券/用券/回滚能力
- **券模板中心**：支持满减券、折扣券、立减券、兑换券、运费券等多种类型，支持有效期、门槛、叠加规则配置
- **高并发领券引擎**：基于 Redis 分段库存（1024 slot）+ Lua 原子扣减，支持 10万 QPS 峰值
- **异步落库**：RocketMQ 事务消息保证库存扣减与券实例创建的一致性
- **券状态机**：未使用 → 冻结中 → 已使用 → 已退回 / 已过期，支持支付超时自动释放
- **核销引擎**：支持券的叠加、互斥规则，计算最优券组合
- **整单退券**：订单取消或退款时，券状态回滚为未使用
- **对账系统**：Redis 库存、MQ 消息、DB 记录三方对账，差异自动修复或告警
- **风控防刷**：用户限领、频率控制、设备/IP/账号维度风控
- **预算管控**：活动预算、模板预算、日预算多级熔断
- **用户通知**：领券成功通知、券即将过期提醒（基于 RocketMQ 延迟消息）
- **批量/定向发券**：运营后台支持人群包定向投放、补偿发券
- **运营后台**：券效果看板（发券量/领取率/核销率/ROI）、预算消耗监控、异常告警
- **数据存储分层**：
  - MySQL 热数据（coupon_instance 按 user_id 分 256 表）
  - TiDB 归档（已使用/过期/退回券，T+7 迁移）
  - Doris 宽表（全量实时数据，用于运营分析和对账）
- **本地 Docker 化部署**：所有中间件（MySQL、Redis、RocketMQ、TiDB、Doris、XXL-Job）通过 Docker Compose 一键启动

## Capabilities

### New Capabilities

- `coupon-template`: 券模板中心，管理多种券类型、规则配置、有效期策略
- `coupon-distribution`: 发放渠道与领券引擎，支持平台直发、活动发券、裂变发券等高并发领取场景
- `coupon-inventory`: 分段库存管理与异步落库，Redis 1024 slot 分段 + RocketMQ 事务消息保证一致性
- `coupon-redemption`: 核销引擎与状态管理，包含冻结/释放、叠加互斥规则、最优券组合计算、整单退券
- `coupon-reconciliation`: 对账系统，Redis/MQ/DB 三方对账，差异自动修复与熔断告警
- `coupon-risk-control`: 风控与预算管控，用户限领、频率控制、多级预算熔断
- `coupon-operations`: 运营后台与用户通知，券效果看板、批量定向发券、过期提醒
- `coupon-job`: 定时任务与基础设施，过期券扫描、库存预热、降级预案、T+7 归档迁移

### Modified Capabilities

- 无现有 spec 需要修改

## Impact

- **新增模块**：`coupon-module/` Maven 模块，与现有 `agent-module`、`login-module` 并列
- **数据库**：
  - MySQL 8.0：新增 coupon_template、coupon_instance（256 分表）、coupon_use_log 等表
  - TiDB：coupon_instance_archive 归档表
  - Doris：coupon_instance_wide 宽表
- **中间件**：
  - Redis Cluster：库存扣减 + 缓存
  - RocketMQ 5.x：异步落库 + 延迟消息
  - XXL-Job 2.4：定时任务调度
- **监控**：复用现有 Prometheus + Grafana，新增优惠券业务指标
- **Docker Compose**：新增 `coupon-module/docker-compose.yml`，包含所有中间件服务
