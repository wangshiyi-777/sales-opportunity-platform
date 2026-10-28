-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-11-03，代码仓库调整）
--
-- 适用：已执行过 channel-business-upgrade-20261102.sql 的环境。可重复执行。
--
-- 内容：
--   1. channel_dev_run_log        统一的运行记录（同步/分析/推荐/审查/挂项目）
--   2. channel_dev_repository     补 analysis_status / analysis_attempts / manual_queued / role
--   3. channel_dev_repo_group     同组仓库（一套前端+后端）
--   4. 权限：channel:dev-code:view（看文件/提交/差异）、channel:dev-code:secret（看未打码原文）
-- ============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 1. 运行记录
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_dev_run_log (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  type varchar(24) NOT NULL COMMENT 'catalog_sync/commit_sync/analysis/suggest/review/attach',
  trigger_type varchar(16) NOT NULL COMMENT 'manual 手动、job 定时任务、auto 由其他操作触发',
  operator bigint NOT NULL DEFAULT 0 COMMENT '操作人；定时任务为 0（显示为系统）',
  parent_id bigint NULL COMMENT '批次记录编号（定时任务每轮的批次）',
  repository_id bigint NULL COMMENT '仓库编号（单仓库操作）',
  change_request_id bigint NULL COMMENT '合并请求编号',
  status varchar(16) NOT NULL COMMENT 'running/success/partial/failed/skipped/deferred',
  progress_done int NOT NULL DEFAULT 0 COMMENT '已完成进度',
  progress_total int NOT NULL DEFAULT 0 COMMENT '总进度；0 表示不确定',
  summary varchar(2000) NULL COMMENT '一句话结果',
  detail_json json NULL COMMENT '明细（失败原因、新增名单等）',
  error varchar(1000) NULL COMMENT '失败原因：中文说明 + 根因',
  ai_run_ids json NULL COMMENT '这次运行里的 AI 调用记录编号',
  input_tokens int NOT NULL DEFAULT 0 COMMENT '输入 token',
  output_tokens int NOT NULL DEFAULT 0 COMMENT '输出 token',
  started_time datetime NOT NULL COMMENT '开始时间',
  ended_time datetime NULL COMMENT '结束时间',
  duration_ms bigint NOT NULL DEFAULT 0 COMMENT '耗时毫秒',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  KEY idx_dev_run_log (tenant_id, deleted, type, started_time),
  KEY idx_dev_run_log_repo (tenant_id, deleted, repository_id, started_time),
  KEY idx_dev_run_log_parent (tenant_id, deleted, parent_id),
  CONSTRAINT ck_dev_run_log_type CHECK (type IN ('catalog_sync', 'commit_sync', 'analysis', 'suggest', 'review', 'attach')),
  CONSTRAINT ck_dev_run_log_trigger CHECK (trigger_type IN ('manual', 'job', 'auto')),
  CONSTRAINT ck_dev_run_log_status CHECK (status IN ('running', 'success', 'partial', 'failed', 'skipped', 'deferred'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='研发运行记录';

-- 把旧的同步日志迁过来（老表保留但不再写）
INSERT INTO channel_dev_run_log (type, trigger_type, operator, repository_id, status, progress_done, summary, error,
                                 started_time, ended_time, duration_ms, creator, updater, tenant_id, deleted)
SELECT 'catalog_sync', IF(trigger_type = 'manual', 'manual', 'job'), 0, repository_id, status, fetched,
       CONCAT('同步 ', fetched, ' 个仓库'), error, started_time, ended_time,
       TIMESTAMPDIFF(MICROSECOND, started_time, IFNULL(ended_time, started_time)) DIV 1000,
       creator, updater, tenant_id, deleted
FROM channel_dev_sync_log s
WHERE NOT EXISTS (SELECT 1 FROM channel_dev_run_log r WHERE r.tenant_id = s.tenant_id AND r.summary LIKE CONCAT('%同步 ', s.fetched, ' 个仓库%')
                  AND r.started_time = s.started_time);

-- ---------------------------------------------------------------------------
-- 2. 仓库补字段：分析状态独立出来
-- ---------------------------------------------------------------------------
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_repository ADD COLUMN analysis_status varchar(16) NOT NULL DEFAULT ''none'' COMMENT ''none 未分析 / queued 排队 / running 分析中 / done 已分析 / failed 失败''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_repository' AND column_name = 'analysis_status');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_repository ADD COLUMN analysis_attempts int NOT NULL DEFAULT 0 COMMENT ''自动分析尝试次数，最多 2 次''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_repository' AND column_name = 'analysis_attempts');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_repository ADD COLUMN manual_queued bit(1) NOT NULL DEFAULT b''0'' COMMENT ''手动点了分析，队列优先处理''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_repository' AND column_name = 'manual_queued');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_repository ADD COLUMN role varchar(32) NULL COMMENT ''角色：前端/后端/小程序/管理后台/接口服务/组件库/脚手架''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_repository' AND column_name = 'role');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 已分析过的仓库回填
UPDATE channel_dev_repository r SET analysis_status = 'done'
WHERE r.analysis_status = 'none' AND EXISTS (
  SELECT 1 FROM channel_dev_repo_analysis a WHERE a.repository_id = r.id AND a.tenant_id = r.tenant_id
    AND a.deleted = b'0' AND a.status = 'completed');

-- ---------------------------------------------------------------------------
-- 3. 同组仓库
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_dev_repo_group (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  repository_id bigint NOT NULL COMMENT '仓库编号',
  group_key varchar(200) NOT NULL COMMENT '组标识（同组相同）',
  reason varchar(200) NULL COMMENT '为什么算同组',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_dev_repo_group (tenant_id, repository_id, group_key),
  KEY idx_dev_repo_group_key (tenant_id, deleted, group_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='同组仓库';

-- ---------------------------------------------------------------------------
-- 4. 权限：文件/提交/差异查看，未打码原文
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '源码查看', 'channel:dev-code:view', 3, 5, s.id, '', '', '', 0 FROM system_menu s
WHERE s.component = 'channel/devrepository/index' AND s.deleted = b'0'
  AND NOT EXISTS (SELECT 1 FROM system_menu e WHERE e.permission = 'channel:dev-code:view' AND e.deleted = b'0');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '查看未打码原文', 'channel:dev-code:secret', 3, 6, s.id, '', '', '', 0 FROM system_menu s
WHERE s.component = 'channel/devrepository/index' AND s.deleted = b'0'
  AND NOT EXISTS (SELECT 1 FROM system_menu e WHERE e.permission = 'channel:dev-code:secret' AND e.deleted = b'0');

-- ---------------------------------------------------------------------------
-- 5. 菜单：研发 → 运行记录
-- ---------------------------------------------------------------------------
SET @dev_root_id = (SELECT id FROM system_menu WHERE parent_id = 6735 AND path = 'dev' AND deleted = b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '运行记录', '', 2, 3, @dev_root_id, 'dev-run-log', 'ep:document', 'channel/devrunlog/index', 0, 'ChannelDevRunLog'
WHERE @dev_root_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component = 'channel/devrunlog/index');

-- 授权：有研发查看权限的角色自动获得运行记录菜单
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT DISTINCT granted.role_id, added.id, 'system', 'system', granted.tenant_id
FROM system_role_menu granted
JOIN system_menu perm ON perm.id = granted.menu_id AND perm.permission = 'channel:project-dev:query' AND perm.deleted = b'0'
JOIN system_menu added ON added.component = 'channel/devrunlog/index' AND added.deleted = b'0'
WHERE NOT EXISTS (SELECT 1 FROM system_role_menu x WHERE x.role_id = granted.role_id AND x.menu_id = added.id AND x.deleted = b'0');

-- ---------------------------------------------------------------------------
-- 6. AI 运行记录补用量与耗时（之前明细查询查了不存在的列）
-- ---------------------------------------------------------------------------
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_ai_run ADD COLUMN input_tokens int NOT NULL DEFAULT 0 COMMENT ''输入 token''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_ai_run' AND column_name = 'input_tokens');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_ai_run ADD COLUMN output_tokens int NOT NULL DEFAULT 0 COMMENT ''输出 token''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_ai_run' AND column_name = 'output_tokens');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_ai_run ADD COLUMN duration_ms bigint NOT NULL DEFAULT 0 COMMENT ''耗时毫秒''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_ai_run' AND column_name = 'duration_ms');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 之前卡在「进行中」的同步记录补成完成
UPDATE channel_dev_run_log SET status='success', ended_time=IFNULL(ended_time, NOW()),
  summary=IFNULL(NULLIF(summary, ''), CONCAT('同步完成（历史记录补全）')),
  duration_ms=IFNULL(duration_ms, TIMESTAMPDIFF(MICROSECOND, started_time, NOW()) DIV 1000)
WHERE deleted=b'0' AND type='catalog_sync' AND status='running'
  AND started_time < DATE_SUB(NOW(), INTERVAL 10 MINUTE);

-- 仓库分析里卡在「进行中」的记录也收尾
UPDATE channel_dev_run_log SET status='failed', ended_time=IFNULL(ended_time, NOW()),
  error=IFNULL(error, '历史记录：执行中断，已补为失败')
WHERE deleted=b'0' AND type='analysis' AND status='running'
  AND started_time < DATE_SUB(NOW(), INTERVAL 30 MINUTE);

SET @ddl = (SELECT IF(COUNT(*) > 0,
    'ALTER TABLE channel_ai_review_issue DROP CONSTRAINT ck_ai_review_issue_status',
    'SELECT 1') FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'channel_ai_review_issue' AND constraint_name = 'ck_ai_review_issue_status');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
ALTER TABLE channel_ai_review_issue ADD CONSTRAINT ck_ai_review_issue_status
  CHECK (status IN ('open', 'adopted', 'dismissed', 'fixed', 'maybe_fixed'));

-- ---------------------------------------------------------------------------
-- 7. AI 判定「都不是」的理由要能显示出来
-- ---------------------------------------------------------------------------
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_repository ADD COLUMN ai_judge_reason varchar(1000) NULL COMMENT ''AI 判定的理由（判定为「都不是」时也有）''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_repository' AND column_name = 'ai_judge_reason');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 8. 审查问题加「可能已修复」状态（原来是直接写 fixed，没有中间态）
-- ---------------------------------------------------------------------------
SET @ddl = (SELECT IF(COUNT(*) > 0,
    'ALTER TABLE channel_ai_review_issue DROP CONSTRAINT ck_ai_review_issue_status',
    'SELECT 1') FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'channel_ai_review_issue' AND constraint_name = 'ck_ai_review_issue_status');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_ai_review_issue ADD CONSTRAINT ck_ai_review_issue_status CHECK (status IN (''open'', ''adopted'', ''dismissed'', ''maybe_fixed'', ''fixed''))',
    'SELECT 1') FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'channel_ai_review_issue' AND constraint_name = 'ck_ai_review_issue_status');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 9. 工具调用表补用量与耗时（基础 schema 有、升级脚本漏了，导致新旧库结构不一致）
