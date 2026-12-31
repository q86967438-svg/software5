-- =====================================================================
-- 02_health.sql · B 健康档案与监测模块（选题 10）
-- 设计稿位置：docs/B/02-系统设计/sql/02_health.sql
-- 约定：模块化单体同库不同表；B 表统一前缀 health_；跨模块 elderly_id /
--       recorder_id / verified_by / updated_by / handled_by 仅逻辑引用，
--       不建到 A 模块用户表的物理外键；B 模块内部关系按团队设计规格建物理外键。
-- 兼容：MySQL 8 与 H2 2.x（MODE=MySQL）；可重复执行；仅课程设计演示数据。
-- 说明：B 六张表（health_indicator、health_profile、health_device、health_record、
--       health_threshold、health_alert）结构与团队《设计规格说明书》3.3 节
--       表 3-6～表 3-11 对齐；异常仅存 abnormal_components，不设方向字段。
--       仅 3 条模块内物理外键：health_record.indicator_type / health_threshold.indicator_type
--       → health_indicator.indicator_type，health_alert.record_id → health_record.id；
--       其余跨表/跨模块引用为逻辑外键，由服务层校验。
-- 验证状态：已于本地 H2 2.3.232（MODE=MySQL）内存库连续执行两遍通过（指标 5 行、默认阈值 6 行、物理外键 3 条）；
--       尚未在 MySQL 8 实库或后端工程执行，待第 4 阶段联调验证。
-- =====================================================================

-- 1. 健康指标字典表（团队设计规格 6 表基线新增；预置 5 行指标元数据，非个人信息）
CREATE TABLE IF NOT EXISTS health_indicator (
    indicator_type   VARCHAR(32)   NOT NULL,
    name             VARCHAR(32)   NOT NULL,
    unit             VARCHAR(16)   NOT NULL,
    scale            TINYINT       NOT NULL,
    valid_min        DECIMAL(6, 1) NOT NULL,
    valid_max        DECIMAL(6, 1) NOT NULL,
    component_count  TINYINT       NOT NULL,
    CONSTRAINT pk_health_indicator PRIMARY KEY (indicator_type),
    CONSTRAINT ck_health_indicator_type CHECK (
        indicator_type IN ('BLOOD_PRESSURE', 'BLOOD_GLUCOSE', 'HEART_RATE', 'WEIGHT', 'SPO2')
    ),
    CONSTRAINT ck_health_indicator_scale CHECK (scale IN (0, 1)),
    CONSTRAINT ck_health_indicator_range CHECK (valid_max > valid_min),
    CONSTRAINT ck_health_indicator_component_count CHECK (component_count IN (1, 2))
);

-- 2. 老人健康档案表（elderly_id = A 模块 user_account.id，逻辑引用）
CREATE TABLE IF NOT EXISTS health_profile (
    elderly_id                BIGINT        NOT NULL,
    gender                    VARCHAR(8)    NULL,
    birth_date                DATE          NULL,
    medical_history           VARCHAR(1000) NULL,
    allergy                   VARCHAR(500)  NULL,
    emergency_contact_name    VARCHAR(32)   NULL,
    emergency_contact_phone   VARCHAR(20)   NULL,
    updated_by                BIGINT        NULL,
    version                   INT           NOT NULL DEFAULT 0,
    created_at                DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at                DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_health_profile PRIMARY KEY (elderly_id),
    CONSTRAINT ck_health_profile_gender CHECK (gender IS NULL OR gender IN ('MALE', 'FEMALE'))
);

-- 3. 模拟设备绑定表（支撑设备凭证上报；本期演示用幂等种子，无维护界面）
CREATE TABLE IF NOT EXISTS health_device (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    device_id   VARCHAR(64)  NOT NULL,
    elderly_id  BIGINT       NOT NULL,
    token_hash  CHAR(64)     NOT NULL,
    status      VARCHAR(16)  NOT NULL DEFAULT 'ENABLED',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_health_device PRIMARY KEY (id),
    CONSTRAINT uk_health_device_device_id UNIQUE (device_id),
    CONSTRAINT ck_health_device_status CHECK (status IN ('ENABLED', 'DISABLED'))
);

