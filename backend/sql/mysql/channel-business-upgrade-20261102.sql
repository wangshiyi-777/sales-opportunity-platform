-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-11-02，研发闭环第三期：AI Review）
--
-- 适用：已执行过 channel-business-upgrade-20261101.sql 的环境。可重复执行。
-- 执行：mysql --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261102.sql
--
-- 内容：AI Review 任务（报告合一）+ 问题清单 + 项目级审查要点
-- ============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 0. 项目级审查要点（可覆盖研发设置里的默认要点）
-- ---------------------------------------------------------------------------
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_project ADD COLUMN review_rules text NULL COMMENT ''AI Review 审查要点，可覆盖默认''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_project' AND column_name = 'review_rules');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 0b. AI 运行记录允许没有商机（研发侧调用：仓库分析、AI Review）
-- ---------------------------------------------------------------------------
ALTER TABLE channel_ai_run MODIFY COLUMN opportunity_id bigint NULL COMMENT '授权业务上下文商机编号；研发侧调用为空';

-- ============================================================================
-- AI Review 任务与问题
-- ============================================================================
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS channel_ai_review_task (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  repository_id bigint NOT NULL COMMENT '仓库编号',
  change_request_id bigint NOT NULL DEFAULT 0 COMMENT '合并请求编号（本地 channel_dev_change_request.id）；默认分支直接推送为 0',
  head_sha varchar(64) NOT NULL DEFAULT '' COMMENT '被审版本',
  base_sha varchar(64) NULL COMMENT '对比基线',
  status varchar(16) NOT NULL DEFAULT 'pending' COMMENT 'pending/running/completed/failed/skipped',
  attempts int NOT NULL DEFAULT 0 COMMENT '尝试次数，最多 3',
  error varchar(1000) NULL COMMENT '失败原因',
  summary varchar(2000) NULL COMMENT '总体结论',
  blocker_count int NOT NULL DEFAULT 0 COMMENT 'blocker 数',
  major_count int NOT NULL DEFAULT 0 COMMENT 'major 数',
  minor_count int NOT NULL DEFAULT 0 COMMENT 'minor 数',
  model_id bigint NOT NULL DEFAULT 0 COMMENT '用的模型',
  prompt_version varchar(64) NOT NULL DEFAULT '' COMMENT '提示词版本',
  ai_run_id bigint NULL COMMENT '关联 channel_ai_run（agent_code=code_review）',
  input_tokens int NOT NULL DEFAULT 0 COMMENT '输入 token',
  output_tokens int NOT NULL DEFAULT 0 COMMENT '输出 token',
  duration_ms bigint NOT NULL DEFAULT 0 COMMENT '耗时毫秒',
  diff_files int NOT NULL DEFAULT 0 COMMENT '审了几个文件',
  diff_lines int NOT NULL DEFAULT 0 COMMENT '审了多少行改动',
  redacted int NOT NULL DEFAULT 0 COMMENT '脱敏替换了几处',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_ai_review (tenant_id, repository_id, change_request_id, head_sha),
  KEY idx_ai_review_status (tenant_id, deleted, status),
  KEY idx_ai_review_cr (tenant_id, deleted, change_request_id),
  CONSTRAINT ck_ai_review_status CHECK (status IN ('pending', 'running', 'completed', 'failed', 'skipped'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI Review 任务与报告';

CREATE TABLE IF NOT EXISTS channel_ai_review_issue (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  task_id bigint NOT NULL COMMENT '所属任务',
  repository_id bigint NOT NULL COMMENT '仓库编号',
  change_request_id bigint NOT NULL DEFAULT 0 COMMENT '合并请求编号',
  file_path varchar(500) NOT NULL COMMENT '文件路径',
  line_start int NULL COMMENT '起始行',
  line_end int NULL COMMENT '结束行',
  severity varchar(16) NOT NULL COMMENT 'blocker/major/minor/info',
  category varchar(32) NOT NULL COMMENT 'security/permission/tenant/amount/state_machine/concurrency/consistency/test/performance/quality',
  title varchar(500) NOT NULL COMMENT '标题',
  detail text NULL COMMENT '说明',
  suggestion text NULL COMMENT '建议',
  fingerprint varchar(64) NOT NULL COMMENT 'md5(文件+分类+标题)，判断后续版本是否已修复',
  status varchar(16) NOT NULL DEFAULT 'open' COMMENT 'open/adopted/dismissed/fixed',
  feedback varchar(1000) NULL COMMENT '人工反馈',
  handled_by bigint NULL COMMENT '处理人',
  handled_time datetime NULL COMMENT '处理时间',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_ai_review_issue (tenant_id, task_id, fingerprint),
  KEY idx_ai_review_issue_cr (tenant_id, deleted, repository_id, change_request_id, status),
  CONSTRAINT ck_ai_review_severity CHECK (severity IN ('blocker', 'major', 'minor', 'info')),
  CONSTRAINT ck_ai_review_issue_status CHECK (status IN ('open', 'adopted', 'dismissed', 'fixed'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI Review 问题清单';

-- ---------------------------------------------------------------------------
-- 补充：完成时间字段（用量按完成时间统计，避免清理旧记录时多算一次）
-- ---------------------------------------------------------------------------
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_repo_analysis ADD COLUMN finished_time datetime NULL COMMENT ''完成时间，用量统计按它算''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_repo_analysis' AND column_name = 'finished_time');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_ai_review_task ADD COLUMN finished_time datetime NULL COMMENT ''完成时间，用量统计按它算''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_ai_review_task' AND column_name = 'finished_time');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

UPDATE channel_dev_repo_analysis SET finished_time=update_time WHERE finished_time IS NULL AND status IN ('completed','failed','skipped');
UPDATE channel_ai_review_task SET finished_time=update_time WHERE finished_time IS NULL AND status IN ('completed','failed','skipped');

-- ---------------------------------------------------------------------------
-- 补充：仓库记录「AI 是否已判定」（判定为「都不是」也算），批量确认据此只看 AI 结论
-- ---------------------------------------------------------------------------
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_repository ADD COLUMN ai_judged bit(1) NOT NULL DEFAULT b''0'' COMMENT ''AI 是否已判定过（判定为「都不是」也算）''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_repository' AND column_name = 'ai_judged');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