-- ---------------------------------------------------------------------------
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_ai_tool_call ADD COLUMN input_tokens int NOT NULL DEFAULT 0 COMMENT ''输入 token''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_ai_tool_call' AND column_name = 'input_tokens');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_ai_tool_call ADD COLUMN output_tokens int NOT NULL DEFAULT 0 COMMENT ''输出 token''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_ai_tool_call' AND column_name = 'output_tokens');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_ai_tool_call ADD COLUMN duration_ms bigint NOT NULL DEFAULT 0 COMMENT ''耗时毫秒''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_ai_tool_call' AND column_name = 'duration_ms');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 10. 额度统计要按（租户, 创建时间）扫 channel_ai_run：加索引，避免每处理一个仓库全表扫一次
-- ---------------------------------------------------------------------------
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_ai_run ADD INDEX idx_ai_run_tenant_create (tenant_id, create_time)',
    'SELECT 1') FROM information_schema.statistics
  WHERE table_schema = DATABASE() AND table_name = 'channel_ai_run' AND index_name = 'idx_ai_run_tenant_create');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 11. AI 分析与推荐透明化：分析过程、发给模型的完整输入、AI 对每个候选的看法
-- ---------------------------------------------------------------------------
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_repo_analysis ADD COLUMN trace_json json NULL COMMENT ''分析过程（读了什么、丢了什么）''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_repo_analysis' AND column_name = 'trace_json');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_ai_run ADD COLUMN input_content mediumtext NULL COMMENT ''发给模型的完整输入（已打码，保留 30 天）''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_ai_run' AND column_name = 'input_content');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_repo_match ADD COLUMN ai_verdict varchar(16) NULL COMMENT ''AI 看法：picked/rejected''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_repo_match' AND column_name = 'ai_verdict');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 12. 研发日志：谁、做了什么、对谁、内容、结果（人工操作与系统任务共用）
-- ---------------------------------------------------------------------------
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_run_log ADD COLUMN category varchar(16) NOT NULL DEFAULT ''task'' COMMENT ''operation 人工操作 / task 系统任务''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_run_log' AND column_name = 'category');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_run_log ADD COLUMN action varchar(48) NULL COMMENT ''动作编码，见研发日志动作表''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_run_log' AND column_name = 'action');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_run_log ADD COLUMN targets_json json NULL COMMENT ''对象列表：[{type,id,name}]''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_run_log' AND column_name = 'targets_json');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_run_log ADD COLUMN content_json json NULL COMMENT ''内容键值：[{label,value}]''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_run_log' AND column_name = 'content_json');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_run_log ADD COLUMN changes_json json NULL COMMENT ''变化明细：[{target,field,before,after}]''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_run_log' AND column_name = 'changes_json');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_run_log ADD COLUMN error_hint varchar(500) NULL COMMENT ''怎么办（中文）''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_run_log' AND column_name = 'error_hint');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_run_log ADD COLUMN trigger_run_id bigint NULL COMMENT ''由哪条记录触发''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_run_log' AND column_name = 'trigger_run_id');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_run_log ADD INDEX idx_dev_run_log_category (tenant_id, category, started_time)',
    'SELECT 1') FROM information_schema.statistics
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_run_log' AND index_name = 'idx_dev_run_log_category');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 13. 菜单「运行记录」改名「研发日志」
-- ---------------------------------------------------------------------------
UPDATE system_menu SET name='研发日志', updater='1', update_time=NOW()
 WHERE component='channel/devrunlog/index' AND name<>'研发日志' AND deleted=b'0';

