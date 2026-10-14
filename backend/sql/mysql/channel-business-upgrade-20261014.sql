-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-10-14，分支 fix/handoff-review）
--
-- 适用：已按旧版本导入 channel-business*.sql 的环境（如测试服务器）。可重复执行。
-- 执行：mysql --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261014.sql
-- 前置：若尚未执行 ai-business.sql，请先执行（该脚本现已可重复执行）。
-- ============================================================================
SET NAMES utf8mb4;

-- 1. 应收计划增加账期天数（签约/验收触发时，到期日 = 触发日 + 账期天数）
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_receivable_plan ADD COLUMN payment_term_days int NULL COMMENT ''账期天数：签约/验收触发时到期日=触发日+账期天数'' AFTER due_date',
    'SELECT 1')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_receivable_plan' AND column_name = 'payment_term_days');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_receivable_plan ADD CONSTRAINT ck_receivable_term CHECK (payment_term_days IS NULL OR payment_term_days BETWEEN 0 AND 3650)',
    'SELECT 1')
  FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'channel_receivable_plan' AND constraint_name = 'ck_receivable_term');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2. 外部消息：审批、登记发送拆分为独立按钮权限
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '外部消息审批', 'channel:notification-draft:approve', 3, 6, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component = 'channel/notificationdraft/index' AND parent.deleted = b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission = 'channel:notification-draft:approve');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '外部消息登记发送', 'channel:notification-draft:send', 3, 7, parent.id, '', '', '', 0
FROM system_menu parent WHERE parent.component = 'channel/notificationdraft/index' AND parent.deleted = b'0'
AND NOT EXISTS (SELECT 1 FROM system_menu existing WHERE existing.permission = 'channel:notification-draft:send');

-- 兼容旧行为：已拥有「外部消息修改」权限的角色，默认同时授予审批与发送；如需职责分离，请在角色管理中取消勾选
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT granted.role_id, added.id, 'system', 'system', granted.tenant_id
FROM system_role_menu granted
JOIN system_menu updater_menu ON updater_menu.id = granted.menu_id AND updater_menu.permission = 'channel:notification-draft:update'
JOIN system_menu added ON added.permission IN ('channel:notification-draft:approve', 'channel:notification-draft:send') AND added.deleted = b'0'
WHERE granted.deleted = b'0'
AND NOT EXISTS (SELECT 1 FROM system_role_menu existing WHERE existing.role_id = granted.role_id AND existing.menu_id = added.id AND existing.deleted = b'0');

-- 3. 单租户部署的提醒规则租户修正（可选，确认后取消注释执行）
-- 旧版 channel-business-init.sql 默认把提醒规则写到 tenant 1，而单租户模式下业务数据都在 tenant 0。
-- 当前因租户插件关闭仍能运行；若将来开启多租户，规则会对 tenant 0 的数据失效。确认服务器只有单租户数据后执行：
-- UPDATE channel_reminder_rule SET tenant_id = 0 WHERE tenant_id = 1
--   AND NOT EXISTS (SELECT 1 FROM (SELECT code FROM channel_reminder_rule WHERE tenant_id = 0 AND deleted = b'0') t0
--                   WHERE t0.code = channel_reminder_rule.code);
