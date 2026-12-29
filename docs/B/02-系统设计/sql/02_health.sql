-- 02_health.sql · B 健康档案与监测模块
-- 兼容 MySQL 8 与 H2（MODE=MySQL），可重复执行。
-- 仅包含 B 模块表结构、索引/约束与 6 条系统默认阈值种子，不含任何真实个人数据、密码或设备令牌。
-- 跨模块账号/关系字段（recorder_id、verified_by、updated_by、handled_by）仅作逻辑引用，不建跨模块物理外键。
-- 设计稿位置：docs/B/02-系统设计/sql/02_health.sql；评审通过后再同步到 backend/src/main/resources/db/02_health.sql。

-- 1. 老人健康档案：elderly_id 与 A 模块老人账号 ID 相同，B 不存储姓名与登录信息。
CREATE TABLE IF NOT EXISTS health_profile (
    elderly_id BIGINT NOT NULL,
    gender VARCHAR(16) NOT NULL DEFAULT 'UNKNOWN',
    birth_date DATE NULL,
    medical_history VARCHAR(1000) NULL,
    allergy VARCHAR(1000) NULL,
    emergency_contact VARCHAR(200) NULL,
    updated_by BIGINT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_health_profile PRIMARY KEY (elderly_id),
    CONSTRAINT ck_health_profile_gender CHECK (gender IN ('MALE', 'FEMALE', 'UNKNOWN'))
);

-- 2. 可穿戴设备登记与绑定（支撑表）：设备凭证与用户账号授权分离，仅存令牌哈希。
-- 当前需求不包含设备管理界面；由部署/测试环境初始化，B 只负责上报时校验。
CREATE TABLE IF NOT EXISTS health_device (
    device_id VARCHAR(64) NOT NULL,
    elderly_id BIGINT NOT NULL,
    token_hash CHAR(64) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'ENABLED',
    bound_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_health_device PRIMARY KEY (device_id),
    CONSTRAINT fk_health_device_profile FOREIGN KEY (elderly_id) REFERENCES health_profile (elderly_id),
    CONSTRAINT ck_health_device_status CHECK (status IN ('ENABLED', 'DISABLED'))
);

-- 3. 健康记录：多源统一记录；血压一条双值，其余指标存 value_num。
-- 设备幂等键 uk_health_record_device(device_id, indicator_type, measured_at)；手工记录的 device_id 为 NULL，不参与冲突。
CREATE TABLE IF NOT EXISTS health_record (
    id BIGINT NOT NULL AUTO_INCREMENT,
    elderly_id BIGINT NOT NULL,
    indicator_type VARCHAR(32) NOT NULL,
    systolic INT NULL,
    diastolic INT NULL,
    value_num DECIMAL(8,1) NULL,
    measured_at DATETIME NOT NULL,
    source VARCHAR(16) NOT NULL,
    recorder_id BIGINT NULL,
    device_id VARCHAR(64) NULL,
    is_abnormal BOOLEAN NOT NULL DEFAULT FALSE,
    abnormal_components VARCHAR(64) NULL,
    abnormal_directions VARCHAR(64) NULL,
    verified BOOLEAN NOT NULL DEFAULT FALSE,
    verified_by BIGINT NULL,
    verified_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_health_record PRIMARY KEY (id),
    CONSTRAINT uk_health_record_device UNIQUE (device_id, indicator_type, measured_at),
    CONSTRAINT fk_health_record_profile FOREIGN KEY (elderly_id) REFERENCES health_profile (elderly_id),
    CONSTRAINT fk_health_record_device FOREIGN KEY (device_id) REFERENCES health_device (device_id),
    CONSTRAINT ck_health_record_indicator CHECK (indicator_type IN ('BLOOD_PRESSURE', 'BLOOD_GLUCOSE', 'HEART_RATE', 'WEIGHT', 'SPO2')),
    CONSTRAINT ck_health_record_source CHECK (source IN ('SELF', 'FAMILY', 'DOCTOR', 'DEVICE')),
    CONSTRAINT ck_health_record_value_shape CHECK (
        (indicator_type = 'BLOOD_PRESSURE'
            AND systolic IS NOT NULL AND diastolic IS NOT NULL AND value_num IS NULL
            AND systolic > 0 AND diastolic > 0 AND systolic > diastolic)
        OR
        (indicator_type <> 'BLOOD_PRESSURE'
            AND value_num IS NOT NULL AND systolic IS NULL AND diastolic IS NULL)
    ),
    CONSTRAINT ck_health_record_actor CHECK (
        (source = 'DEVICE' AND device_id IS NOT NULL AND recorder_id IS NULL)
        OR
        (source <> 'DEVICE' AND device_id IS NULL AND recorder_id IS NOT NULL)
    ),
    INDEX idx_health_record_elderly_time (elderly_id, measured_at),
    INDEX idx_health_record_elderly_indicator_time (elderly_id, indicator_type, measured_at)
);

