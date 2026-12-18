-- 2026-12-18 清理脚手架演示数据（用户确认要删）。可重复执行。
-- 全部是逻辑删除（deleted=1，updater 标记 cleanup-20261218），需要找回时按 updater 反查即可。
-- 不碰：租户 0 / 1 的业务数据、真实账号（admin / wsy2 / agent_system / probebot）、
--       在用的文件存储（infra_file_config 的 master）、短信渠道 2 / 4（其它短信模板还挂在上面）。
SET NAMES utf8mb4;

-- 1. 两个没人用的演示租户（小租户 121、测试租户 122）：租户本身 + 它们名下的角色、菜单授权、部门、公告、配置、模板、提醒规则
UPDATE system_tenant SET deleted = 1, updater = 'cleanup-20261218' WHERE id IN (121, 122) AND deleted = 0;
UPDATE system_role_menu SET deleted = 1, updater = 'cleanup-20261218' WHERE tenant_id IN (121, 122) AND deleted = 0;
UPDATE system_role SET deleted = 1, updater = 'cleanup-20261218' WHERE tenant_id IN (121, 122) AND deleted = 0;
UPDATE system_dept SET deleted = 1, updater = 'cleanup-20261218' WHERE tenant_id IN (121, 122) AND deleted = 0;
UPDATE system_notice SET deleted = 1, updater = 'cleanup-20261218' WHERE tenant_id IN (121, 122) AND deleted = 0;
UPDATE channel_config SET deleted = 1, updater = 'cleanup-20261218' WHERE tenant_id IN (121, 122) AND deleted = 0;
UPDATE channel_milestone_template SET deleted = 1, updater = 'cleanup-20261218' WHERE tenant_id IN (121, 122) AND deleted = 0;
UPDATE channel_reminder_rule SET deleted = 1, updater = 'cleanup-20261218' WHERE tenant_id IN (121, 122) AND deleted = 0;

-- 2. 演示公告、站内信、测试岗位、测试参数、演示数据权限角色（没有用户挂着）
UPDATE system_notice SET deleted = 1, updater = 'cleanup-20261218' WHERE id IN (1, 2, 4) AND deleted = 0;
UPDATE system_notify_message SET deleted = 1, updater = 'cleanup-20261218' WHERE id IN (2, 3, 4, 5, 6, 7, 8, 9, 10) AND deleted = 0;
UPDATE system_post SET deleted = 1, updater = 'cleanup-20261218'
WHERE id = 7 AND deleted = 0 AND NOT EXISTS (SELECT 1 FROM system_user_post up WHERE up.post_id = 7 AND up.deleted = 0);
UPDATE infra_config SET deleted = 1, updater = 'cleanup-20261218' WHERE id = 12 AND config_key = 'test4' AND deleted = 0;
UPDATE system_role_menu SET deleted = 1, updater = 'cleanup-20261218'
WHERE role_id = 155 AND deleted = 0 AND NOT EXISTS (SELECT 1 FROM system_user_role ur WHERE ur.role_id = 155 AND ur.deleted = 0);
UPDATE system_role SET deleted = 1, updater = 'cleanup-20261218'
WHERE id = 155 AND deleted = 0 AND NOT EXISTS (SELECT 1 FROM system_user_role ur WHERE ur.role_id = 155 AND ur.deleted = 0);

-- 3. 测试部门（没有用户、没有商机挂着）
UPDATE system_dept d SET d.deleted = 1, d.updater = 'cleanup-20261218'
WHERE d.id IN (105, 110, 111, 116, 117) AND d.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM system_users u WHERE u.dept_id = d.id AND u.deleted = 0)
  AND NOT EXISTS (SELECT 1 FROM channel_opportunity o WHERE o.owner_dept_id = d.id AND o.deleted = 0);

-- 4. 演示 OAuth2 应用（test / SSO 示例）；默认应用 1 保留，只改名
UPDATE system_oauth2_client SET deleted = 1, updater = 'cleanup-20261218' WHERE id IN (40, 41, 42) AND deleted = 0;
UPDATE system_oauth2_client SET name = '默认应用', updater = 'cleanup-20261218' WHERE id = 1 AND name = '芋道源码';

-- 5. 测试短信模板 / 邮件模板、只挂测试模板的 mock 短信渠道
UPDATE system_sms_template SET deleted = 1, updater = 'cleanup-20261218' WHERE id IN (2, 3, 6, 7, 12) AND deleted = 0;
UPDATE system_sms_channel SET deleted = 1, updater = 'cleanup-20261218'
WHERE id = 7 AND deleted = 0 AND NOT EXISTS (SELECT 1 FROM system_sms_template t WHERE t.channel_id = 7 AND t.deleted = 0);
UPDATE system_mail_template SET deleted = 1, updater = 'cleanup-20261218' WHERE id = 14 AND code = 'test_01' AND deleted = 0;

-- 6. 文件存储的「示例」配置（只删非主配置）
UPDATE infra_file_config SET deleted = 1, updater = 'cleanup-20261218'
WHERE id IN (4, 22, 24, 25, 26, 27, 28, 29, 30, 34, 35) AND master = 0 AND deleted = 0;

-- 7. 租户 1 与根部门的演示名称改成中性名称（可在「租户管理 / 部门管理」里再改）
UPDATE system_tenant SET name = '渠道商机管理平台', updater = 'cleanup-20261218' WHERE id = 1 AND name = '芋道源码';
UPDATE system_dept SET name = '总部', updater = 'cleanup-20261218' WHERE id = 100 AND name = '芋道源码';
