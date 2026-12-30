-- B · 健康监测（按《设计规格说明书》表 3-6～3-11）
-- 兼容 MySQL 8 与 H2（MODE=MySQL; DATABASE_TO_LOWER=TRUE）；可重复执行；不含真实个人数据。

CREATE TABLE IF NOT EXISTS health_indicator (
    indicator_type VARCHAR(32) NOT NULL,
    name VARCHAR(32) NOT NULL,
    unit VARCHAR(16) NOT NULL,
    scale TINYINT NOT NULL,
    valid_min DECIMAL(6,1) NOT NULL,
    valid_max DECIMAL(6,1) NOT NULL,
    component_count TINYINT NOT NULL,
    PRIMARY KEY (indicator_type),
    CONSTRAINT ck_health_indicator_type CHECK (indicator_type IN ('BLOOD_PRESSURE', 'BLOOD_GLUCOSE', 'HEART_RATE', 'WEIGHT', 'SPO2')),
    CONSTRAINT ck_health_indicator_scale CHECK (scale IN (0, 1)),
    CONSTRAINT ck_health_indicator_valid CHECK (valid_max > valid_min),
    CONSTRAINT ck_health_indicator_count CHECK (component_count IN (1, 2))
);

INSERT INTO health_indicator (indicator_type, name, unit, scale, valid_min, valid_max, component_count)
SELECT 'BLOOD_PRESSURE', '血压', 'mmHg', 0, 30.0, 260.0, 2 WHERE NOT EXISTS (SELECT 1 FROM health_indicator WHERE indicator_type = 'BLOOD_PRESSURE');
INSERT INTO health_indicator (indicator_type, name, unit, scale, valid_min, valid_max, component_count)
SELECT 'BLOOD_GLUCOSE', '血糖', 'mmol/L', 1, 1.0, 35.0, 1 WHERE NOT EXISTS (SELECT 1 FROM health_indicator WHERE indicator_type = 'BLOOD_GLUCOSE');
INSERT INTO health_indicator (indicator_type, name, unit, scale, valid_min, valid_max, component_count)
SELECT 'HEART_RATE', '心率', '次/分', 0, 30.0, 220.0, 1 WHERE NOT EXISTS (SELECT 1 FROM health_indicator WHERE indicator_type = 'HEART_RATE');
INSERT INTO health_indicator (indicator_type, name, unit, scale, valid_min, valid_max, component_count)
SELECT 'WEIGHT', '体重', 'kg', 1, 2.0, 300.0, 1 WHERE NOT EXISTS (SELECT 1 FROM health_indicator WHERE indicator_type = 'WEIGHT');
INSERT INTO health_indicator (indicator_type, name, unit, scale, valid_min, valid_max, component_count)
SELECT 'SPO2', '血氧', '%', 0, 50.0, 100.0, 1 WHERE NOT EXISTS (SELECT 1 FROM health_indicator WHERE indicator_type = 'SPO2');

CREATE TABLE IF NOT EXISTS health_profile (
    elderly_id BIGINT NOT NULL,
    gender VARCHAR(8) NULL,
    birth_date DATE NULL,
    medical_history VARCHAR(1000) NULL,
    allergy VARCHAR(500) NULL,
    emergency_contact_name VARCHAR(32) NULL,
    emergency_contact_phone VARCHAR(20) NULL,
    updated_by BIGINT NULL,
    version INT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (elderly_id),
    CONSTRAINT ck_health_profile_gender CHECK (gender IS NULL OR gender IN ('MALE', 'FEMALE'))
);

CREATE TABLE IF NOT EXISTS health_device (
    id BIGINT NOT NULL AUTO_INCREMENT,
    device_id VARCHAR(64) NOT NULL,
    elderly_id BIGINT NOT NULL,
    token_hash CHAR(64) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'ENABLED',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_health_device_id UNIQUE (device_id),
    CONSTRAINT ck_health_device_status CHECK (status IN ('ENABLED', 'DISABLED'))
);

CREATE TABLE IF NOT EXISTS health_record (
    id BIGINT NOT NULL AUTO_INCREMENT,
    elderly_id BIGINT NOT NULL,
    indicator_type VARCHAR(32) NOT NULL,
    systolic SMALLINT NULL,
    diastolic SMALLINT NULL,
    value_num DECIMAL(6,1) NULL,
    unit VARCHAR(16) NOT NULL,
    measured_at DATETIME NOT NULL,
    source VARCHAR(16) NOT NULL,
    recorder_id BIGINT NULL,
    device_id VARCHAR(64) NULL,
    is_abnormal TINYINT NOT NULL CHECK (is_abnormal IN (0, 1)),
    abnormal_components VARCHAR(32) NULL,
    abnormal_details VARCHAR(255) NULL,
    verified TINYINT NOT NULL DEFAULT 0 CHECK (verified IN (0, 1)),
    verified_by BIGINT NULL,
    verified_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_health_record_indicator FOREIGN KEY (indicator_type) REFERENCES health_indicator (indicator_type),
    CONSTRAINT fk_health_record_device FOREIGN KEY (device_id) REFERENCES health_device (device_id),
    CONSTRAINT uk_health_record_device UNIQUE (device_id, indicator_type, measured_at),
    CONSTRAINT ck_health_record_source CHECK (source IN ('SELF', 'FAMILY', 'DOCTOR', 'DEVICE')),
    CONSTRAINT ck_health_record_shape CHECK (
        (indicator_type = 'BLOOD_PRESSURE' AND systolic IS NOT NULL AND diastolic IS NOT NULL AND value_num IS NULL AND systolic > diastolic)
        OR (indicator_type <> 'BLOOD_PRESSURE' AND systolic IS NULL AND diastolic IS NULL AND value_num IS NOT NULL)
    ),
    CONSTRAINT ck_health_record_origin CHECK (
        (source = 'DEVICE' AND device_id IS NOT NULL AND recorder_id IS NULL)
        OR (source <> 'DEVICE' AND device_id IS NULL AND recorder_id IS NOT NULL)
    ),
    INDEX idx_health_record_time (elderly_id, measured_at, id),
    INDEX idx_health_record_query (elderly_id, indicator_type, measured_at)
);

