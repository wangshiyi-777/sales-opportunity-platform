-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-11-16）：后台智能体系统账号
--
-- 用途：把生产的后台智能体系统账号写成可重建的 SQL（此前只在生产库里手工配过）。
--   后台任务 / 排队表没有登录态，融光要求「发起运行必须有真实登录用户」，
--   所以配一个**只读**的系统账号，用它发起后台运行。
--
-- 说明：
--   - 这是**只读**后台账号：角色 agent_system 只挂 4 个查询 / 查看类权限，
--     **不是超级管理员**，不能写业务数据。
--   - 角色数据权限 = 全部数据（data_scope=1）：后台分析要读全部项目，可接受。
--   - 配置：channel.agent.system-user-id 要配成 226（见 docs/HANDOFF.md「10. 部署」）。
--   - 密码：写死的是**随机生成、原文已丢弃**的哈希（bcrypt cost 10），谁都不知道原文，
--     所以这个账号登录不了（它只在后台发起运行时被引用，不需要登录）。
--   - 租户：角色 system_role / 角色菜单 / 用户角色落 tenant 0，用户 system_users 落 tenant 1（与生产一致）。
--     生产以 SPRING_PROFILES_ACTIVE=local,server 启动，application-local.yaml 里 sales.tenant.enable=false，
--     多租户过滤是关的，所以这里的租户号不一致不影响使用。若以后开启多租户，需把这四处统一成同一个租户。
--   - 幂等：可重复执行。
-- ============================================================================
SET NAMES utf8mb4;

-- 1) 角色：后台智能体（只读，全部数据权限）------------------------------------------------
INSERT INTO system_role (id, name, code, sort, data_scope, data_scope_dept_ids, status, type, remark, creator, updater, tenant_id)
SELECT 161, '后台智能体', 'agent_system', 999, 1, '', 0, 2, '融光后台分析用的只读账号', 'system', 'system', 0
WHERE NOT EXISTS (SELECT 1 FROM system_role WHERE id = 161);

-- 2) 用户：后台智能体系统账号（tenant 1）--------------------------------------------------
--    密码哈希为随机生成、原文已丢弃；下面的 UPDATE 会把已有账号的密码一并重置成它。
INSERT INTO system_users (id, username, password, nickname, remark, dept_id, post_ids, email, mobile, sex, avatar, status, login_ip, login_date, creator, updater, tenant_id)
SELECT 226, 'agent_system', '$2a$10$SWw63rFvB06n..sf/At12u8PR6BIqZmvgc8Suul2HCfVeFgef5gBC', '后台智能体', NULL, NULL, NULL, '', '', 0, '', 0, '', NULL, 'system', 'system', 1
WHERE NOT EXISTS (SELECT 1 FROM system_users WHERE id = 226);

-- 2b) 重置密码：原来的哈希是弱成本（$2a$04）且写进了 git，换成随机哈希
UPDATE system_users SET password = '$2a$10$SWw63rFvB06n..sf/At12u8PR6BIqZmvgc8Suul2HCfVeFgef5gBC'
WHERE id = 226 AND username = 'agent_system';

-- 3) 用户-角色：把用户 226 挂到角色 161（少了这条，重建库后账号没有任何权限）-----------------
INSERT INTO system_user_role (user_id, role_id, creator, updater, tenant_id)
SELECT 226, 161, 'system', 'system', 0
WHERE NOT EXISTS (SELECT 1 FROM system_user_role WHERE user_id = 226 AND role_id = 161 AND deleted = b'0');

-- 4) 角色-菜单：按权限标识关联，只挂 4 个查询 / 查看类权限（不硬编码菜单 id）---------------
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT 161, m.id, 'system', 'system', 0 FROM system_menu m
WHERE m.deleted = b'0' AND m.permission IN ('channel:ai-run:query','channel:assistant:query','channel:project-dev:query','channel:dev-code:view')
  AND NOT EXISTS (SELECT 1 FROM system_role_menu rm WHERE rm.role_id=161 AND rm.menu_id=m.id AND rm.deleted=b'0');

-- 5) 修正乱码：生产库里这两处是 UTF-8 被当 cp1252 存进去的乱码，覆盖成正确中文 ---------------
UPDATE system_users SET nickname='后台智能体' WHERE id=226 AND username='agent_system';
UPDATE system_role SET name='后台智能体', remark='融光后台分析用的只读账号' WHERE id=161 AND code='agent_system';

-- 回滚（按需执行）：
--   DELETE FROM system_user_role WHERE user_id=226 AND role_id=161;
--   DELETE FROM system_role_menu WHERE role_id=161;
--   DELETE FROM system_users WHERE id=226;
--   DELETE FROM system_role WHERE id=161;
