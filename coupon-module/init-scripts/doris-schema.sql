-- ============================================================
-- Doris 宽表 Schema
-- 用于 OLAP 分析查询: 用户券查询、运营看板、效果分析
-- 支持高并发查询和实时/批量导入
-- ============================================================

CREATE DATABASE IF NOT EXISTS coupon_olap;

USE coupon_olap;

-- ============================================================
-- 券实例宽表 (主表, 支持全维度查询)
-- 聚合模型: 按 user_id + template_id + status 聚合
-- ============================================================
CREATE TABLE IF NOT EXISTS coupon_instance_wide (
    -- 维度列
    user_id             BIGINT          COMMENT '用户ID',
    template_id         BIGINT          COMMENT '券模板ID',
    activity_id         BIGINT          COMMENT '活动ID',
    status              TINYINT         COMMENT '状态: 0=未使用, 1=冻结中, 2=已使用, 3=已过期, 4=已退回',
    coupon_type         TINYINT         COMMENT '券类型',
    channel             TINYINT         COMMENT '发放渠道',

    -- 时间维度
    create_date         DATE            COMMENT '创建日期',
    create_hour         TINYINT         COMMENT '创建小时',
    use_date            DATE            COMMENT '使用日期',
    expire_date         DATE            COMMENT '过期日期',

    -- 金额维度
    amount              DECIMAL(10,2)   COMMENT '面额',
    threshold           DECIMAL(10,2)   COMMENT '使用门槛',
    actual_discount     DECIMAL(10,2)   COMMENT '实际优惠金额',

    -- 指标列 (聚合)
    instance_count      BIGINT          SUM DEFAULT '0' COMMENT '券实例数',

    -- 分区分桶
    PARTITION BY RANGE(create_date) ()
    DISTRIBUTED BY HASH(user_id) BUCKETS 16
)
AGGREGATE KEY(user_id, template_id, activity_id, status, coupon_type, channel, create_date, create_hour, use_date, expire_date, amount, threshold, actual_discount)
PROPERTIES (
    "replication_num" = "1",
    "storage_medium" = "SSD",
    "enable_duplicate_without_keys_by_default" = "true"
);

-- 动态分区属性 (通过 ALTER TABLE 添加, 初始创建时不支持)
-- ALTER TABLE coupon_instance_wide SET (
--     "dynamic_partition.enable" = "true",
--     "dynamic_partition.time_unit" = "DAY",
--     "dynamic_partition.start" = "-365",
--     "dynamic_partition.end" = "3",
--     "dynamic_partition.create_history_partition" = "true"
-- );

-- ============================================================
-- 券模板效果聚合表 (运营看板)
-- ============================================================
CREATE TABLE IF NOT EXISTS coupon_template_stats (
    template_id         BIGINT          COMMENT '模板ID',
    activity_id         BIGINT          COMMENT '活动ID',
    stats_date          DATE            COMMENT '统计日期',
    coupon_type         TINYINT         COMMENT '券类型',

    -- 指标
    issue_count         BIGINT          SUM DEFAULT '0' COMMENT '发券量',
    claim_count         BIGINT          SUM DEFAULT '0' COMMENT '领取量',
    use_count           BIGINT          SUM DEFAULT '0' COMMENT '核销量',
    expire_count        BIGINT          SUM DEFAULT '0' COMMENT '过期量',
    refund_count        BIGINT          SUM DEFAULT '0' COMMENT '退回量',
    gmv_boost           DECIMAL(18,2)   SUM DEFAULT '0' COMMENT 'GMV提升金额',
    total_discount      DECIMAL(18,2)   SUM DEFAULT '0' COMMENT '总优惠金额',

    PARTITION BY RANGE(stats_date) ()
    DISTRIBUTED BY HASH(template_id) BUCKETS 8
)
AGGREGATE KEY(template_id, activity_id, stats_date, coupon_type)
PROPERTIES (
    "replication_num" = "1"
);

-- ============================================================
-- 用户领券行为表 (风控分析)
-- ============================================================
CREATE TABLE IF NOT EXISTS coupon_user_behavior (
    user_id             BIGINT          COMMENT '用户ID',
    claim_date          DATE            COMMENT '领券日期',
    claim_hour          TINYINT         COMMENT '领券小时',
    device_id           VARCHAR(64)     COMMENT '设备ID',
    ip                  VARCHAR(64)     COMMENT 'IP地址',

    -- 指标
    claim_count         BIGINT          SUM DEFAULT '0' COMMENT '领券次数',
    template_count      BIGINT          SUM DEFAULT '0' COMMENT '领取模板数',
    total_amount        DECIMAL(18,2)   SUM DEFAULT '0' COMMENT '领取总金额',

    PARTITION BY RANGE(claim_date) ()
    DISTRIBUTED BY HASH(user_id) BUCKETS 16
)
AGGREGATE KEY(user_id, claim_date, claim_hour, device_id, ip)
PROPERTIES (
    "replication_num" = "1"
);
