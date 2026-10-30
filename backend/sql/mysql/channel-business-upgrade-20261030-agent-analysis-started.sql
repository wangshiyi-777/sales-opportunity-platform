-- ========================================================================
-- 融光接入 · 深度分析编排：记下「这一组运行是什么时候开始的」
--   「AI 是怎么分析的」要只列出**本次**分析的各段运行。
--   运行按 conversation_id 前缀查，但同一个仓库反复分析时前缀相同，
--   所以用 started_at 把范围卡到本次；每次发起时重置。
--   幂等：重复执行安全。
-- ========================================================================

SET @ddl = (
  SELECT IF(
    EXISTS(
      SELECT 1 FROM information_schema.columns
      WHERE table_schema = DATABASE()
        AND table_name = 'channel_dev_agent_analysis'
        AND column_name = 'started_at'
    ),
    'SELECT ''channel_dev_agent_analysis.started_at 已存在，跳过'' AS note',
    'ALTER TABLE `channel_dev_agent_analysis`
       ADD COLUMN `started_at` datetime NULL COMMENT ''本次分析开始时间（各段运行按它圈定范围）'' AFTER `current_run_id`'
  )
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
