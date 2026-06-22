## ADDED Requirements

### Requirement: 分段库存扣减
系统 SHALL 使用 Redis 分段库存管理券模板库存。每个模板分 1024 个 slot，每个 slot 为独立 Redis Hash Key。扣减时随机选择 slot，通过 Lua 脚本原子执行 DECR，若结果为负则回滚。单 slot 为 0 时允许重试其他 slot（最多 3 次）。

#### Scenario: 正常扣减库存
- **WHEN** 用户领取模板ID为10086的券，系统随机选择 slot_42
- **THEN** Lua 脚本执行 DECR，slot_42 库存从 100 变为 99，返回扣减成功

#### Scenario: 单 slot 耗尽重试
- **WHEN** 用户领取券时，随机选择的 slot_7 库存已为 0
- **THEN** 系统自动重试其他 slot（最多3次），若找到有库存的 slot 则扣减成功

### Requirement: 异步券实例创建
系统 SHALL 在 Redis 库存扣减成功后，通过 RocketMQ 事务消息异步创建券实例。事务消息采用半消息机制：发送 prepare 消息 → 执行本地事务（Redis 扣减确认）→ 根据本地事务结果 commit 或 rollback。

#### Scenario: 事务消息成功落库
- **WHEN** Redis 扣减成功，MQ 事务消息 commit
- **THEN** 消费者异步创建 coupon_instance 记录，状态为"未使用"

#### Scenario: 事务消息回查
- **WHEN** MQ Broker 在半消息超时后发起回查
- **THEN** 系统回查 Redis 扣减流水，确认已扣减则 commit，未扣减则 rollback

### Requirement: 库存回滚
系统 SHALL 在券实例创建失败或订单取消时，将 Redis 库存回滚（INCR）。回滚操作需记录回滚流水，防止重复回滚。

#### Scenario: 订单取消回滚库存
- **WHEN** 用户取消订单，系统发起退券
- **THEN** 对应模板 Redis 库存增加，回滚流水记录到 Redis Set 防重
