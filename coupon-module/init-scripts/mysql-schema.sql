-- ============================================================
-- MySQL 8.0 Schema
-- 优惠券平台 - 热数据主存储
-- ============================================================

-- ============================================================
-- 1. XXL-Job 调度中心数据库
-- ============================================================
CREATE DATABASE IF NOT EXISTS xxl_job
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_unicode_ci;

USE xxl_job;

CREATE TABLE IF NOT EXISTS xxl_job_info (
    id                          INT(11)         NOT NULL AUTO_INCREMENT,
    job_group                   INT(11)         NOT NULL COMMENT '执行器主键ID',
    job_desc                    VARCHAR(255)    NOT NULL,
    author                      VARCHAR(64)     DEFAULT NULL COMMENT '作者',
    alarm_email                 VARCHAR(255)    DEFAULT NULL COMMENT '报警邮件',
    schedule_type               VARCHAR(50)     DEFAULT 'NONE' COMMENT '调度类型',
    schedule_conf               VARCHAR(128)    DEFAULT NULL COMMENT '调度配置，值含义取决于调度类型',
    misfire_strategy            VARCHAR(50)     DEFAULT 'DO_NOTHING' COMMENT '调度过期策略',
    executor_route_strategy     VARCHAR(50)     DEFAULT NULL COMMENT '执行器路由策略',
    executor_handler            VARCHAR(255)    DEFAULT NULL COMMENT '执行器任务handler',
    executor_param              VARCHAR(512)    DEFAULT NULL COMMENT '执行器任务参数',
    executor_block_strategy     VARCHAR(50)     DEFAULT NULL COMMENT '阻塞处理策略',
    executor_timeout            INT(11)         DEFAULT '0' COMMENT '任务执行超时时间，单位秒',
    executor_fail_retry_count   INT(11)         DEFAULT '0' COMMENT '失败重试次数',
    glue_type                   VARCHAR(50)     DEFAULT NULL COMMENT 'GLUE类型',
    glue_source                 MEDIUMTEXT      DEFAULT NULL COMMENT 'GLUE源代码',
    glue_remark                 VARCHAR(128)    DEFAULT NULL COMMENT 'GLUE备注',
    glue_updatetime             DATETIME        DEFAULT NULL COMMENT 'GLUE更新时间',
    child_jobid                 VARCHAR(255)    DEFAULT NULL COMMENT '子任务ID，多个逗号分隔',
    trigger_status              TINYINT(4)      DEFAULT '0' COMMENT '调度状态：0-停止，1-运行',
    trigger_last_time           BIGINT(13)      DEFAULT '0' COMMENT '上次调度时间',
    trigger_next_time           BIGINT(13)      DEFAULT '0' COMMENT '下次调度时间',
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS xxl_job_log (
    id                          BIGINT(20)      NOT NULL AUTO_INCREMENT,
    job_group                   INT(11)         NOT NULL COMMENT '执行器主键ID',
    job_id                      INT(11)         NOT NULL COMMENT '任务，主键ID',
    executor_address            VARCHAR(255)    DEFAULT NULL COMMENT '执行器地址，本次执行的地址',
    executor_handler            VARCHAR(255)    DEFAULT NULL COMMENT '执行器任务handler',
    executor_param              VARCHAR(512)    DEFAULT NULL COMMENT '执行器任务参数',
    executor_sharding_param     VARCHAR(20)     DEFAULT NULL COMMENT '执行器任务分片参数，格式如 1/2',
    executor_fail_retry_count   INT(11)         DEFAULT '0' COMMENT '失败重试次数',
    trigger_time                DATETIME        DEFAULT NULL COMMENT '调度-时间',
    trigger_code                INT(11)         DEFAULT NULL COMMENT '调度-结果',
    trigger_msg                 VARCHAR(255)    DEFAULT NULL COMMENT '调度-日志',
    handle_time                 DATETIME        DEFAULT NULL COMMENT '执行-时间',
    handle_code                 INT(11)         DEFAULT NULL COMMENT '执行-状态',
    handle_msg                  VARCHAR(255)    DEFAULT NULL COMMENT '执行-日志',
    alarm_status                TINYINT(4)      DEFAULT '0' COMMENT '告警状态：0-默认、1-无需告警、2-告警成功、3-告警失败',
    PRIMARY KEY (id),
    KEY I_trigger_time (trigger_time),
    KEY I_handle_code (handle_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS xxl_job_log_report (
    id                          INT(11)         NOT NULL AUTO_INCREMENT,
    trigger_day                 DATETIME        DEFAULT NULL COMMENT '调度-时间',
    running_count               INT(11)         DEFAULT '0' COMMENT '运行中-日志数量',
    suc_count                   INT(11)         DEFAULT '0' COMMENT '执行成功-日志数量',
    fail_count                  INT(11)         DEFAULT '0' COMMENT '执行失败-日志数量',
    update_time                 DATETIME        DEFAULT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY i_trigger_day (trigger_day)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS xxl_job_logglue (
    id                          INT(11)         NOT NULL AUTO_INCREMENT,
    job_id                      INT(11)         NOT NULL COMMENT '任务，主键ID',
    glue_type                   VARCHAR(50)     DEFAULT NULL COMMENT 'GLUE类型',
    glue_source                 MEDIUMTEXT      DEFAULT NULL COMMENT 'GLUE源代码',
    glue_remark                 VARCHAR(128)    DEFAULT NULL COMMENT 'GLUE备注',
    add_time                    DATETIME        DEFAULT NULL,
    update_time                 DATETIME        DEFAULT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS xxl_job_registry (
    id                          INT(11)         NOT NULL AUTO_INCREMENT,
    registry_group              VARCHAR(50)     DEFAULT NULL,
    registry_key                VARCHAR(255)    DEFAULT NULL,
    registry_value              VARCHAR(255)    DEFAULT NULL,
    update_time                 DATETIME        DEFAULT NULL,
    PRIMARY KEY (id),
    KEY i_g_k_v (registry_group,registry_key,registry_value)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS xxl_job_group (
    id                          INT(11)         NOT NULL AUTO_INCREMENT,
    app_name                    VARCHAR(64)     DEFAULT NULL COMMENT '执行器AppName',
    title                       VARCHAR(12)     DEFAULT NULL COMMENT '执行器名称',
    address_type                TINYINT(4)      DEFAULT '0' COMMENT '执行器地址类型：0=自动注册、1=手动录入',
    address_list                VARCHAR(512)    DEFAULT NULL COMMENT '执行器地址列表，多地址逗号分隔',
    update_time                 DATETIME        DEFAULT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS xxl_job_user (
    id                          INT(11)         NOT NULL AUTO_INCREMENT,
    username                    VARCHAR(50)     DEFAULT NULL COMMENT '账号',
    password                    VARCHAR(50)     DEFAULT NULL COMMENT '密码',
    role                        TINYINT(4)      DEFAULT '0' COMMENT '角色：0-普通用户、1-管理员',
    permission                  VARCHAR(255)    DEFAULT NULL COMMENT '权限：执行器ID列表，多个逗号分割',
    PRIMARY KEY (id),
    UNIQUE KEY i_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS xxl_job_lock (
    id                          INT(11)         NOT NULL AUTO_INCREMENT,
    lock_name                   VARCHAR(50)     DEFAULT NULL COMMENT '锁名称',
    PRIMARY KEY (id),
    UNIQUE KEY i_lock_name (lock_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO xxl_job_group(id, app_name, title, address_type, address_list, update_time) VALUES (1, 'coupon-executor', '优惠券执行器', 0, NULL, '2024-01-01 00:00:00');
INSERT INTO xxl_job_user(id, username, password, role, permission) VALUES (1, 'admin', 'e10adc3949ba59abbe56e057f20f883e', 1, NULL);
INSERT INTO xxl_job_lock (lock_name) VALUES ('schedule_lock');

-- ============================================================
-- 2. 优惠券业务数据库
-- ============================================================
CREATE DATABASE IF NOT EXISTS coupon_db
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_unicode_ci;

USE coupon_db;

-- 券模板表
CREATE TABLE IF NOT EXISTS coupon_template (
    id                  BIGINT UNSIGNED     AUTO_INCREMENT PRIMARY KEY COMMENT '模板ID',
    name                VARCHAR(128)        NOT NULL COMMENT '券名称',
    coupon_type         TINYINT             NOT NULL COMMENT '券类型: 1=满减, 2=折扣, 3=立减, 4=兑换, 5=运费',
    amount              DECIMAL(10,2)       NOT NULL COMMENT '面额/折扣率',
    threshold           DECIMAL(10,2)       DEFAULT NULL COMMENT '使用门槛(满多少可用)',
    valid_type          TINYINT             NOT NULL DEFAULT 1 COMMENT '有效期类型: 1=固定日期, 2=领取后N天',
    start_time          DATETIME(3)         DEFAULT NULL COMMENT '固定有效期开始',
    end_time            DATETIME(3)         DEFAULT NULL COMMENT '固定有效期结束',
    valid_days          INT                 DEFAULT NULL COMMENT '领取后N天有效',
    total_stock         INT                 NOT NULL DEFAULT 0 COMMENT '总发行量',
    limit_per_user      INT                 NOT NULL DEFAULT 1 COMMENT '每人限领张数',
    applicable_scope    JSON                DEFAULT NULL COMMENT '适用范围: {productIds:[], shopIds:[], all:true}',
    stack_rules         JSON                DEFAULT NULL COMMENT '叠加规则: {canStack:[1,2], cannotStack:[3]}',
    status              TINYINT             NOT NULL DEFAULT 0 COMMENT '状态: 0=待发放, 1=发放中, 2=已暂停, 3=已结束, 4=已作废',
    create_time         DATETIME(3)         NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    update_time         DATETIME(3)         NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),

    KEY idx_status (status),
    KEY idx_type_status (coupon_type, status),
    KEY idx_time (start_time, end_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='券模板表';

-- 活动表
CREATE TABLE IF NOT EXISTS coupon_activity (
    id                  BIGINT UNSIGNED     AUTO_INCREMENT PRIMARY KEY COMMENT '活动ID',
    name                VARCHAR(128)        NOT NULL COMMENT '活动名称',
    activity_type       TINYINT             NOT NULL COMMENT '活动类型: 1=平台直发, 2=活动发券',
    template_ids        JSON                NOT NULL COMMENT '关联模板ID列表',
    start_time          DATETIME(3)         NOT NULL COMMENT '活动开始时间',
    end_time            DATETIME(3)         NOT NULL COMMENT '活动结束时间',
    budget              DECIMAL(18,2)       NOT NULL DEFAULT 0 COMMENT '活动预算',
    daily_budget        DECIMAL(18,2)       DEFAULT NULL COMMENT '日预算上限',
    status              TINYINT             NOT NULL DEFAULT 0 COMMENT '状态: 0=草稿, 1=进行中, 2=已结束',
    create_time         DATETIME(3)         NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    update_time         DATETIME(3)         NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),

    KEY idx_status_time (status, start_time, end_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='活动表';

-- 预算表
CREATE TABLE IF NOT EXISTS coupon_budget (
    id                  BIGINT UNSIGNED     AUTO_INCREMENT PRIMARY KEY,
    dimension_type      TINYINT             NOT NULL COMMENT '维度: 1=活动, 2=模板, 3=全局日预算',
    dimension_id        BIGINT UNSIGNED     NOT NULL COMMENT '维度ID',
    total_budget        DECIMAL(18,2)       NOT NULL COMMENT '总预算',
    used_budget         DECIMAL(18,2)       NOT NULL DEFAULT 0 COMMENT '已用预算',
    daily_budget        DECIMAL(18,2)       DEFAULT NULL COMMENT '日预算上限',
    daily_used          DECIMAL(18,2)       NOT NULL DEFAULT 0 COMMENT '今日已用',
    budget_date         DATE                DEFAULT NULL COMMENT '预算日期(日预算维度)',
    status              TINYINT             NOT NULL DEFAULT 1 COMMENT '状态: 0=已熔断, 1=正常',
    create_time         DATETIME(3)         NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    update_time         DATETIME(3)         NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),

    UNIQUE KEY uk_dimension (dimension_type, dimension_id, budget_date),
    KEY idx_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='预算管控表';

-- MQ 消费记录表 (对账用)
CREATE TABLE IF NOT EXISTS coupon_mq_log (
    id                  BIGINT UNSIGNED     AUTO_INCREMENT PRIMARY KEY,
    msg_id              VARCHAR(128)        NOT NULL COMMENT 'MQ消息ID',
    topic               VARCHAR(128)        NOT NULL COMMENT 'Topic',
    tags                VARCHAR(128)        DEFAULT NULL COMMENT 'Tags',
    body                TEXT                DEFAULT NULL COMMENT '消息体',
    status              TINYINT             NOT NULL DEFAULT 0 COMMENT '状态: 0=待消费, 1=成功, 2=失败, 3=死信',
    retry_count         INT                 DEFAULT 0 COMMENT '重试次数',
    error_msg           VARCHAR(2000)       DEFAULT NULL COMMENT '错误信息',
    consume_time        DATETIME(3)         DEFAULT NULL COMMENT '消费时间',
    create_time         DATETIME(3)         NOT NULL DEFAULT CURRENT_TIMESTAMP(3),

    UNIQUE KEY uk_msg_id (msg_id),
    KEY idx_status_time (status, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='MQ消费记录表';

-- 对账差异记录表
CREATE TABLE IF NOT EXISTS coupon_reconciliation_log (
    id                  BIGINT UNSIGNED     AUTO_INCREMENT PRIMARY KEY,
    check_time          DATETIME(3)         NOT NULL COMMENT '对账时间',
    dimension_type      TINYINT             NOT NULL COMMENT '维度: 1=库存, 2=实例, 3=预算',
    dimension_id        BIGINT UNSIGNED     NOT NULL COMMENT '维度ID',
    redis_value         BIGINT              DEFAULT NULL COMMENT 'Redis侧数值',
    mq_value            BIGINT              DEFAULT NULL COMMENT 'MQ侧数值',
    db_value            BIGINT              DEFAULT NULL COMMENT 'DB侧数值',
    diff_value          BIGINT              NOT NULL COMMENT '差异值',
    diff_rate           DECIMAL(5,4)        NOT NULL COMMENT '差异率',
    auto_fixed          TINYINT             DEFAULT 0 COMMENT '是否自动修复: 0=否, 1=是',
    fix_result          VARCHAR(500)        DEFAULT NULL COMMENT '修复结果',
    status              TINYINT             NOT NULL DEFAULT 0 COMMENT '状态: 0=待处理, 1=已处理, 2=告警',
    create_time         DATETIME(3)         NOT NULL DEFAULT CURRENT_TIMESTAMP(3),

    KEY idx_check_time (check_time),
    KEY idx_dimension (dimension_type, dimension_id),
    KEY idx_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='对账差异记录表';

-- 叠加规则配置表
CREATE TABLE IF NOT EXISTS coupon_stack_rule (
    id                  BIGINT UNSIGNED     AUTO_INCREMENT PRIMARY KEY,
    template_id         BIGINT UNSIGNED     NOT NULL COMMENT '模板ID',
    can_stack_types     JSON                NOT NULL COMMENT '可叠加的券类型列表 [1,2,3]',
    cannot_stack_ids    JSON                DEFAULT NULL COMMENT '不可叠加的模板ID列表',
    priority            INT                 DEFAULT 0 COMMENT '优先级(越大越优先)',
    create_time         DATETIME(3)         NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    update_time         DATETIME(3)         NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),

    UNIQUE KEY uk_template (template_id),
    KEY idx_priority (priority)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='叠加规则配置表';

-- ============================================================
-- 3. 券实例分表 (256 张, 按 user_id % 256 分片)
-- ============================================================
DELIMITER //

CREATE PROCEDURE IF NOT EXISTS CreateCouponInstanceTables()
BEGIN
    DECLARE i INT DEFAULT 0;
    DECLARE table_name VARCHAR(50);
    DECLARE sql_stmt TEXT;

    WHILE i < 256 DO
        SET table_name = CONCAT('coupon_instance_', LPAD(i, 2, '0'));
        SET @sql_stmt = CONCAT('
            CREATE TABLE IF NOT EXISTS ', table_name, ' (
                id                  BIGINT UNSIGNED     NOT NULL COMMENT "券实例ID (雪花ID)",
                user_id             BIGINT UNSIGNED     NOT NULL COMMENT "用户ID",
                template_id         BIGINT UNSIGNED     NOT NULL COMMENT "模板ID",
                activity_id         BIGINT UNSIGNED     DEFAULT NULL COMMENT "活动ID",
                status              TINYINT             NOT NULL DEFAULT 0 COMMENT "状态: 0=未使用, 1=冻结中, 2=已使用, 3=已过期, 4=已退回",
                order_id            BIGINT UNSIGNED     DEFAULT NULL COMMENT "关联订单ID",
                request_id          VARCHAR(64)         NOT NULL COMMENT "幂等请求ID",
                channel             TINYINT             DEFAULT 0 COMMENT "发放渠道: 0=平台直发, 1=活动, 2=批量",
                create_time         DATETIME(3)         NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                use_time            DATETIME(3)         DEFAULT NULL COMMENT "使用时间",
                expire_time         DATETIME(3)         NOT NULL COMMENT "过期时间",
                update_time         DATETIME(3)         NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),

                PRIMARY KEY (id),
                UNIQUE KEY uk_request_id (request_id),
                KEY idx_user_template (user_id, template_id),
                KEY idx_user_status (user_id, status),
                KEY idx_template_status (template_id, status),
                KEY idx_order_id (order_id),
                KEY idx_expire_time (expire_time, status)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
              COMMENT="券实例表 - 分片 ', i, '"'
        );
        PREPARE stmt FROM @sql_stmt;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;

        SET i = i + 1;
    END WHILE;
END //

DELIMITER ;

CALL CreateCouponInstanceTables();
DROP PROCEDURE CreateCouponInstanceTables;