CREATE TABLE IF NOT EXISTS health_threshold (
    id BIGINT NOT NULL AUTO_INCREMENT,
    elderly_id BIGINT NOT NULL DEFAULT 0,
    indicator_type VARCHAR(32) NOT NULL,
    component VARCHAR(16) NOT NULL,
    lower_limit DECIMAL(6,1) NOT NULL,
    upper_limit DECIMAL(6,1) NOT NULL,
    updated_by BIGINT NULL,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_health_threshold UNIQUE (elderly_id, indicator_type, component),
    CONSTRAINT fk_health_threshold_indicator FOREIGN KEY (indicator_type) REFERENCES health_indicator (indicator_type),
    CONSTRAINT ck_health_threshold_component CHECK (component IN ('SYSTOLIC', 'DIASTOLIC', 'SINGLE')),
    CONSTRAINT ck_health_threshold_range CHECK (upper_limit > lower_limit)
);

-- 系统默认阈值（elderly_id = 0）
INSERT INTO health_threshold (elderly_id, indicator_type, component, lower_limit, upper_limit, updated_by)
SELECT 0, 'BLOOD_PRESSURE', 'SYSTOLIC', 90.0, 140.0, NULL WHERE NOT EXISTS (SELECT 1 FROM health_threshold WHERE elderly_id = 0 AND indicator_type = 'BLOOD_PRESSURE' AND component = 'SYSTOLIC');
INSERT INTO health_threshold (elderly_id, indicator_type, component, lower_limit, upper_limit, updated_by)
SELECT 0, 'BLOOD_PRESSURE', 'DIASTOLIC', 60.0, 90.0, NULL WHERE NOT EXISTS (SELECT 1 FROM health_threshold WHERE elderly_id = 0 AND indicator_type = 'BLOOD_PRESSURE' AND component = 'DIASTOLIC');
INSERT INTO health_threshold (elderly_id, indicator_type, component, lower_limit, upper_limit, updated_by)
SELECT 0, 'BLOOD_GLUCOSE', 'SINGLE', 3.9, 6.1, NULL WHERE NOT EXISTS (SELECT 1 FROM health_threshold WHERE elderly_id = 0 AND indicator_type = 'BLOOD_GLUCOSE' AND component = 'SINGLE');
INSERT INTO health_threshold (elderly_id, indicator_type, component, lower_limit, upper_limit, updated_by)
SELECT 0, 'HEART_RATE', 'SINGLE', 60.0, 100.0, NULL WHERE NOT EXISTS (SELECT 1 FROM health_threshold WHERE elderly_id = 0 AND indicator_type = 'HEART_RATE' AND component = 'SINGLE');
INSERT INTO health_threshold (elderly_id, indicator_type, component, lower_limit, upper_limit, updated_by)
SELECT 0, 'WEIGHT', 'SINGLE', 30.0, 150.0, NULL WHERE NOT EXISTS (SELECT 1 FROM health_threshold WHERE elderly_id = 0 AND indicator_type = 'WEIGHT' AND component = 'SINGLE');
INSERT INTO health_threshold (elderly_id, indicator_type, component, lower_limit, upper_limit, updated_by)
SELECT 0, 'SPO2', 'SINGLE', 95.0, 100.0, NULL WHERE NOT EXISTS (SELECT 1 FROM health_threshold WHERE elderly_id = 0 AND indicator_type = 'SPO2' AND component = 'SINGLE');

CREATE TABLE IF NOT EXISTS health_alert (
    id BIGINT NOT NULL AUTO_INCREMENT,
    record_id BIGINT NOT NULL,
    elderly_id BIGINT NOT NULL,
    indicator_type VARCHAR(32) NOT NULL,
    abnormal_components VARCHAR(32) NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    handle_note VARCHAR(500) NULL,
    viewed_at DATETIME NULL,
    handled_by BIGINT NULL,
    handled_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_health_alert_record UNIQUE (record_id),
    CONSTRAINT fk_health_alert_record FOREIGN KEY (record_id) REFERENCES health_record (id),
    CONSTRAINT ck_health_alert_status CHECK (status IN ('PENDING', 'VIEWED', 'HANDLED', 'IGNORED')),
    INDEX idx_health_alert_elderly_status (elderly_id, status, created_at)
);
