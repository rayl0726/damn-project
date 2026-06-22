-- ============================================================
-- TiDB 归档表 Schema
-- 用于存储 T+7 迁移的已使用/已过期/已退回券实例
-- 支持 TiDB 分布式事务和水平扩展
-- ============================================================

CREATE DATABASE IF NOT EXISTS coupon_archive
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_unicode_ci;

USE coupon_archive;

-- 券实例归档表 (宽表设计, 便于分析查询)
CREATE TABLE IF NOT EXISTS coupon_instance_archive (
    id              BIGINT UNSIGNED     NOT NULL COMMENT '券实例ID',
    user_id         BIGINT UNSIGNED     NOT NULL COMMENT '用户ID',
    template_id     BIGINT UNSIGNED     NOT NULL COMMENT '券模板ID',
    activity_id     BIGINT UNSIGNED     DEFAULT NULL COMMENT '活动ID',
    status          TINYINT             NOT NULL COMMENT '状态: 3=已使用, 4=已过期, 5=已退回',
    order_id        BIGINT UNSIGNED     DEFAULT NULL COMMENT '关联订单ID',
    create_time     DATETIME(3)         NOT NULL COMMENT '创建时间',
    use_time        DATETIME(3)         DEFAULT NULL COMMENT '使用时间',
    expire_time     DATETIME(3)         NOT NULL COMMENT '过期时间',
    refund_time     DATETIME(3)         DEFAULT NULL COMMENT '退回时间',
    amount          DECIMAL(10,2)       NOT NULL COMMENT '面额',
    threshold       DECIMAL(10,2)       DEFAULT NULL COMMENT '使用门槛',
    coupon_type     TINYINT             NOT NULL COMMENT '券类型',
    channel         TINYINT             DEFAULT 0 COMMENT '发放渠道',
    archive_time    DATETIME(3)         NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '归档时间',

    PRIMARY KEY (id),
    KEY idx_user_id (user_id),
    KEY idx_template_id (template_id),
    KEY idx_activity_id (activity_id),
    KEY idx_status_archive_time (status, archive_time),
    KEY idx_create_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='券实例归档表'
  PARTITION BY RANGE (YEAR(archive_time)) (
    PARTITION p2024 VALUES LESS THAN (2025),
    PARTITION p2025 VALUES LESS THAN (2026),
    PARTITION p2026 VALUES LESS THAN (2027),
    PARTITION pfuture VALUES LESS THAN MAXVALUE
  );

-- 归档任务日志表
CREATE TABLE IF NOT EXISTS archive_job_log (
    id              BIGINT UNSIGNED     AUTO_INCREMENT PRIMARY KEY,
    job_date        DATE                NOT NULL COMMENT '归档日期',
    start_time      DATETIME(3)         NOT NULL COMMENT '开始时间',
    end_time        DATETIME(3)         DEFAULT NULL COMMENT '结束时间',
    total_count     INT                 DEFAULT 0 COMMENT '归档总数',
    success_count   INT                 DEFAULT 0 COMMENT '成功数',
    fail_count      INT                 DEFAULT 0 COMMENT '失败数',
    status          TINYINT             DEFAULT 0 COMMENT '状态: 0=进行中, 1=成功, 2=失败',
    error_msg       VARCHAR(2000)       DEFAULT NULL COMMENT '错误信息',
    checksum        VARCHAR(64)         DEFAULT NULL COMMENT '数据校验和',

    KEY idx_job_date (job_date),
    KEY idx_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='归档任务日志表';
