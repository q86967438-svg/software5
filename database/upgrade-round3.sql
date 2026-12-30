-- Select the existing MySQL 8 development schema after backing it up.
-- An older MySQL install may have stopped before creating report tables.
SOURCE backend/src/main/resources/db/04_analysis.sql
SET @ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
    AND table_name='analysis_report' AND column_name='stat_snapshot' AND data_type='text'
), 'ALTER TABLE analysis_report MODIFY stat_snapshot MEDIUMTEXT NOT NULL', 'SELECT 1');
PREPARE expand_snapshot FROM @ddl;
EXECUTE expand_snapshot;
DEALLOCATE PREPARE expand_snapshot;

SET @ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE()
    AND table_name='health_record' AND index_name='idx_health_record_time'
), 'SELECT 1', 'CREATE INDEX idx_health_record_time ON health_record(elderly_id, measured_at, id)');
PREPARE health_index FROM @ddl;
EXECUTE health_index;
DEALLOCATE PREPARE health_index;