-- 4. 阈值规则：按指标分量保存；elderly_id 为 NULL 且 is_default=TRUE 表示系统默认阈值行，
--    elderly_id 非空且 is_default=FALSE 表示某老人的个性化阈值，读取时个性化优先、默认兜底。
CREATE TABLE IF NOT EXISTS health_threshold (
    id BIGINT NOT NULL AUTO_INCREMENT,
    elderly_id BIGINT NULL,
    indicator_type VARCHAR(32) NOT NULL,
    component VARCHAR(16) NOT NULL,
    lower_limit DECIMAL(8,1) NOT NULL,
    upper_limit DECIMAL(8,1) NOT NULL,
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    updated_by BIGINT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_health_threshold PRIMARY KEY (id),
    CONSTRAINT uk_health_threshold_personal UNIQUE (elderly_id, indicator_type, component),
    CONSTRAINT fk_health_threshold_profile FOREIGN KEY (elderly_id) REFERENCES health_profile (elderly_id),
    CONSTRAINT ck_health_threshold_indicator CHECK (indicator_type IN ('BLOOD_PRESSURE', 'BLOOD_GLUCOSE', 'HEART_RATE', 'WEIGHT', 'SPO2')),
    CONSTRAINT ck_health_threshold_component CHECK (component IN ('SYSTOLIC', 'DIASTOLIC', 'SINGLE')),
    CONSTRAINT ck_health_threshold_scope CHECK (
        (is_default = TRUE AND elderly_id IS NULL)
        OR
        (is_default = FALSE AND elderly_id IS NOT NULL)
    ),
    CONSTRAINT ck_health_threshold_range CHECK (lower_limit < upper_limit)
);

-- 5. 异常预警：一条异常记录至多一条预警；状态机 PENDING -> VIEWED -> HANDLED / IGNORED。
CREATE TABLE IF NOT EXISTS health_alert (
    id BIGINT NOT NULL AUTO_INCREMENT,
    record_id BIGINT NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    handle_note VARCHAR(500) NULL,
    handled_by BIGINT NULL,
    handled_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_health_alert PRIMARY KEY (id),
    CONSTRAINT uk_health_alert_record UNIQUE (record_id),
    CONSTRAINT fk_health_alert_record FOREIGN KEY (record_id) REFERENCES health_record (id),
    CONSTRAINT ck_health_alert_status CHECK (status IN ('PENDING', 'VIEWED', 'HANDLED', 'IGNORED')),
    CONSTRAINT ck_health_alert_terminal CHECK (
        (status IN ('PENDING', 'VIEWED') AND handle_note IS NULL AND handled_by IS NULL AND handled_at IS NULL)
        OR
        (status IN ('HANDLED', 'IGNORED') AND handle_note IS NOT NULL AND handled_by IS NOT NULL AND handled_at IS NOT NULL)
    ),
    INDEX idx_health_alert_status_time (status, created_at)
);

-- 6. 系统默认阈值种子：按分量独立上下限，等于边界视为正常。
--    说明：以下为课程演示默认值，不是医学诊断标准；是否调整需组内/医生确认。
--    使用 WHERE NOT EXISTS 保证重复执行不产生重复默认行。
INSERT INTO health_threshold (elderly_id, indicator_type, component, lower_limit, upper_limit, is_default)
SELECT NULL, 'BLOOD_PRESSURE', 'SYSTOLIC', 90.0, 140.0, TRUE FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM health_threshold
    WHERE elderly_id IS NULL AND indicator_type = 'BLOOD_PRESSURE' AND component = 'SYSTOLIC'
);

INSERT INTO health_threshold (elderly_id, indicator_type, component, lower_limit, upper_limit, is_default)
SELECT NULL, 'BLOOD_PRESSURE', 'DIASTOLIC', 60.0, 90.0, TRUE FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM health_threshold
    WHERE elderly_id IS NULL AND indicator_type = 'BLOOD_PRESSURE' AND component = 'DIASTOLIC'
);

INSERT INTO health_threshold (elderly_id, indicator_type, component, lower_limit, upper_limit, is_default)
SELECT NULL, 'BLOOD_GLUCOSE', 'SINGLE', 3.9, 7.8, TRUE FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM health_threshold
    WHERE elderly_id IS NULL AND indicator_type = 'BLOOD_GLUCOSE' AND component = 'SINGLE'
);

INSERT INTO health_threshold (elderly_id, indicator_type, component, lower_limit, upper_limit, is_default)
SELECT NULL, 'HEART_RATE', 'SINGLE', 60.0, 100.0, TRUE FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM health_threshold
    WHERE elderly_id IS NULL AND indicator_type = 'HEART_RATE' AND component = 'SINGLE'
);

INSERT INTO health_threshold (elderly_id, indicator_type, component, lower_limit, upper_limit, is_default)
SELECT NULL, 'WEIGHT', 'SINGLE', 35.0, 120.0, TRUE FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM health_threshold
    WHERE elderly_id IS NULL AND indicator_type = 'WEIGHT' AND component = 'SINGLE'
);

INSERT INTO health_threshold (elderly_id, indicator_type, component, lower_limit, upper_limit, is_default)
SELECT NULL, 'SPO2', 'SINGLE', 95.0, 100.0, TRUE FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM health_threshold
    WHERE elderly_id IS NULL AND indicator_type = 'SPO2' AND component = 'SINGLE'
);
