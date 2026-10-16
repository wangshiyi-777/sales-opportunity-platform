-- ============================================================================
-- 渠道风险提醒定时任务注册（幂等，可重复执行）
--
-- 前置：先执行 quartz.sql 创建 QRTZ_* 表（Quartz JDBC JobStore 依赖）。
-- 说明：本脚本仅登记 infra_job；启动后需调用「系统管理 → 定时任务 → 同步」，
--       或执行 POST /admin-api/infra/job/sync 让 Quartz 加载调度。
-- 默认每小时整点扫描一次；可在「定时任务」页面按需调整 cron。
-- ============================================================================
SET NAMES utf8mb4;

INSERT INTO infra_job (name, status, handler_name, handler_param, cron_expression,
                       retry_count, retry_interval, monitor_timeout, creator, updater)
SELECT '渠道风险提醒扫描 Job', 1, 'channelReminderJob', NULL, '0 0 * * * ?', 0, 0, 0, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM infra_job WHERE handler_name = 'channelReminderJob' AND deleted = b'0');

-- 渠道画像：每晚 2:00 计算（第 14 条）
INSERT INTO infra_job (name, status, handler_name, handler_param, cron_expression,
                       retry_count, retry_interval, monitor_timeout, creator, updater)
SELECT '渠道画像计算 Job', 1, 'channelPartyProfileJob', NULL, '0 0 2 * * ?', 0, 0, 0, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM infra_job WHERE handler_name = 'channelPartyProfileJob' AND deleted = b'0');

-- 老板周报：每周一 8:30 生成（第 4 条）
INSERT INTO infra_job (name, status, handler_name, handler_param, cron_expression,
                       retry_count, retry_interval, monitor_timeout, creator, updater)
SELECT '老板周报 Job', 1, 'channelWeeklyReportJob', NULL, '0 30 8 ? * MON', 0, 0, 0, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM infra_job WHERE handler_name = 'channelWeeklyReportJob' AND deleted = b'0');
