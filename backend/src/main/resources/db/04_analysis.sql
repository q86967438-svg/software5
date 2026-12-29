-- D · 趋势分析与报告（按《设计规格说明书》表 3-17～3-19）
-- 兼容 MySQL 8 与 H2（MODE=MySQL; DATABASE_TO_LOWER=TRUE）；可重复执行；不含真实个人数据。

CREATE TABLE IF NOT EXISTS analysis_report (
    report_id BIGINT NOT NULL AUTO_INCREMENT,
    elderly_id BIGINT NOT NULL,
    doctor_id BIGINT NOT NULL,
    period_start DATE NOT NULL,
    period_end DATE NOT NULL,
    stat_snapshot TEXT NOT NULL,
    threshold_snapshot TEXT NOT NULL,
    advice VARCHAR(2000) NULL,
    status VARCHAR(16) NOT NULL,
    version INT NOT NULL DEFAULT 0,
    corrects_report_id BIGINT NULL,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    published_at DATETIME(3) NULL,
    PRIMARY KEY (report_id),
    CONSTRAINT fk_report_corrects FOREIGN KEY (corrects_report_id) REFERENCES analysis_report (report_id),
    CONSTRAINT ck_report_period CHECK (period_end >= period_start),
    CONSTRAINT ck_report_status CHECK (status IN ('DRAFT', 'PUBLISHED')),
    CONSTRAINT ck_report_corrects_self CHECK (corrects_report_id IS NULL OR corrects_report_id <> report_id),
    INDEX idx_report_doctor (doctor_id, updated_at),
    INDEX idx_report_elderly (elderly_id, status, published_at)
);

CREATE TABLE IF NOT EXISTS analysis_report_push (
    id BIGINT NOT NULL AUTO_INCREMENT,
    report_id BIGINT NOT NULL,
    receiver_id BIGINT NOT NULL,
    push_status VARCHAR(12) NOT NULL,
    notice_id BIGINT NULL,
    fail_reason VARCHAR(255) NULL,
    attempts INT NOT NULL DEFAULT 1,
    attempted_at DATETIME(3) NOT NULL,
    sent_at DATETIME(3) NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_push_receiver UNIQUE (report_id, receiver_id),
    CONSTRAINT uk_push_notice UNIQUE (notice_id),
    CONSTRAINT fk_push_report FOREIGN KEY (report_id) REFERENCES analysis_report (report_id),
    CONSTRAINT ck_push_status CHECK (push_status IN ('PENDING', 'SENT', 'FAILED')),
    INDEX idx_push_inbox (receiver_id, push_status, sent_at)
);

CREATE TABLE IF NOT EXISTS analysis_report_read (
    report_id BIGINT NOT NULL,
    reader_id BIGINT NOT NULL,
    first_read_at DATETIME(3) NOT NULL,
    PRIMARY KEY (report_id, reader_id),
    CONSTRAINT fk_report_read_report FOREIGN KEY (report_id) REFERENCES analysis_report (report_id)
);