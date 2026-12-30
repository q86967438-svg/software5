-- A · 用户与权限（按《设计规格说明书》表 3-2～3-5）
-- 兼容 MySQL 8 与 H2（MODE=MySQL; DATABASE_TO_LOWER=TRUE）；可重复执行；不含真实个人数据。

CREATE TABLE IF NOT EXISTS user_account (
    id BIGINT NOT NULL AUTO_INCREMENT,
    username VARCHAR(32) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    real_name VARCHAR(32) NOT NULL,
    phone VARCHAR(20) NOT NULL,
    role VARCHAR(16) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'ENABLED',
    must_change_password TINYINT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_user_account_username UNIQUE (username),
    CONSTRAINT ck_user_account_role CHECK (role IN ('ELDER', 'FAMILY', 'DOCTOR', 'ADMIN')),
    CONSTRAINT ck_user_account_status CHECK (status IN ('ENABLED', 'DISABLED')),
    CONSTRAINT ck_user_account_must_change CHECK (must_change_password IN (0, 1)),
    INDEX idx_user_account_role_status (role, status)
);

CREATE TABLE IF NOT EXISTS user_auth_token (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    access_token_hash CHAR(64) NOT NULL,
    access_expires_at DATETIME NOT NULL,
    refresh_token_hash CHAR(64) NOT NULL,
    refresh_expires_at DATETIME NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_user_auth_token_access UNIQUE (access_token_hash),
    CONSTRAINT uk_user_auth_token_refresh UNIQUE (refresh_token_hash),
    CONSTRAINT fk_user_auth_token_user FOREIGN KEY (user_id) REFERENCES user_account (id) ON DELETE CASCADE,
    CONSTRAINT ck_user_auth_token_expiry CHECK (refresh_expires_at >= access_expires_at),
    INDEX idx_user_auth_token_user (user_id)
);

CREATE TABLE IF NOT EXISTS relation_history (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    relation_type VARCHAR(10) NOT NULL,
    account_id BIGINT NOT NULL,
    elderly_id BIGINT NOT NULL,
    created_by BIGINT NOT NULL,
    created_at DATETIME NOT NULL,
    unbound_by BIGINT NOT NULL,
    unbound_at DATETIME NOT NULL,
    INDEX idx_relation_history (elderly_id, unbound_at)
);

CREATE TABLE IF NOT EXISTS doctor_elder_relation (
    id BIGINT NOT NULL AUTO_INCREMENT,
    doctor_id BIGINT NOT NULL,
    elderly_id BIGINT NOT NULL,
    created_by BIGINT NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_doctor_elder_relation UNIQUE (doctor_id, elderly_id),
    CONSTRAINT fk_doctor_elder_doctor FOREIGN KEY (doctor_id) REFERENCES user_account (id),
    CONSTRAINT fk_doctor_elder_elderly FOREIGN KEY (elderly_id) REFERENCES user_account (id),
    CONSTRAINT fk_doctor_elder_creator FOREIGN KEY (created_by) REFERENCES user_account (id),
    CONSTRAINT ck_doctor_elder_distinct CHECK (doctor_id <> elderly_id),
    INDEX idx_doctor_elder_relation_elderly (elderly_id)
);

CREATE TABLE IF NOT EXISTS family_elder_relation (
    id BIGINT NOT NULL AUTO_INCREMENT,
    family_id BIGINT NOT NULL,
    elderly_id BIGINT NOT NULL,
    created_by BIGINT NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_family_elder_relation UNIQUE (family_id, elderly_id),
    CONSTRAINT fk_family_elder_family FOREIGN KEY (family_id) REFERENCES user_account (id),
    CONSTRAINT fk_family_elder_elderly FOREIGN KEY (elderly_id) REFERENCES user_account (id),
    CONSTRAINT fk_family_elder_creator FOREIGN KEY (created_by) REFERENCES user_account (id),
    CONSTRAINT ck_family_elder_distinct CHECK (family_id <> elderly_id),
    INDEX idx_family_elder_relation_elderly (elderly_id)
);
