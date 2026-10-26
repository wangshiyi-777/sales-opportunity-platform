-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-10-28，Excel 导入改为「AI 逐行理解 → 用户确认 → 提交」）
--
-- 适用：已执行过 channel-business-upgrade-20261027.sql 的环境。可重复执行。
-- 执行：mysql --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261028.sql
--
-- 内容：
--   channel_import_draft       一次导入草稿（解析进度、模型、批次）
--   channel_import_draft_row   草稿里的一行（原值 / 规则结果 / AI 结果 / 最终结果 / 标记）
--   channel_import_feedback    用户的修改，用来让下次更准
--   channel_import_clue 加列 clue_payload（AI 给出的结构化值，采纳时优先用）
-- ============================================================================
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS channel_import_draft (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  file_name varchar(255) NOT NULL COMMENT '文件名',
  file_hash char(64) NOT NULL COMMENT '文件 SHA-256',
  status varchar(16) NOT NULL DEFAULT 'parsing' COMMENT 'parsing 解析中、ready 待确认、applying 提交中、applied 已提交、cancelled 已取消、failed 失败',
  total_rows int NOT NULL DEFAULT 0 COMMENT '总行数',
  done_rows int NOT NULL DEFAULT 0 COMMENT '已完成行数',
  model_id bigint NOT NULL DEFAULT 0 COMMENT '用的模型；没有 AI 时为 0',
  prompt_version varchar(64) NOT NULL DEFAULT '' COMMENT '提示词版本',
  batch_id bigint NULL COMMENT '提交后对应的 channel_import_batch',
  error varchar(1000) NULL COMMENT '失败原因',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  KEY idx_import_draft_status (tenant_id, deleted, status, creator),
  CONSTRAINT ck_import_draft_status CHECK (status IN ('parsing','ready','applying','applied','cancelled','failed'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Excel 导入草稿';

CREATE TABLE IF NOT EXISTS channel_import_draft_row (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  draft_id bigint NOT NULL COMMENT '草稿编号',
  sheet varchar(100) NULL COMMENT '工作表',
  row_no int NULL COMMENT '行号',
  raw_json json NULL COMMENT '原样的「列名 → 单元格文本」',
  row_hash char(32) NULL COMMENT 'md5(工作表 + 规范化 raw_json)，用于缓存',
  rule_json json NULL COMMENT '规则解析结果',
  ai_json json NULL COMMENT 'AI 解析结果；AI 没处理时为空',
  final_json json NULL COMMENT '最终结果：初始等于 ai_json（无 AI 时等于 rule_json）',
  source varchar(16) NULL COMMENT 'ai / rule / cache',
  flags_json json NULL COMMENT '标记列表：[{field, level, message, ruleValue, aiValue}]',
  status varchar(16) NOT NULL DEFAULT 'pending' COMMENT 'pending 待确认、accepted 已接受、edited 已修改并接受、skipped 跳过',
  ai_run_id bigint NULL COMMENT '对应 channel_ai_run',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  KEY idx_import_draft_row (tenant_id, deleted, draft_id, status),
  KEY idx_import_draft_row_hash (tenant_id, row_hash),
  CONSTRAINT ck_import_draft_row_status CHECK (status IN ('pending','accepted','edited','skipped'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Excel 导入草稿的一行';

CREATE TABLE IF NOT EXISTS channel_import_feedback (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  field varchar(100) NOT NULL COMMENT '字段，如 stage、timeline[2].kind',
  raw_text varchar(500) NULL COMMENT '相关原文',
  ai_value varchar(500) NULL COMMENT 'AI 给的值',
  final_value varchar(500) NULL COMMENT '用户最终采用的值',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  KEY idx_import_feedback_time (tenant_id, deleted, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Excel 导入的用户修正（作为 AI 例子）';

-- channel_import_clue 加列：AI 给出的结构化值（点数、扣法、分期、承诺日期与金额、表里说欠多少）
SET @col := (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'channel_import_clue' AND COLUMN_NAME = 'clue_payload');
SET @sql := IF(@col = 0, 'ALTER TABLE channel_import_clue ADD COLUMN clue_payload json NULL COMMENT ''AI 给出的结构化值''', 'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 已建过表的环境：把 status 约束补上 applying（提交中，用来防止重复提交）
SET @has := (SELECT COUNT(*) FROM information_schema.TABLE_CONSTRAINTS
  WHERE CONSTRAINT_SCHEMA = DATABASE() AND TABLE_NAME = 'channel_import_draft'
    AND CONSTRAINT_NAME = 'ck_import_draft_status');
SET @sql := IF(@has > 0,
  'ALTER TABLE channel_import_draft DROP CHECK ck_import_draft_status, ADD CONSTRAINT ck_import_draft_status CHECK (status IN (''parsing'',''ready'',''applying'',''applied'',''cancelled'',''failed''))',
  'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
