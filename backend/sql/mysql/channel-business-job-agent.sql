-- ============================================================================
-- 渠道商机管理平台 定时任务注册（2026-11-16，研发闭环：深度分析(融光)推进）
--
-- 前置：先执行 quartz.sql 创建 QRTZ_* 表（Quartz JDBC JobStore 依赖）。
-- 说明：本脚本仅登记 infra_job；启动后需调用「系统管理 → 定时任务 → 同步」，
--       或执行 POST /admin-api/infra/job/sync 让 Quartz 加载调度。
-- 幂等：可重复执行。
-- ============================================================================
SET NAMES utf8mb4;

-- 研发：深度分析（融光版）推进，每 2 分钟推进一步
--   （先推进在跑的编排：查终态 → 校验 → 进下一阶段；再按研发设置的并发数开跑排队任务）
INSERT INTO infra_job (name, status, handler_name, handler_param, cron_expression,
                       retry_count, retry_interval, monitor_timeout, creator, updater)
SELECT '深度分析(融光)推进 Job', 1, 'channelDevAgentAnalyzeJob', NULL, '0 0/2 * * * ?', 0, 0, 0, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM infra_job WHERE handler_name = 'channelDevAgentAnalyzeJob' AND deleted = b'0');

-- 清理孤儿任务：channelAgentTaskJob 是 10-30 那套「后台任务框架」留下的
--   （对应 channel_agent_task 表 + 每轮查终态的后台 Job），框架代码没提交、后来改成直接调用，
--   代码里已无对应 handler 类，这条登记留着只会每轮报「找不到 handler」，故清掉。
DELETE FROM infra_job WHERE handler_name = 'channelAgentTaskJob';

-- 执行完请调用「系统管理 → 定时任务 → 同步」，或 POST /admin-api/infra/job/sync，
-- 让 Quartz 加载新增任务、并卸载已删除的孤儿任务。
