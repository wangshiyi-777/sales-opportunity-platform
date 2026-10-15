-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-10-16，业务助手统一到 AgentScope Pipeline）
--
-- 适用：已执行过 channel-business-upgrade-20261015.sql 与 agent-module.sql 的环境。可重复执行。
-- 执行：mysql --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261016.sql
-- ============================================================================
SET NAMES utf8mb4;

-- 业务助手写工具执行台账：记录确认卡片上修改的字段，并按 runId + toolCallId 保证写操作只执行一次
CREATE TABLE IF NOT EXISTS channel_agent_tool_exec (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  run_id varchar(64) NOT NULL COMMENT 'AgentScope run 编号',
  tool_call_id varchar(128) NOT NULL COMMENT '模型给出的工具调用编号',
  tool_name varchar(64) NOT NULL COMMENT '工具名',
  user_id bigint NOT NULL COMMENT '确认并执行的用户',
  override_fields json NULL COMMENT '用户在确认卡片上修改的字段',
  input_snapshot json NULL COMMENT '实际执行的参数（合并修改后）',
  status varchar(16) NOT NULL DEFAULT 'confirmed' COMMENT '状态：confirmed已确认、executed已执行、failed失败可重试',
  result_text text NULL COMMENT '执行结果（重放时原样返回）',
  error_summary varchar(500) NULL COMMENT '失败原因',
  executed_time datetime NULL COMMENT '执行时间',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_agent_tool_exec (tenant_id, run_id, tool_call_id),
  KEY idx_agent_tool_exec_user (tenant_id, user_id, create_time),
  CONSTRAINT ck_agent_tool_exec_status CHECK (status IN ('confirmed', 'executed', 'failed'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='业务助手写工具执行台账（确认修改、幂等重放）';
