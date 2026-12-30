-- Existing MySQL 8 databases only. Back up the development database first.
-- No historical direction is inferred from today's settings.
-- Select the existing development schema before running this script.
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

SET @ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'health_record' AND column_name = 'abnormal_details'
), 'SELECT 1', 'ALTER TABLE health_record ADD COLUMN abnormal_details VARCHAR(255) NULL AFTER abnormal_components');
PREPARE round2_upgrade FROM @ddl;
EXECUTE round2_upgrade;
DEALLOCATE PREPARE round2_upgrade;

SET @ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'chat_message' AND index_name = 'idx_chat_message_cursor'
), 'SELECT 1', 'CREATE INDEX idx_chat_message_cursor ON chat_message (session_id, id)');
PREPARE cursor_upgrade FROM @ddl;
EXECUTE cursor_upgrade;
DEALLOCATE PREPARE cursor_upgrade;
