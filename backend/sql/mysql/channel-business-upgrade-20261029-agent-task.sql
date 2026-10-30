-- ========================================================================
-- 融光接入 · 地基：后台结构化运行任务（各 AI 功能统一走它）
--   一条记录 = 一次后台智能体运行：
--     submit 发起 → Job 每轮查终态 → 校验结构化结果 →（不合格追问一次）→ 落 result
--   功能侧只需：submit(...) 发起；读 status='completed' 的 result。
--   幂等：重复执行安全。
-- ========================================================================

SET @ddl = (
  SELECT IF(
    EXISTS(
      SELECT 1 FROM information_schema.tables
      WHERE table_schema = DATABASE()
        AND table_name = 'channel_agent_task'
    ),
    'SELECT ''channel_agent_task 已存在，跳过'' AS note',
    'CREATE TABLE `channel_agent_task` (
      `id` bigint NOT NULL AUTO_INCREMENT COMMENT ''编号'',
      `agent_code` varchar(64) NOT NULL COMMENT ''功能标识，如 repo_quick / repo_match / code_review'',
      `target_type` varchar(32) NOT NULL COMMENT ''对象类型，如 repository / opportunity / import_batch'',
      `target_id` bigint NOT NULL DEFAULT 0 COMMENT ''对象编号'',
      `agent_type` varchar(64) NOT NULL COMMENT ''融光智能体类型'',
      `context_type` varchar(50) NULL COMMENT ''会话上下文类型（仓库类任务给工具取仓库用）'',
      `context_id` bigint NULL COMMENT ''会话上下文编号'',
      `status` varchar(16) NOT NULL DEFAULT ''running'' COMMENT ''running/completed/failed'',
      `run_id` varchar(64) NULL COMMENT ''当前融光运行编号'',
      `retried` bit(1) NOT NULL DEFAULT b''0'' COMMENT ''本轮是否已追问过一次'',
      `output_schema` text NULL COMMENT ''outputSchema（追问时用）'',
      `result` json NULL COMMENT ''校验通过的结构化结果'',
      `error` varchar(1000) NULL COMMENT ''失败原因'',
      `input_tokens` bigint NOT NULL DEFAULT 0 COMMENT ''累计输入 token'',
      `output_tokens` bigint NOT NULL DEFAULT 0 COMMENT ''累计输出 token'',
      `unknown_usage_calls` int NOT NULL DEFAULT 0 COMMENT ''没回用量的调用数'',
      `creator` varchar(64) NULL DEFAULT '''' COMMENT ''创建者'',
      `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT ''创建时间'',
      `updater` varchar(64) NULL DEFAULT '''' COMMENT ''更新者'',
      `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT ''更新时间'',
      `deleted` bit(1) NOT NULL DEFAULT b''0'' COMMENT ''是否删除'',
      `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT ''租户编号'',
      PRIMARY KEY (`id`),
      KEY `idx_agent_task_status` (`tenant_id`, `deleted`, `status`, `id`),
      KEY `idx_agent_task_target` (`tenant_id`, `deleted`, `agent_code`, `target_type`, `target_id`, `id`)
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT=''AI 后台结构化运行任务'''
  )
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
