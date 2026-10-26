-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-10-31，研发闭环第二期 2b：AI 仓库分析 + 匹配推荐）
--
-- 适用：已执行过 channel-business-upgrade-20261030.sql 的环境。可重复执行。
-- 执行：mysql --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261031.sql
--
-- 内容：
--   1. channel_dev_repo_analysis  仓库 AI 深度分析报告（每个仓库保留最近一次 + 历史 3 份）
--   2. channel_dev_repo_match     仓库 → 项目/商机 的匹配推荐（全部需人工确认）
-- ============================================================================
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS channel_dev_repo_analysis (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  repository_id bigint NOT NULL COMMENT '仓库编号（channel_dev_repository.id）',
  head_sha varchar(64) NOT NULL DEFAULT '' COMMENT '分析时的默认分支版本；取不到时为空串（唯一键不接受 NULL）',
  status varchar(16) NOT NULL DEFAULT 'pending' COMMENT 'pending/running/completed/failed/skipped',
  report json NULL COMMENT '完整报告 JSON',
  one_line varchar(500) NULL COMMENT '一句话说明',
  project_type varchar(64) NULL COMMENT '项目类型',
  business_domain varchar(200) NULL COMMENT '业务领域',
  customer_hints json NULL COMMENT '代码里出现的客户/单位名称',
  tech_stack json NULL COMMENT '技术栈',
  model_id bigint NOT NULL DEFAULT 0 COMMENT '用的模型',
  prompt_version varchar(64) NOT NULL DEFAULT '' COMMENT '提示词版本',
  input_tokens int NOT NULL DEFAULT 0 COMMENT '输入 token',
  output_tokens int NOT NULL DEFAULT 0 COMMENT '输出 token',
  duration_ms bigint NOT NULL DEFAULT 0 COMMENT '耗时毫秒',
  ai_run_id bigint NULL COMMENT '关联 channel_ai_run',
  error varchar(1000) NULL COMMENT '失败原因',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_dev_analysis (tenant_id, repository_id, head_sha),
  KEY idx_dev_analysis_status (tenant_id, deleted, status),
  CONSTRAINT ck_dev_analysis_status CHECK (status IN ('pending', 'running', 'completed', 'failed', 'skipped'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='仓库 AI 深度分析';

CREATE TABLE IF NOT EXISTS channel_dev_repo_match (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  repository_id bigint NOT NULL COMMENT '仓库编号',
  candidate_type varchar(16) NOT NULL COMMENT 'project 项目 / opportunity 商机',
  candidate_id bigint NOT NULL COMMENT '项目或商机编号',
  rule_score decimal(6,2) NOT NULL DEFAULT 0 COMMENT '规则分',
  ai_confidence decimal(4,2) NULL COMMENT 'AI 置信度 0~1',
  reason varchar(1000) NULL COMMENT '推荐理由',
  rule_detail json NULL COMMENT '规则分明细',
  status varchar(16) NOT NULL DEFAULT 'suggested' COMMENT 'suggested 待确认 / confirmed 已确认 / rejected 已否',
  confirmed_by bigint NULL COMMENT '确认人',
  confirmed_time datetime NULL COMMENT '确认时间',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_dev_match (tenant_id, repository_id, candidate_type, candidate_id),
  KEY idx_dev_match_repo (tenant_id, deleted, repository_id, status),
  CONSTRAINT ck_dev_match_candidate CHECK (candidate_type IN ('project', 'opportunity')),
  CONSTRAINT ck_dev_match_status CHECK (status IN ('suggested', 'confirmed', 'rejected'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='仓库匹配推荐';