-- 4. 健康记录表（四类来源统一存储；人员来源 device_id 为空，设备来源 recorder_id 为空）
CREATE TABLE IF NOT EXISTS health_record (
    id                   BIGINT        NOT NULL AUTO_INCREMENT,
    elderly_id           BIGINT        NOT NULL,
    indicator_type       VARCHAR(32)   NOT NULL,
    systolic             SMALLINT      NULL,
    diastolic            SMALLINT      NULL,
    value_num            DECIMAL(6, 1) NULL,
    unit                 VARCHAR(16)   NOT NULL,
    measured_at          DATETIME      NOT NULL,
    source               VARCHAR(16)   NOT NULL,
    recorder_id          BIGINT        NULL,
    device_id            VARCHAR(64)   NULL,
    is_abnormal          TINYINT       NOT NULL DEFAULT 0,
    abnormal_components  VARCHAR(32)   NULL,
    verified             TINYINT       NOT NULL DEFAULT 0,
    verified_by          BIGINT        NULL,
    verified_at          DATETIME      NULL,
    created_at           DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_health_record_query (elderly_id, indicator_type, measured_at),
    CONSTRAINT pk_health_record PRIMARY KEY (id),
    CONSTRAINT uk_health_record_device UNIQUE (device_id, indicator_type, measured_at),
    CONSTRAINT fk_health_record_indicator FOREIGN KEY (indicator_type)
        REFERENCES health_indicator (indicator_type),
    CONSTRAINT ck_health_record_source CHECK (source IN ('SELF', 'FAMILY', 'DOCTOR', 'DEVICE')),
    CONSTRAINT ck_health_record_abnormal CHECK (is_abnormal IN (0, 1)),
    CONSTRAINT ck_health_record_verified CHECK (verified IN (0, 1)),
    CONSTRAINT ck_health_record_value_shape CHECK (
        (indicator_type = 'BLOOD_PRESSURE'
            AND systolic IS NOT NULL AND diastolic IS NOT NULL
            AND value_num IS NULL)
        OR
        (indicator_type <> 'BLOOD_PRESSURE'
            AND value_num IS NOT NULL
            AND systolic IS NULL AND diastolic IS NULL)
    ),
    CONSTRAINT ck_health_record_actor CHECK (
        (source = 'DEVICE' AND recorder_id IS NULL AND device_id IS NOT NULL)
        OR
        (source IN ('SELF', 'FAMILY', 'DOCTOR')
            AND recorder_id IS NOT NULL AND device_id IS NULL)
    ),
    CONSTRAINT ck_health_record_verified_fields CHECK (
        (verified = 0 AND verified_by IS NULL AND verified_at IS NULL)
        OR
        (verified = 1 AND verified_by IS NOT NULL AND verified_at IS NOT NULL)
    ),
    CONSTRAINT ck_health_record_abnormal_fields CHECK (
        (is_abnormal = 0 AND abnormal_components IS NULL)
        OR
        (is_abnormal = 1 AND abnormal_components IS NOT NULL AND abnormal_components <> '')
    )
);

-- 5. 阈值规则表（elderly_id = 0 表示系统默认阈值；> 0 为针对某老人的个性化阈值）
CREATE TABLE IF NOT EXISTS health_threshold (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    elderly_id      BIGINT        NOT NULL DEFAULT 0,
    indicator_type  VARCHAR(32)   NOT NULL,
    component       VARCHAR(16)   NOT NULL,
    lower_limit     DECIMAL(6, 1) NOT NULL,
    upper_limit     DECIMAL(6, 1) NOT NULL,
    updated_by      BIGINT        NULL,
    updated_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_health_threshold PRIMARY KEY (id),
    CONSTRAINT uk_health_threshold UNIQUE (elderly_id, indicator_type, component),
    CONSTRAINT fk_health_threshold_indicator FOREIGN KEY (indicator_type)
        REFERENCES health_indicator (indicator_type),
    CONSTRAINT ck_health_threshold_component CHECK (component IN ('SYSTOLIC', 'DIASTOLIC', 'SINGLE')),
    CONSTRAINT ck_health_threshold_elderly CHECK (elderly_id >= 0),
    CONSTRAINT ck_health_threshold_range CHECK (upper_limit > lower_limit)
);

-- 6. 异常预警表（一条异常记录至多一条预警；冗余 elderly_id / indicator_type / abnormal_components 便于筛选与展示）
CREATE TABLE IF NOT EXISTS health_alert (
    id                  BIGINT       NOT NULL AUTO_INCREMENT,
    record_id           BIGINT       NOT NULL,
    elderly_id          BIGINT       NOT NULL,
    indicator_type      VARCHAR(32)  NOT NULL,
    abnormal_components VARCHAR(32)  NULL,
    status              VARCHAR(16)  NOT NULL DEFAULT 'PENDING',
    handle_note         VARCHAR(500) NULL,
    viewed_at           DATETIME     NULL,
    handled_by          BIGINT       NULL,
    handled_at          DATETIME     NULL,
    created_at          DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_health_alert_elderly_status (elderly_id, status, created_at),
    CONSTRAINT pk_health_alert PRIMARY KEY (id),
    CONSTRAINT uk_health_alert_record UNIQUE (record_id),
    CONSTRAINT fk_health_alert_record FOREIGN KEY (record_id)
        REFERENCES health_record (id),
    CONSTRAINT ck_health_alert_status CHECK (status IN ('PENDING', 'VIEWED', 'HANDLED', 'IGNORED')),
    CONSTRAINT ck_health_alert_viewed CHECK (
        (status = 'PENDING' AND viewed_at IS NULL)
        OR
        (status IN ('VIEWED', 'HANDLED', 'IGNORED') AND viewed_at IS NOT NULL)
    ),
    CONSTRAINT ck_health_alert_terminal CHECK (
        (status IN ('PENDING', 'VIEWED')
            AND handle_note IS NULL AND handled_by IS NULL AND handled_at IS NULL)
        OR
        (status IN ('HANDLED', 'IGNORED')
            AND handle_note IS NOT NULL AND handled_by IS NOT NULL AND handled_at IS NOT NULL)
    )
);

