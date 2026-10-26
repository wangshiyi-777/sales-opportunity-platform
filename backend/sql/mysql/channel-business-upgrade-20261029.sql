-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-10-29，研发闭环第一期：项目接上真实数据）
--
-- 适用：已执行过 channel-business-upgrade-20261028.sql 的环境。可重复执行。
-- 执行：mysql --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261029.sql
--
-- 内容：
--   1. channel_project 加列：need_dev 是否定开、internal 是否内部项目、dev_status_text 公司进展原文、source 来源
--   2. channel_project.opportunity_id / baseline_solution_version_id 允许为空（内部项目、Excel 自动建的项目没有方案）
--      并加约束「只有内部项目才能没有商机」
--   3. 提醒规则扩展：accepted_not_invoiced（验收了未开票）
-- ============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 1. channel_project 加列
-- ---------------------------------------------------------------------------
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_project ADD COLUMN need_dev bit(1) NOT NULL DEFAULT b''0'' COMMENT ''是否定开（要写代码）''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_project' AND column_name = 'need_dev');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_project ADD COLUMN internal bit(1) NOT NULL DEFAULT b''0'' COMMENT ''是否内部项目（如本平台自身），不参与经营统计''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_project' AND column_name = 'internal');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_project ADD COLUMN dev_status_text varchar(100) NULL COMMENT ''原表「公司进展」原文''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_project' AND column_name = 'dev_status_text');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_project ADD COLUMN source varchar(16) NOT NULL DEFAULT ''manual'' COMMENT ''excel 导入自动建、manual 手工建、convert 商机转项目''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_project' AND column_name = 'source');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 2. 内部项目 / 无方案的项目：商机与基线方案允许为空，只有内部项目才能没有商机
-- ---------------------------------------------------------------------------
ALTER TABLE channel_project MODIFY COLUMN opportunity_id bigint NULL COMMENT '来源商机编号；内部项目为空';
ALTER TABLE channel_project MODIFY COLUMN baseline_solution_version_id bigint NULL COMMENT '已确认的基线方案版本；手工/导入建的项目可为空';

SET @ddl = (SELECT IF(COUNT(*) > 0,
    'ALTER TABLE channel_project DROP CONSTRAINT ck_project_opportunity',
    'SELECT 1') FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'channel_project' AND constraint_name = 'ck_project_opportunity');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_project ADD CONSTRAINT ck_project_opportunity CHECK (opportunity_id IS NOT NULL OR internal = b''1'')',
    'SELECT 1') FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'channel_project' AND constraint_name = 'ck_project_opportunity');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) > 0,
    'ALTER TABLE channel_project DROP CONSTRAINT ck_project_source',
    'SELECT 1') FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'channel_project' AND constraint_name = 'ck_project_source');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_project ADD CONSTRAINT ck_project_source CHECK (source IN (''excel'', ''manual'', ''convert''))',
    'SELECT 1') FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'channel_project' AND constraint_name = 'ck_project_source');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 没有商机的项目按内部项目处理，避免约束报错（历史数据里不应存在）
UPDATE channel_project SET internal = b'1' WHERE opportunity_id IS NULL AND internal = b'0';

-- ---------------------------------------------------------------------------
-- 2b. 事件允许没有商机（内部项目的事件）
-- ---------------------------------------------------------------------------
ALTER TABLE channel_event MODIFY COLUMN opportunity_id bigint NULL COMMENT '商机编号，用于统一时间线；内部项目为空';

-- ---------------------------------------------------------------------------
-- 3. 提醒规则扩展：accepted_not_invoiced（验收了未开票）
-- ---------------------------------------------------------------------------
SET @ddl = (SELECT IF(COUNT(*) > 0,
    'ALTER TABLE channel_reminder_rule DROP CONSTRAINT ck_reminder_kind',
    'SELECT 1') FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'channel_reminder_rule' AND constraint_name = 'ck_reminder_kind');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_reminder_rule ADD CONSTRAINT ck_reminder_kind CHECK (kind IN ('
    '''stale_opportunity'', ''solution_feedback'', ''quote_feedback'', ''own_contract_unsigned'', '
    '''overdue_receivable'', ''unconfirmed_change'', ''signed_not_invoiced'', ''invoiced_not_received'', ''annual_fee'', '
    '''debt_promise_due'', ''debt_limitation'', ''payable_due'', ''accepted_not_invoiced''))',
    'SELECT 1') FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'channel_reminder_rule' AND constraint_name = 'ck_reminder_kind');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

INSERT INTO channel_reminder_rule
  (code, name, kind, enabled, threshold_days, repeat_interval_days, notify_channels, creator, updater, tenant_id)
SELECT 'accepted_not_invoiced', '验收了未开票', 'accepted_not_invoiced', b'1', 0, 7, JSON_ARRAY('internal_task'), 'system', 'system', 0
WHERE NOT EXISTS (SELECT 1 FROM channel_reminder_rule e WHERE e.tenant_id = 0 AND e.code = 'accepted_not_invoiced');
