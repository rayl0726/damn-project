## ADDED Requirements

### Requirement: 过期券扫描
系统 SHALL 通过 XXL-Job 定时任务每日扫描过期券。扫描范围：状态为"未使用"或"冻结中"且有效期已过的券。扫描后批量更新状态为"已过期"，并异步通知用户（可选）。

#### Scenario: 每日过期券扫描
- **WHEN** XXL-Job 每日凌晨2点触发扫描任务
- **THEN** 系统扫描所有过期券，更新状态，记录扫描日志

### Requirement: 库存预热
系统 SHALL 在大促前支持手动触发库存预热，将券模板信息加载到 Caffeine 本地缓存和 Redis 分布式缓存。预热接口仅限运营后台调用，需权限校验。

#### Scenario: 大促前预热
- **WHEN** 运营人员调用预热接口，传入618活动所有模板ID
- **THEN** 系统将模板信息写入 Caffeine（TTL 1分钟）和 Redis（TTL 5分钟）

### Requirement: T+7 归档迁移
系统 SHALL 通过 XXL-Job 定时任务每日将 MySQL 中状态为"已使用"/"已过期"/"已退回"且 update_time 超过7天的券实例迁移到 TiDB。迁移后从 MySQL 物理删除，删除前校验 TiDB 数据完整性。

#### Scenario: 归档迁移
- **WHEN** XXL-Job 每日凌晨3点触发归档任务
- **THEN** 系统分页读取 MySQL 待归档数据，批量写入 TiDB，校验 checksum 后删除 MySQL 记录

### Requirement: 降级预案
系统 SHALL 在中间件故障时自动触发降级：Redis 故障时 fallback 到 MySQL 乐观锁（限流）；MQ 故障时同步写 DB；DB 主库故障时读从库并暂停写操作。降级状态需上报监控。

#### Scenario: Redis 故障降级
- **WHEN** Redis 连接异常，连续3次心跳失败
- **THEN** 系统自动切换到 MySQL 乐观锁模式，限流至 1000 QPS，上报 Prometheus 告警
