-- 实验室共享设备预约与审核系统 · 表结构
-- 约定：时间粒度 30 分钟，block_index = 当天第几个 30 分钟（0..47）

CREATE TABLE IF NOT EXISTS sys_user (
    id            BIGINT PRIMARY KEY AUTO_INCREMENT,
    username      VARCHAR(32)  NOT NULL,
    password_hash VARCHAR(120) NOT NULL,
    real_name     VARCHAR(32)  NOT NULL,
    role          VARCHAR(16)  NOT NULL DEFAULT 'student',
    credit_score  INT          NOT NULL DEFAULT 100,
    status        VARCHAR(16)  NOT NULL DEFAULT 'active',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_user_name (username)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '用户';

-- 角色字典：STUDENT / DEVICE_ADMIN / SYS_ADMIN
CREATE TABLE IF NOT EXISTS sys_role (
    code        VARCHAR(24)  NOT NULL,
    name        VARCHAR(32)  NOT NULL,
    description VARCHAR(128) NOT NULL DEFAULT '',
    sort        INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '角色字典';

-- 用户与角色多对多：一个账号可同时是学生与设备管理员
CREATE TABLE IF NOT EXISTS user_role (
    id        BIGINT      PRIMARY KEY AUTO_INCREMENT,
    user_id   BIGINT      NOT NULL,
    role_code VARCHAR(24) NOT NULL,
    UNIQUE KEY uk_user_role (user_id, role_code),
    KEY idx_ur_role (role_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '用户角色';

CREATE TABLE IF NOT EXISTS device (
    id                  BIGINT PRIMARY KEY AUTO_INCREMENT,
    code                VARCHAR(32)  NOT NULL,
    name                VARCHAR(64)  NOT NULL,
    category            VARCHAR(32)  NOT NULL DEFAULT '通用',
    location            VARCHAR(64)  NOT NULL DEFAULT '',
    capacity            INT          NOT NULL DEFAULT 1,
    description         VARCHAR(255) NOT NULL DEFAULT '',
    status              VARCHAR(16)  NOT NULL DEFAULT 'available',
    need_approval       TINYINT(1)   NOT NULL DEFAULT 1,
    advance_days        INT          NOT NULL DEFAULT 7,
    max_duration_min    INT          NOT NULL DEFAULT 240,
    max_per_day         INT          NOT NULL DEFAULT 3,
    created_at          DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_device_code (code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '设备';

CREATE TABLE IF NOT EXISTS slot_template (
    id         BIGINT PRIMARY KEY AUTO_INCREMENT,
    device_id  BIGINT      NOT NULL,
    weekday    INT         NOT NULL COMMENT '0=周一 .. 6=周日',
    start_time TIME        NOT NULL,
    end_time   TIME        NOT NULL,
    enabled    TINYINT(1)  NOT NULL DEFAULT 1,
    UNIQUE KEY uk_slot (device_id, weekday, start_time, end_time),
    KEY idx_slot_device (device_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '开放时段模板';

CREATE TABLE IF NOT EXISTS reservation (
    id             BIGINT PRIMARY KEY AUTO_INCREMENT,
    code           VARCHAR(24) NOT NULL,
    device_id      BIGINT      NOT NULL,
    user_id        BIGINT      NOT NULL,
    book_date      DATE        NOT NULL,
    start_time     TIME        NOT NULL,
    end_time       TIME        NOT NULL,
    purpose        VARCHAR(255) NOT NULL DEFAULT '',
    attendees      INT         NOT NULL DEFAULT 1,
    status         VARCHAR(16) NOT NULL DEFAULT 'pending',
    source         VARCHAR(16) NOT NULL DEFAULT 'student',
    reviewer_id    BIGINT      NULL,
    review_comment VARCHAR(255) NULL,
    reviewed_at    DATETIME    NULL,
    checkin_at     DATETIME    NULL,
    cancelled_at   DATETIME    NULL,
    cancel_reason  VARCHAR(255) NULL,
    created_at     DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_resv_code (code),
    KEY idx_resv_device_date (device_id, book_date),
    KEY idx_resv_user_date (user_id, book_date),
    KEY idx_resv_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '预约';

-- 互斥核心：同一设备的同一 30 分钟块全库只能被一条有效预约占用
CREATE TABLE IF NOT EXISTS reservation_block (
    id             BIGINT PRIMARY KEY AUTO_INCREMENT,
    device_id      BIGINT NOT NULL,
    book_date      DATE   NOT NULL,
    block_index    INT    NOT NULL,
    reservation_id BIGINT NOT NULL,
    UNIQUE KEY uk_block (device_id, book_date, block_index),
    KEY idx_block_resv (reservation_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '时段占用（并发互斥）';

CREATE TABLE IF NOT EXISTS favorite (
    id         BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id    BIGINT   NOT NULL,
    device_id  BIGINT   NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_fav (user_id, device_id),
    KEY idx_fav_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '设备收藏';

CREATE TABLE IF NOT EXISTS appeal (
    id             BIGINT PRIMARY KEY AUTO_INCREMENT,
    reservation_id BIGINT       NOT NULL,
    user_id        BIGINT       NOT NULL,
    reason         VARCHAR(255) NOT NULL,
    status         VARCHAR(16)  NOT NULL DEFAULT 'pending',
    handler_id     BIGINT       NULL,
    handle_comment VARCHAR(255) NULL,
    created_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    handled_at     DATETIME     NULL,
    UNIQUE KEY uk_appeal_resv (reservation_id),
    KEY idx_appeal_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '违约申诉';

CREATE TABLE IF NOT EXISTS repair_ticket (
    id             BIGINT PRIMARY KEY AUTO_INCREMENT,
    device_id      BIGINT       NOT NULL,
    user_id        BIGINT       NOT NULL,
    description    VARCHAR(255) NOT NULL,
    severity       VARCHAR(16)  NOT NULL DEFAULT 'mid',
    status         VARCHAR(16)  NOT NULL DEFAULT 'reported',
    handler_id     BIGINT       NULL,
    handle_comment VARCHAR(255) NULL,
    created_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    handled_at     DATETIME     NULL,
    KEY idx_repair_device (device_id, status),
    KEY idx_repair_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '设备报修单';

CREATE TABLE IF NOT EXISTS maintenance_plan (
    id         BIGINT PRIMARY KEY AUTO_INCREMENT,
    device_id  BIGINT       NOT NULL,
    start_date DATE         NOT NULL,
    end_date   DATE         NOT NULL,
    reason     VARCHAR(255) NOT NULL DEFAULT '',
    created_by BIGINT       NULL,
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_maint_device_date (device_id, start_date, end_date)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '维护计划';

CREATE TABLE IF NOT EXISTS waitlist (
    id             BIGINT PRIMARY KEY AUTO_INCREMENT,
    device_id      BIGINT      NOT NULL,
    user_id        BIGINT      NOT NULL,
    book_date      DATE        NOT NULL,
    start_time     TIME        NOT NULL,
    end_time       TIME        NOT NULL,
    purpose        VARCHAR(255) NOT NULL DEFAULT '',
    attendees      INT         NOT NULL DEFAULT 1,
    status         VARCHAR(16) NOT NULL DEFAULT 'waiting',
    reservation_id BIGINT      NULL,
    created_at     DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_wait_device_date (device_id, book_date, status),
    KEY idx_wait_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '候补队列';

CREATE TABLE IF NOT EXISTS notification (
    id         BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id    BIGINT      NOT NULL,
    type       VARCHAR(24) NOT NULL DEFAULT 'system',
    title      VARCHAR(64) NOT NULL,
    content    VARCHAR(255) NOT NULL DEFAULT '',
    related_id BIGINT      NULL,
    is_read    TINYINT(1)  NOT NULL DEFAULT 0,
    created_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_notify_user (user_id, is_read)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '站内通知';

CREATE TABLE IF NOT EXISTS policy (
    id             BIGINT PRIMARY KEY AUTO_INCREMENT,
    policy_key     VARCHAR(48) NOT NULL,
    policy_value   VARCHAR(64) NOT NULL,
    description    VARCHAR(128) NOT NULL DEFAULT '',
    updated_at     DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_policy_key (policy_key)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '业务策略';

CREATE TABLE IF NOT EXISTS audit_log (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    actor_id    BIGINT      NULL,
    actor_name  VARCHAR(32) NOT NULL DEFAULT 'system',
    action      VARCHAR(48) NOT NULL,
    target_type VARCHAR(24) NOT NULL DEFAULT '',
    target_id   VARCHAR(32) NULL,
    detail      VARCHAR(255) NOT NULL DEFAULT '',
    created_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_audit_time (created_at),
    KEY idx_audit_target (target_type, target_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '审计日志';

CREATE TABLE IF NOT EXISTS idempotency (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id     BIGINT      NOT NULL,
    idem_key    VARCHAR(64) NOT NULL,
    biz_type    VARCHAR(24) NOT NULL,
    biz_id      BIGINT      NULL,
    created_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_idem (user_id, idem_key)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '幂等键';
