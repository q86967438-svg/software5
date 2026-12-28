-- 请在单独的 MySQL 开发实例使用，勿连接生产库。
CREATE DATABASE IF NOT EXISTS eldercare CHARACTER SET utf8mb4;
USE eldercare;
-- 在项目根目录启动 mysql 客户端后执行 SOURCE database/init.sql
SOURCE backend/src/main/resources/db/01_user.sql
SOURCE backend/src/main/resources/db/02_health.sql
SOURCE backend/src/main/resources/db/03_message.sql
SOURCE backend/src/main/resources/db/04_analysis.sql
