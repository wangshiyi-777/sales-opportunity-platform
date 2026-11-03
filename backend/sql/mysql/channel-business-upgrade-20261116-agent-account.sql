-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-11-16）：后台智能体系统账号
--
-- 用途：把生产的后台智能体系统账号写成可重建的 SQL（此前只在生产库里手工配过）。
--   后台任务 / 排队表没有登录态，融光要求「发起运行必须有真实登录用户」，
--   所以给租户配一个**只读**的系统账号，用它发起后台运行。
--
-- 说明：
--   - 这是**只读**后台账号：角色 agent_system 只挂 4 个查询 / 查看类权限，
--     **不是超级管理员**，不能写业务数据。
--   - 角色数据权限 = 全部数据（data_scope=1）：后台分析要读全部项目，可接受。
--   - 配置：channel.agent.system-user-id 要配成 226（见 docs/HANDOFF.md「10. 部署」）。
--   - 幂等：可重复执行（INSERT 用 WHERE NOT EXISTS，UPDATE 覆盖乱码也可重复执行）。
--   - 租户：角色 system_role 落 tenant 0，用户 system_users 落 tenant 1（与生产一致）。
-- ============================================================================
SET NAMES utf8mb4;

-- 1) 角色：后台智能体（只读，全部数据权限）------------------------------------------------
INSERT INTO system_role (id, name, code, sort, data_scope, data_scope_dept_ids, status, type, remark, creator, updater, tenant_id)
SELECT 161, '后台智能体', 'agent_system', 999, 1, '', 0, 2, '融光后台分析用的只读账号', 'system', 'system', 0
WHERE NOT EXISTS (SELECT 1 FROM system_role WHERE id = 161);

-- 2) 用户：后台智能体系统账号（tenant 1）--------------------------------------------------
INSERT INTO system_users (id, username, password, nickname, remark, dept_id, post_ids, email, mobile, sex, avatar, status, login_ip, login_date, creator, updater, tenant_id)
SELECT 226, 'agent_system', '$2a$04$YjqAuzTuwAxgqV4QMi5J6OuiJkSfwcp.XYiEnvPRJeEEgUAWcsoeS', '后台智能体', NULL, NULL, NULL, '', '', 0, '', 0, '', NULL, 'system', 'system', 1
WHERE NOT EXISTS (SELECT 1 FROM system_users WHERE id = 226);

-- 3) 角色-菜单：按权限标识关联，只挂 4 个查询 / 查看类权限（不硬编码菜单 id）---------------
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT 161, m.id, 'system', 'system', 0 FROM system_menu m
WHERE m.deleted = b'0' AND m.permission IN ('channel:ai-run:query','channel:assistant:query','channel:project-dev:query','channel:dev-code:view')
  AND NOT EXISTS (SELECT 1 FROM system_role_menu rm WHERE rm.role_id=161 AND rm.menu_id=m.id AND rm.deleted=b'0');

-- 4) 修正乱码：生产库里这两处是 UTF-8 被当 cp1252 存进去的乱码，覆盖成正确中文 ---------------
UPDATE system_users SET nickname='后台智能体' WHERE id=226 AND username='agent_system';
UPDATE system_role SET name='后台智能体', remark='融光后台分析用的只读账号' WHERE id=161 AND code='agent_system';

-- 回滚（按需执行）：
--   DELETE FROM system_role_menu WHERE role_id=161;
--   DELETE FROM system_users WHERE id=226;
--   DELETE FROM system_role WHERE id=161;