-- 人工操作日志用 type='operation'：放宽原有的 type 约束
SET @ddl = (SELECT IF(COUNT(*) > 0,
    'ALTER TABLE channel_dev_run_log DROP CHECK ck_dev_run_log_type',
    'SELECT 1') FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_run_log'
    AND constraint_name = 'ck_dev_run_log_type');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_run_log ADD CONSTRAINT ck_dev_run_log_type CHECK (type IN (''catalog_sync'', ''commit_sync'', ''analysis'', ''suggest'', ''review'', ''attach'', ''operation''))',
    'SELECT 1') FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_run_log'
    AND constraint_name = 'ck_dev_run_log_type');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 14. 本地代码副本：仓库镜像状态 + 副本目录与上限
-- ---------------------------------------------------------------------------
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_repository ADD COLUMN mirror_status varchar(16) NOT NULL DEFAULT ''none'' COMMENT ''none/cloning/ready/failed/too_large/evicted/archived''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_repository' AND column_name = 'mirror_status');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_repository ADD COLUMN mirror_size bigint NOT NULL DEFAULT 0 COMMENT ''本地副本大小（字节）''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_repository' AND column_name = 'mirror_size');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_repository ADD COLUMN mirror_synced_at datetime NULL COMMENT ''本地副本上次更新时间''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_repository' AND column_name = 'mirror_synced_at');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_repository ADD COLUMN mirror_error varchar(500) NULL COMMENT ''副本失败原因''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_repository' AND column_name = 'mirror_error');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_setting ADD COLUMN mirror_root varchar(300) NULL COMMENT ''本地副本根目录''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_setting' AND column_name = 'mirror_root');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_setting ADD COLUMN mirror_quota_mb bigint NULL COMMENT ''副本总上限（MB）''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_setting' AND column_name = 'mirror_quota_mb');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 15. 仓库深度分析：分析层级 + 侦察结果（纯程序扫出的硬事实）
-- ---------------------------------------------------------------------------
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_repo_analysis ADD COLUMN level varchar(16) NOT NULL DEFAULT ''quick'' COMMENT ''quick 速览 / deep 深度分析''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_repo_analysis' AND column_name = 'level');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_repo_analysis ADD COLUMN scan_json json NULL COMMENT ''侦察结果（纯程序扫出的硬事实）''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_repo_analysis' AND column_name = 'scan_json');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 16. 仓库深度分析：分模块结果 + 疑点
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_dev_repo_module_analysis (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  repository_id bigint NOT NULL COMMENT '仓库编号',
  analysis_id bigint NOT NULL COMMENT '所属深度分析记录',
  module_key varchar(200) NOT NULL COMMENT '模块标识',
  module_name varchar(200) NOT NULL COMMENT '模块名称',
  based_sha varchar(64) NULL COMMENT '基于的提交',
  file_count int NOT NULL DEFAULT 0 COMMENT '涉及文件数',
  input_chars int NOT NULL DEFAULT 0 COMMENT '送去的字数',
  report json NULL COMMENT '模块报告（json）',
  input_tokens int NOT NULL DEFAULT 0 COMMENT '输入 token',
  output_tokens int NOT NULL DEFAULT 0 COMMENT '输出 token',
  status varchar(16) NOT NULL DEFAULT 'pending' COMMENT 'pending/running/completed/failed/skipped',
  error varchar(1000) NULL COMMENT '失败原因',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  KEY idx_dev_module_analysis (tenant_id, deleted, repository_id, analysis_id),
  UNIQUE KEY uk_dev_module_analysis (tenant_id, analysis_id, module_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='仓库深度分析：分模块结果';

CREATE TABLE IF NOT EXISTS channel_dev_repo_concern (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  repository_id bigint NOT NULL COMMENT '仓库编号',
  analysis_id bigint NULL COMMENT '所属深度分析记录',
  module_key varchar(200) NULL COMMENT '所属模块',
  level varchar(16) NOT NULL COMMENT '高/中/低',
  title varchar(500) NOT NULL COMMENT '疑点',
  evidence varchar(500) NULL COMMENT '文件:行',
  snippet text NULL COMMENT '代码片段原文',
  status varchar(16) NOT NULL DEFAULT 'open' COMMENT 'open/confirmed/dismissed/converted',
  task_id bigint NULL COMMENT '转成的待办编号',
  feedback varchar(1000) NULL COMMENT '处理说明',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  KEY idx_dev_concern (tenant_id, deleted, repository_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='仓库深度分析：疑点';

-- ---------------------------------------------------------------------------
-- 17. 对照合同范围
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_dev_scope_check (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  repository_id bigint NOT NULL COMMENT '仓库编号',
  project_id bigint NOT NULL COMMENT '项目编号',
  analysis_id bigint NULL COMMENT '所属深度分析记录',
  solution_version_id bigint NULL COMMENT '方案版本编号',
  item_no int NULL COMMENT '清单项序号',
  module_name varchar(200) NULL COMMENT '模块',
  item_name varchar(500) NOT NULL COMMENT '清单项名称',
  status varchar(16) NOT NULL COMMENT 'implemented/partial/missing/extra',
  evidence varchar(500) NULL COMMENT '依据',
  note varchar(1000) NULL COMMENT '说明',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  KEY idx_dev_scope_check (tenant_id, deleted, project_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='对照合同范围';

-- ---------------------------------------------------------------------------
-- 18. 深度分析可配：并发数、单仓库 token 上限
-- ---------------------------------------------------------------------------
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_setting ADD COLUMN deep_concurrency int NULL COMMENT ''深度分析并发数，默认 2''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_setting' AND column_name = 'deep_concurrency');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_setting ADD COLUMN deep_token_limit bigint NULL COMMENT ''单仓库深度分析 token 上限，默认 300000''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_dev_setting' AND column_name = 'deep_token_limit');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 19. AI 调用流水 + 熔断状态
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_ai_call_log (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  caller varchar(32) NOT NULL COMMENT '调用方',
  ref_type varchar(32) NULL COMMENT '对象类型',
  ref_id bigint NULL COMMENT '对象编号',
  ref_name varchar(128) NULL COMMENT '对象名称',
  model_id bigint NULL COMMENT '模型编号',
  status varchar(16) NOT NULL COMMENT 'succeeded/failed/blocked',
  fail_kind varchar(16) NULL COMMENT '失败类型',
  http_status int NULL COMMENT 'HTTP 状态码',
  error_message varchar(500) NULL COMMENT '失败原因',
  attempt tinyint NULL COMMENT '第几次尝试',
  input_tokens int NULL COMMENT '输入 token',
  output_tokens int NULL COMMENT '输出 token',
  tokens_estimated bit(1) NOT NULL DEFAULT b'0' COMMENT '用量是否为估算',
  duration_ms int NULL COMMENT '耗时毫秒',
  started_time datetime NOT NULL COMMENT '开始时间',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  KEY idx_ai_call_time (tenant_id, started_time),
  KEY idx_ai_call_caller (tenant_id, caller, started_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI 调用流水';

CREATE TABLE IF NOT EXISTS channel_ai_breaker (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  model_id bigint NOT NULL COMMENT '模型编号',
  model_name varchar(64) NULL COMMENT '模型名',
  state varchar(16) NOT NULL COMMENT 'closed/open',
  fail_kind varchar(16) NULL COMMENT '熔断原因',
  reason varchar(500) NULL COMMENT '原因说明',
  started_time datetime NULL COMMENT '开始时间',
  probe_time datetime NULL COMMENT '上次试探时间',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_ai_breaker (tenant_id, model_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI 熔断状态';

-- ---------------------------------------------------------------------------
-- 20. 深度分析排队表
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_dev_deep_queue (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  repository_id bigint NOT NULL COMMENT '仓库编号',
  batch_id varchar(40) NULL COMMENT '批次编号',
  status varchar(16) NOT NULL DEFAULT 'queued' COMMENT 'queued/running/done/failed/cancelled',
  attempts int NOT NULL DEFAULT 0 COMMENT '已尝试次数',
  error varchar(500) NULL COMMENT '失败原因',
  started_time datetime NULL COMMENT '开始时间',
  finished_time datetime NULL COMMENT '结束时间',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  KEY idx_deep_queue (tenant_id, status, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='深度分析排队';

-- 21. 运行记录的 type 按动作映射（原来统一写 operation）
SET @ddl = (SELECT IF(COUNT(*) > 0,
    'ALTER TABLE channel_dev_run_log DROP CHECK ck_dev_run_log_type', 'SELECT 1')
  FROM information_schema.table_constraints WHERE table_schema=DATABASE()
    AND table_name='channel_dev_run_log' AND constraint_name='ck_dev_run_log_type');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_dev_run_log ADD CONSTRAINT ck_dev_run_log_type CHECK (type IN (''catalog_sync'',''commit_sync'',''analysis'',''deep_analysis'',''suggest'',''review'',''scope_check'',''attach'',''detach'',''shelve'',''ignore'',''restore'',''set_internal'',''batch_confirm'',''handle_issue'',''handle_concern'',''view_raw'',''update_setting'',''test_connection'',''pull_code'',''clean'',''operation''))',
    'SELECT 1') FROM information_schema.table_constraints WHERE table_schema=DATABASE()
    AND table_name='channel_dev_run_log' AND constraint_name='ck_dev_run_log_type');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
