-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-11-04，研发侧收尾）
--
-- 适用：已执行过 channel-business-upgrade-20261103.sql 的环境。可重复执行。
--
-- 内容：
--   1. channel_dev_run_log 的 type 约束加上 default_branch_backfill
--      （批量回填老仓库的空默认分支；不加这条，回填会在写运行记录时报约束错误）
--   2. 说明：channel_ai_call_log / channel_ai_breaker 的 model_id 现在统一指 afv_ai_model.id
--      （业务只认「供应商与模型」页面的配置），不需要改表结构；余额查询已下线。
-- ============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 1. 运行记录的 type 加上 default_branch_backfill
-- ---------------------------------------------------------------------------
SET @ddl = (SELECT IF(COUNT(*) > 0,
    'ALTER TABLE channel_dev_run_log DROP CHECK ck_dev_run_log_type', 'SELECT 1')
  FROM information_schema.table_constraints WHERE table_schema=DATABASE()
    AND table_name='channel_dev_run_log' AND constraint_name='ck_dev_run_log_type');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_run_log ADD CONSTRAINT ck_dev_run_log_type CHECK (type IN (''catalog_sync'',''commit_sync'',''analysis'',''deep_analysis'',''suggest'',''review'',''scope_check'',''default_branch_backfill'',''attach'',''detach'',''shelve'',''ignore'',''restore'',''set_internal'',''batch_confirm'',''handle_issue'',''handle_concern'',''view_raw'',''update_setting'',''test_connection'',''pull_code'',''clean'',''operation''))',
    'SELECT 1') FROM information_schema.table_constraints WHERE table_schema=DATABASE()
    AND table_name='channel_dev_run_log' AND constraint_name='ck_dev_run_log_type');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
