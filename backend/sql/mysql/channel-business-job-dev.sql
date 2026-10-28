-- ============================================================================
-- 渠道商机管理平台 定时任务注册（2026-11-03，研发闭环：仓库/提交/分析/审查队列）
--
-- 前置：先执行 quartz.sql 创建 QRTZ_* 表（Quartz JDBC JobStore 依赖）。
-- 说明：本脚本仅登记 infra_job；启动后需调用「系统管理 → 定时任务 → 同步」，
--       或执行 POST /admin-api/infra/job/sync 让 Quartz 加载调度。
-- 幂等：可重复执行。
-- ============================================================================
SET NAMES utf8mb4;

-- 研发：仓库目录增量同步，每 30 分钟
INSERT INTO infra_job (name, status, handler_name, handler_param, cron_expression,
                       retry_count, retry_interval, monitor_timeout, creator, updater)
SELECT '仓库增量同步 Job', 1, 'channelDevRepoSyncJob', NULL, '0 0/30 * * * ?', 0, 0, 0, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM infra_job WHERE handler_name = 'channelDevRepoSyncJob' AND deleted = b'0');

-- 研发：已匹配仓库的提交与合并请求同步，每 10 分钟（head 变了会自动建审查任务）
INSERT INTO infra_job (name, status, handler_name, handler_param, cron_expression,
                       retry_count, retry_interval, monitor_timeout, creator, updater)
SELECT '提交与合并请求同步 Job', 1, 'channelDevCommitSyncJob', NULL, '0 0/10 * * * ?', 0, 0, 0, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM infra_job WHERE handler_name = 'channelDevCommitSyncJob' AND deleted = b'0');

-- 研发：仓库 AI 分析队列，每 5 分钟跑 2 个
INSERT INTO infra_job (name, status, handler_name, handler_param, cron_expression,
                       retry_count, retry_interval, monitor_timeout, creator, updater)
SELECT '仓库分析队列 Job', 1, 'channelDevAnalyzeJob', NULL, '0 0/5 * * * ?', 0, 0, 0, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM infra_job WHERE handler_name = 'channelDevAnalyzeJob' AND deleted = b'0');

-- 研发：AI Review 队列，每 5 分钟跑 2 个
INSERT INTO infra_job (name, status, handler_name, handler_param, cron_expression,
                       retry_count, retry_interval, monitor_timeout, creator, updater)
SELECT 'AI Review 队列 Job', 1, 'channelAiReviewJob', NULL, '0 0/5 * * * ?', 0, 0, 0, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM infra_job WHERE handler_name = 'channelAiReviewJob' AND deleted = b'0');

-- 研发：本地代码副本克隆与清理，每 15 分钟（每轮最多 2 个，磁盘低于 5GB 自动暂停）
INSERT INTO infra_job (name, status, handler_name, handler_param, cron_expression,
                       retry_count, retry_interval, monitor_timeout, creator, updater)
SELECT '本地代码副本 Job', 1, 'channelDevMirrorJob', NULL, '0 0/15 * * * ?', 0, 0, 0, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM infra_job WHERE handler_name = 'channelDevMirrorJob' AND deleted = b'0');

-- 研发：深度分析（已挂项目且副本就绪、还没深度分析的，每 30 分钟跑 1 个）
INSERT INTO infra_job (name, status, handler_name, handler_param, cron_expression,
                       retry_count, retry_interval, monitor_timeout, creator, updater)
SELECT '深度分析 Job', 1, 'channelDevDeepJob', NULL, '0 0/2 * * * ?', 0, 0, 0, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM infra_job WHERE handler_name = 'channelDevDeepJob' AND deleted = b'0');

-- 深度分析 Job：改为每 2 分钟从排队表领取任务（重启不丢）
UPDATE infra_job SET cron_expression='0 0/2 * * * ?', name='深度分析队列 Job', updater='system', update_time=NOW()
 WHERE handler_name='channelDevDeepJob' AND deleted=b'0' AND cron_expression<>'0 0/2 * * * ?';

-- 研发：本地代码副本每周整理（git gc 重新打包 + 清理临时副本），每周一 04:00
INSERT INTO infra_job (name, status, handler_name, handler_param, cron_expression,
                       retry_count, retry_interval, monitor_timeout, creator, updater)
SELECT '本地代码副本整理 Job', 1, 'channelDevMirrorMaintainJob', NULL, '0 0 4 ? * MON', 0, 0, 0, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM infra_job WHERE handler_name = 'channelDevMirrorMaintainJob' AND deleted = b'0');
