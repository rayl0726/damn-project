## ADDED Requirements

### Requirement: 三方对账
系统 SHALL 定时比对 Redis 库存流水、RocketMQ 消费记录、MySQL 券实例记录三方数据。对账维度包括：发放总量、库存余量、券状态一致性。差异率在 0.1% 以内自动修复，超过则触发告警并暂停该模板发放。

#### Scenario: 库存差异自动修复
- **WHEN** 对账发现 Redis 剩余库存比 MySQL 少 100（MQ 消费失败导致 DB 未扣减）
- **THEN** 系统自动补扣 MySQL 库存，记录修复日志

#### Scenario: 差异率超限熔断
- **WHEN** 对账发现某模板差异率超过 1%
- **THEN** 系统自动暂停该模板发放，发送钉钉/企微告警，等待人工介入

### Requirement: 券实例缺失对账
系统 SHALL 比对 Redis 领取流水与 MySQL 券实例表，发现用户领了券但库里没有实例时，自动补发券实例并通知用户。

#### Scenario: MQ 消息丢失补发
- **WHEN** 对账发现 Redis 有用户领取流水，但 MySQL 无对应券实例
- **THEN** 系统补发券实例，发送站内信通知用户"券已到账"
