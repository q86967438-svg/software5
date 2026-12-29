-- C · 健康资讯与医患沟通（P2 系统设计建表语句）
-- 兼容 MySQL 8 与 H2（MODE=MySQL; DATABASE_TO_LOWER=TRUE）；可重复执行；不含演示/真实个人数据。
-- 设计说明见 docs/C/02-系统设计/设计规格说明书.md 第 3 节；跨模块引用（A 用户 / D 报告）均为逻辑外键，不建物理外键。

-- 1. 公告与健康知识表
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

-- 2. 双人会话表（user_a_id 为两端用户 ID 较小者，user_b_id 为较大者）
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

-- 3. 附件元数据表（文件保存在本地 uploads/message/，不存二进制）
CREATE TABLE IF NOT EXISTS file_asset (
    id BIGINT NOT NULL AUTO_INCREMENT,
    url VARCHAR(500) NOT NULL,
    original_name VARCHAR(255) NOT NULL,
    ext VARCHAR(20) NOT NULL,
    size BIGINT NOT NULL,
    uploader_id BIGINT NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_file_asset_url UNIQUE (url),
    CONSTRAINT ck_file_asset_size CHECK (size > 0),
    INDEX idx_file_asset_uploader (uploader_id, created_at)
);

-- 4. 聊天消息表（TEXT/IMAGE/VOICE；IMAGE/VOICE 通过 file_url 引用附件快照）
CREATE TABLE IF NOT EXISTS chat_message (
    id BIGINT NOT NULL AUTO_INCREMENT,
    session_id BIGINT NOT NULL,
    sender_id BIGINT NOT NULL,
    receiver_id BIGINT NOT NULL,
    msg_type VARCHAR(10) NOT NULL,
    content TEXT NULL,
    file_url VARCHAR(500) NULL,
    duration INT NULL,
    read_status TINYINT NOT NULL DEFAULT 0,
    read_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_chat_message_session FOREIGN KEY (session_id) REFERENCES chat_session (id),
    CONSTRAINT ck_chat_message_type CHECK (msg_type IN ('TEXT', 'IMAGE', 'VOICE')),
    CONSTRAINT ck_chat_message_read CHECK (read_status IN (0, 1)),
    CONSTRAINT ck_chat_message_payload CHECK (
        (msg_type = 'TEXT' AND content IS NOT NULL)
        OR (msg_type IN ('IMAGE', 'VOICE') AND file_url IS NOT NULL)
    ),
    CONSTRAINT ck_chat_message_duration CHECK (duration IS NULL OR duration > 0),
    INDEX idx_chat_message_session_time (session_id, created_at, id),
    INDEX idx_chat_message_receiver_read (receiver_id, read_status),
    INDEX idx_chat_message_unread_session (session_id, receiver_id, read_status)
);

-- 5. 报告通知表（D 模块推送健康报告时生成；按 report_id + receiver_id 幂等）
CREATE TABLE IF NOT EXISTS report_notice (
    id BIGINT NOT NULL AUTO_INCREMENT,
    notice_type VARCHAR(20) NOT NULL DEFAULT 'HEALTH_REPORT',
    report_id BIGINT NOT NULL,
    elder_id BIGINT NOT NULL,
    receiver_id BIGINT NOT NULL,
    title VARCHAR(120) NOT NULL,
    content VARCHAR(500) NOT NULL,
    send_status VARCHAR(20) NOT NULL DEFAULT 'SENT',
    fail_reason VARCHAR(255) NULL,
    read_status TINYINT NOT NULL DEFAULT 0,
    retry_count INT NOT NULL DEFAULT 0,
    sent_at DATETIME NULL,
    read_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_report_notice_report_receiver UNIQUE (report_id, receiver_id),
    CONSTRAINT ck_report_notice_send_status CHECK (send_status IN ('SENT', 'FAILED')),
    CONSTRAINT ck_report_notice_read CHECK (read_status IN (0, 1)),
    CONSTRAINT ck_report_notice_retry CHECK (retry_count >= 0),
    INDEX idx_report_notice_receiver_time (receiver_id, created_at),
    INDEX idx_report_notice_receiver_read (receiver_id, read_status)
);