-- =====================================================================
-- 字典种子：5 类指标元数据（课程演示口径，非医学诊断标准）
-- 说明：血压分量合理范围不同（收缩压 60~260、舒张压 30~160），字典仅存
--       指标整体范围（30~260）与分量数 2，分量级校验由应用层 HealthIndicator 细化；
--       该细化口径列入待组内确认事项，不作为已评审结论。
-- =====================================================================
INSERT INTO health_indicator (indicator_type, name, unit, scale, valid_min, valid_max, component_count)
SELECT 'BLOOD_PRESSURE', '血压', 'mmHg', 0, 30.0, 260.0, 2
WHERE NOT EXISTS (SELECT 1 FROM health_indicator WHERE indicator_type = 'BLOOD_PRESSURE');

INSERT INTO health_indicator (indicator_type, name, unit, scale, valid_min, valid_max, component_count)
SELECT 'BLOOD_GLUCOSE', '血糖', 'mmol/L', 1, 1.0, 35.0, 1
WHERE NOT EXISTS (SELECT 1 FROM health_indicator WHERE indicator_type = 'BLOOD_GLUCOSE');

INSERT INTO health_indicator (indicator_type, name, unit, scale, valid_min, valid_max, component_count)
SELECT 'HEART_RATE', '心率', '次/分', 0, 30.0, 220.0, 1
WHERE NOT EXISTS (SELECT 1 FROM health_indicator WHERE indicator_type = 'HEART_RATE');

INSERT INTO health_indicator (indicator_type, name, unit, scale, valid_min, valid_max, component_count)
SELECT 'WEIGHT', '体重', 'kg', 1, 2.0, 300.0, 1
WHERE NOT EXISTS (SELECT 1 FROM health_indicator WHERE indicator_type = 'WEIGHT');

INSERT INTO health_indicator (indicator_type, name, unit, scale, valid_min, valid_max, component_count)
SELECT 'SPO2', '血氧', '%', 0, 50.0, 100.0, 1
WHERE NOT EXISTS (SELECT 1 FROM health_indicator WHERE indicator_type = 'SPO2');

-- =====================================================================
-- 默认阈值种子：elderly_id = 0（系统默认，共 6 条分量规则）
-- 仅为课程演示值，不是医学标准；等于边界值判定为正常。
-- =====================================================================
INSERT INTO health_threshold (elderly_id, indicator_type, component, lower_limit, upper_limit)
SELECT 0, 'BLOOD_PRESSURE', 'SYSTOLIC', 90.0, 140.0
WHERE NOT EXISTS (
    SELECT 1 FROM health_threshold
    WHERE elderly_id = 0 AND indicator_type = 'BLOOD_PRESSURE' AND component = 'SYSTOLIC'
);

INSERT INTO health_threshold (elderly_id, indicator_type, component, lower_limit, upper_limit)
SELECT 0, 'BLOOD_PRESSURE', 'DIASTOLIC', 60.0, 90.0
WHERE NOT EXISTS (
    SELECT 1 FROM health_threshold
    WHERE elderly_id = 0 AND indicator_type = 'BLOOD_PRESSURE' AND component = 'DIASTOLIC'
);

INSERT INTO health_threshold (elderly_id, indicator_type, component, lower_limit, upper_limit)
SELECT 0, 'BLOOD_GLUCOSE', 'SINGLE', 3.9, 7.8
WHERE NOT EXISTS (
    SELECT 1 FROM health_threshold
    WHERE elderly_id = 0 AND indicator_type = 'BLOOD_GLUCOSE' AND component = 'SINGLE'
);

INSERT INTO health_threshold (elderly_id, indicator_type, component, lower_limit, upper_limit)
SELECT 0, 'HEART_RATE', 'SINGLE', 60.0, 100.0
WHERE NOT EXISTS (
    SELECT 1 FROM health_threshold
    WHERE elderly_id = 0 AND indicator_type = 'HEART_RATE' AND component = 'SINGLE'
);

INSERT INTO health_threshold (elderly_id, indicator_type, component, lower_limit, upper_limit)
SELECT 0, 'WEIGHT', 'SINGLE', 35.0, 120.0
WHERE NOT EXISTS (
    SELECT 1 FROM health_threshold
    WHERE elderly_id = 0 AND indicator_type = 'WEIGHT' AND component = 'SINGLE'
);

INSERT INTO health_threshold (elderly_id, indicator_type, component, lower_limit, upper_limit)
SELECT 0, 'SPO2', 'SINGLE', 95.0, 100.0
WHERE NOT EXISTS (
    SELECT 1 FROM health_threshold
    WHERE elderly_id = 0 AND indicator_type = 'SPO2' AND component = 'SINGLE'
);
