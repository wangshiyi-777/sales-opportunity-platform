-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-11-01，研发闭环第二期 2c：提交与合并请求同步 + 开发停滞）
--
-- 适用：已执行过 channel-business-upgrade-20261031.sql 的环境。可重复执行。
-- 执行：mysql --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261001.sql
--
-- 内容：
--   1. channel_dev_commit            已匹配仓库的提交
--   2. channel_dev_change_request    已匹配仓库的合并请求
--   3. channel_dev_member_map        Codeup 提交人邮箱 → 系统用户
--   4. 提醒规则扩展：dev_stale（交付中的定开项目超过 N 天没有提交）
-- ============================================================================
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS channel_dev_commit (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  repository_id bigint NOT NULL COMMENT '仓库编号',
  sha varchar(64) NOT NULL COMMENT '提交 sha',
  branch varchar(200) NULL COMMENT '分支',
  author_name varchar(200) NULL COMMENT '提交人原名',
  author_email varchar(200) NULL COMMENT '提交人邮箱',
  user_id bigint NULL COMMENT '映射到的系统用户',
  message varchar(1000) NULL COMMENT '提交说明',
  committed_at datetime NULL COMMENT '提交时间',
  url varchar(500) NULL COMMENT 'Codeup 链接',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_dev_commit (tenant_id, repository_id, sha),
  KEY idx_dev_commit_time (tenant_id, deleted, repository_id, committed_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='仓库提交';

CREATE TABLE IF NOT EXISTS channel_dev_change_request (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  repository_id bigint NOT NULL COMMENT '仓库编号',
  cr_id bigint NOT NULL COMMENT 'Codeup 合并请求编号',
  title varchar(500) NULL COMMENT '标题',
  source_branch varchar(200) NULL COMMENT '源分支',
  target_branch varchar(200) NULL COMMENT '目标分支',
  state varchar(32) NULL COMMENT '状态：opened/merged/closed',
  author_name varchar(200) NULL COMMENT '作者原名',
  author_email varchar(200) NULL COMMENT '作者邮箱',
  head_sha varchar(64) NULL COMMENT '最新提交 sha',
  base_sha varchar(64) NULL COMMENT '目标分支 sha',
  url varchar(500) NULL COMMENT 'Codeup 链接',
  created_at datetime NULL COMMENT '创建时间',
  updated_at datetime NULL COMMENT '更新时间',
  merged_at datetime NULL COMMENT '合并时间',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_dev_cr (tenant_id, repository_id, cr_id),
  KEY idx_dev_cr_updated (tenant_id, deleted, repository_id, updated_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='仓库合并请求';

CREATE TABLE IF NOT EXISTS channel_dev_member_map (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  author_email varchar(200) NOT NULL COMMENT 'Codeup 提交人邮箱',
  user_id bigint NOT NULL COMMENT '系统用户',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_dev_member_map (tenant_id, author_email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Codeup 成员映射';

-- ---------------------------------------------------------------------------
-- 提醒规则扩展：dev_stale（交付中的定开项目超过阈值天数没有提交）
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
    '''debt_promise_due'', ''debt_limitation'', ''payable_due'', ''accepted_not_invoiced'', ''dev_stale''))',
    'SELECT 1') FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'channel_reminder_rule' AND constraint_name = 'ck_reminder_kind');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

INSERT INTO channel_reminder_rule
  (code, name, kind, enabled, threshold_days, repeat_interval_days, notify_channels, creator, updater, tenant_id)
SELECT 'dev_stale', '开发停滞', 'dev_stale', b'1', 14, 7, JSON_ARRAY('internal_task'), 'system', 'system', 0
WHERE NOT EXISTS (SELECT 1 FROM channel_reminder_rule e WHERE e.tenant_id = 0 AND e.code = 'dev_stale');

-- ---------------------------------------------------------------------------
-- 补充：review_blocker（未关闭的 blocker 问题打开超过阈值天数）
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
    '''debt_promise_due'', ''debt_limitation'', ''payable_due'', ''accepted_not_invoiced'', ''dev_stale'', ''review_blocker''))',
    'SELECT 1') FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'channel_reminder_rule' AND constraint_name = 'ck_reminder_kind');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

INSERT INTO channel_reminder_rule
  (code, name, kind, enabled, threshold_days, repeat_interval_days, notify_channels, creator, updater, tenant_id)
SELECT 'review_blocker', '代码审查严重问题', 'review_blocker', b'1', 3, 3, JSON_ARRAY('internal_task'), 'system', 'system', 0
WHERE NOT EXISTS (SELECT 1 FROM channel_reminder_rule e WHERE e.tenant_id = 0 AND e.code = 'review_blocker');

-- ---------------------------------------------------------------------------
-- 补充：三类新提醒的字典数据（提醒设置里不再显示英文代码）
-- ---------------------------------------------------------------------------
INSERT INTO system_dict_data (sort, label, value, dict_type, status, color_type, creator, updater)
SELECT 13, '验收了未开票', 'accepted_not_invoiced', 'channel_reminder_rule_kind', 0, '', 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM system_dict_data WHERE dict_type='channel_reminder_rule_kind' AND value='accepted_not_invoiced');
INSERT INTO system_dict_data (sort, label, value, dict_type, status, color_type, creator, updater)
SELECT 14, '开发停滞', 'dev_stale', 'channel_reminder_rule_kind', 0, '', 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM system_dict_data WHERE dict_type='channel_reminder_rule_kind' AND value='dev_stale');
INSERT INTO system_dict_data (sort, label, value, dict_type, status, color_type, creator, updater)
SELECT 15, '严重问题未处理', 'review_blocker', 'channel_reminder_rule_kind', 0, '', 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM system_dict_data WHERE dict_type='channel_reminder_rule_kind' AND value='review_blocker');
