-- ============================================================================
-- 渠道商机管理平台 定时任务注册（2026-10-24，a6：每日简报 / 中标公告）
--
-- 前置：先执行 quartz.sql 创建 QRTZ_* 表（Quartz JDBC JobStore 依赖）。
-- 说明：本脚本仅登记 infra_job；启动后需调用「系统管理 → 定时任务 → 同步」，
--       或执行 POST /admin-api/infra/job/sync 让 Quartz 加载调度。
-- 幂等：可重复执行。
-- ============================================================================
SET NAMES utf8mb4;

-- 26. 每日一句话简报：每天 8:00 生成（status=1 开启）
INSERT INTO infra_job (name, status, handler_name, handler_param, cron_expression,
                       retry_count, retry_interval, monitor_timeout, creator, updater)
SELECT '渠道每日简报 Job', 1, 'channelDailyBriefJob', NULL, '0 0 8 * * ?', 0, 0, 0, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM infra_job WHERE handler_name = 'channelDailyBriefJob' AND deleted = b'0');

-- 47. 中标公告自动发现：默认不开启外网检索（status=2 暂停），需要时手动启用
INSERT INTO infra_job (name, status, handler_name, handler_param, cron_expression,
                       retry_count, retry_interval, monitor_timeout, creator, updater)
SELECT '渠道中标公告检索 Job（默认停用，未开启外网检索）', 2, 'channelBidNoticeJob', NULL, '0 0 9 * * ?', 0, 0, 0, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM infra_job WHERE handler_name = 'channelBidNoticeJob' AND deleted = b'0');
