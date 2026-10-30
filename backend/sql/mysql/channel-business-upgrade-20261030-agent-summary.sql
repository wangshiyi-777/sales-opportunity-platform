-- ========================================================================
-- 融光接入 · 深度分析编排：汇总报告单独存一列 + 队列状态
--   1) summary_json：原来汇总会把 reports_json（各模块报告）整列覆盖掉，
--      汇总一完成模块报告就没了；拆成单独一列。
--   2) status 增加 queued / paused / cancelled：全量深度分析的排队、暂停、继续、取消。
--      （status 是 varchar，不用改结构，只是取值变多）
--   幂等：重复执行安全。
-- ========================================================================

SET @ddl = (
  SELECT IF(
    EXISTS(
      SELECT 1 FROM information_schema.columns
      WHERE table_schema = DATABASE()
        AND table_name = 'channel_dev_agent_analysis'
        AND column_name = 'summary_json'
    ),
    'SELECT ''channel_dev_agent_analysis.summary_json 已存在，跳过'' AS note',
    'ALTER TABLE `channel_dev_agent_analysis`
       ADD COLUMN `summary_json` json NULL COMMENT ''汇总报告（系统报告）'' AFTER `reports_json`'
  )
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
