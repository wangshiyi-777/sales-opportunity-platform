-- ============================================================================
-- 渠道经营平台 增量脚本（2026-12-08，风险登记「概率 × 影响」）
--
-- 风险页的分数改成「概率 × 影响」两维人为打分后，这两个数要落库；
-- 没打分的项目按系统自动算的分展示，不影响存量数据。可重复执行。
-- ============================================================================
SET NAMES utf8mb4;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_opportunity ADD COLUMN risk_probability tinyint NULL COMMENT ''风险登记：发生概率 1~5，为空表示没人工打分'' AFTER win_probability',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_opportunity' AND column_name = 'risk_probability');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_opportunity ADD COLUMN risk_impact tinyint NULL COMMENT ''风险登记：影响大小 1~5，为空表示没人工打分'' AFTER risk_probability',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_opportunity' AND column_name = 'risk_impact');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
