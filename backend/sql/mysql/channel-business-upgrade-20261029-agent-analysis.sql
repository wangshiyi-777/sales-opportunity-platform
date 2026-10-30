-- ========================================================================
-- 融光接入 · 地基：深度分析「后台智能体编排」状态
--   渠道侧逐模块发起融光运行 + 一次汇总，需要记住「这组运行走到哪了」：
--     stage=planning → modules（逐模块）→ summary → done
--   一组运行用一个仓库一条记录；用量按运行累加，超上限就停在当前模块。
--   幂等：重复执行安全。
-- ========================================================================

SET @ddl = (
  SELECT IF(
    EXISTS(
      SELECT 1 FROM information_schema.tables
      WHERE table_schema = DATABASE()
        AND table_name = 'channel_dev_agent_analysis'
    ),
    'SELECT ''channel_dev_agent_analysis 已存在，跳过'' AS note',
    'CREATE TABLE `channel_dev_agent_analysis` (
      `id` bigint NOT NULL AUTO_INCREMENT COMMENT ''编号'',
      `repository_id` bigint NOT NULL COMMENT ''仓库编号'',
      `status` varchar(16) NOT NULL DEFAULT ''running'' COMMENT ''running/completed/failed'',
      `stage` varchar(16) NOT NULL DEFAULT ''planning'' COMMENT ''planning/modules/summary/done'',
      `modules_json` json NULL COMMENT ''划出来的模块清单'',
      `module_index` int NOT NULL DEFAULT 0 COMMENT ''下一个要跑的模块下标'',
      `reports_json` json NULL COMMENT ''各模块报告'',
      `current_run_id` varchar(64) NULL COMMENT ''当前融光运行编号'',
      `retried` bit(1) NOT NULL DEFAULT b''0'' COMMENT ''本轮是否已追问过一次'',
      `input_tokens` bigint NOT NULL DEFAULT 0 COMMENT ''累计输入 token'',
      `output_tokens` bigint NOT NULL DEFAULT 0 COMMENT ''累计输出 token'',
      `unknown_usage_calls` int NOT NULL DEFAULT 0 COMMENT ''没回用量的调用数'',
      `error` varchar(1000) NULL COMMENT ''失败原因'',
      `creator` varchar(64) NULL DEFAULT '''' COMMENT ''创建者'',
      `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT ''创建时间'',
      `updater` varchar(64) NULL DEFAULT '''' COMMENT ''更新者'',
      `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT ''更新时间'',
      `deleted` bit(1) NOT NULL DEFAULT b''0'' COMMENT ''是否删除'',
      `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT ''租户编号'',
      PRIMARY KEY (`id`),
      UNIQUE KEY `uk_dev_agent_analysis` (`tenant_id`, `repository_id`),
      KEY `idx_dev_agent_analysis_status` (`tenant_id`, `deleted`, `status`)
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT=''仓库深度分析：后台智能体编排'''
  )
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
