-- C · 资讯与沟通（按《设计规格说明书》表 3-12～3-16）
-- 兼容 MySQL 8 与 H2（MODE=MySQL; DATABASE_TO_LOWER=TRUE）；可重复执行；不含真实个人数据。

CREATE TABLE IF NOT EXISTS announcement (
    id BIGINT NOT NULL AUTO_INCREMENT,
    title VARCHAR(120) NOT NULL,
    category VARCHAR(20) NOT NULL,
    content TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    author_id BIGINT NOT NULL,
    view_count INT NOT NULL DEFAULT 0,
    publish_time DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT ck_announcement_category CHECK (category IN ('NOTICE', 'KNOWLEDGE')),
    CONSTRAINT ck_announcement_status CHECK (status IN ('DRAFT', 'PUBLISHED')),
    CONSTRAINT ck_announcement_view_count CHECK (view_count >= 0),
    CONSTRAINT ck_announcement_deleted CHECK (deleted IN (0, 1)),
    INDEX idx_announcement_list (status, deleted, category, created_at)
);

CREATE TABLE IF NOT EXISTS file_asset (
    id BIGINT NOT NULL AUTO_INCREMENT,
    storage_name VARCHAR(64) NOT NULL,
    original_name VARCHAR(255) NOT NULL,
    ext VARCHAR(10) NOT NULL,
    media_type VARCHAR(10) NOT NULL,
    size_bytes BIGINT NOT NULL,
    uploader_id BIGINT NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_file_asset_storage UNIQUE (storage_name),
    CONSTRAINT ck_file_asset_media_type CHECK (media_type IN ('IMAGE', 'VOICE')),
    CONSTRAINT ck_file_asset_size CHECK (size_bytes > 0 AND size_bytes <= 20971520),
    INDEX idx_file_asset_uploader (uploader_id, created_at)
);

CREATE TABLE IF NOT EXISTS chat_session (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_a_id BIGINT NOT NULL,
    user_b_id BIGINT NOT NULL,
    last_message_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_chat_session_users UNIQUE (user_a_id, user_b_id),
    CONSTRAINT ck_chat_session_user_order CHECK (user_a_id < user_b_id),
    INDEX idx_chat_session_last_message (last_message_at)
);

CREATE TABLE IF NOT EXISTS chat_message (
    id BIGINT NOT NULL AUTO_INCREMENT,
    session_id BIGINT NOT NULL,
    sender_id BIGINT NOT NULL,
    receiver_id BIGINT NOT NULL,
    msg_type VARCHAR(10) NOT NULL,
    content TEXT NULL,
    file_id BIGINT NULL,
    duration INT NULL,
    read_status TINYINT NOT NULL DEFAULT 0,
    read_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_chat_message_session FOREIGN KEY (session_id) REFERENCES chat_session (id),
    CONSTRAINT fk_chat_message_file FOREIGN KEY (file_id) REFERENCES file_asset (id),
    CONSTRAINT ck_chat_message_type CHECK (msg_type IN ('TEXT', 'IMAGE', 'VOICE')),
    CONSTRAINT ck_chat_message_read CHECK (read_status IN (0, 1)),
    CONSTRAINT ck_chat_message_distinct CHECK (sender_id <> receiver_id),
    CONSTRAINT ck_chat_message_payload CHECK (
        (msg_type = 'TEXT' AND content IS NOT NULL)
        OR (msg_type IN ('IMAGE', 'VOICE') AND file_id IS NOT NULL)
    ),
    CONSTRAINT ck_chat_message_duration CHECK (duration IS NULL OR duration > 0),
    INDEX idx_chat_message_cursor (session_id, id),
    INDEX idx_chat_message_session_time (session_id, created_at, id),
    INDEX idx_chat_message_receiver_read (receiver_id, read_status)
);

CREATE TABLE IF NOT EXISTS report_notice (
    id BIGINT NOT NULL AUTO_INCREMENT,
    notice_type VARCHAR(20) NOT NULL DEFAULT 'HEALTH_REPORT',
    report_id BIGINT NOT NULL,
    push_record_id BIGINT NOT NULL,
    elderly_id BIGINT NOT NULL,
    receiver_id BIGINT NOT NULL,
    title VARCHAR(120) NOT NULL,
    summary VARCHAR(500) NOT NULL,
    send_status VARCHAR(20) NOT NULL DEFAULT 'SENT',
    fail_reason VARCHAR(255) NULL,
    read_status TINYINT NOT NULL DEFAULT 0,
    read_at DATETIME NULL,
    retry_count INT NOT NULL DEFAULT 0,
    sent_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_report_notice_report_receiver UNIQUE (report_id, receiver_id),
    CONSTRAINT uk_report_notice_push UNIQUE (push_record_id),
    CONSTRAINT ck_report_notice_send_status CHECK (send_status IN ('SENT', 'FAILED')),
    CONSTRAINT ck_report_notice_read CHECK (read_status IN (0, 1)),
    CONSTRAINT ck_report_notice_retry CHECK (retry_count >= 0),
    INDEX idx_report_notice_receiver_read (receiver_id, read_status)
);
