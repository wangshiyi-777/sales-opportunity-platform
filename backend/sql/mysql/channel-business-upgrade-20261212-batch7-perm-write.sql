-- 审查批次 7（安全与权限补齐）：提成规则 / 年度目标 / 合作底线规则 / 时间投入 的写操作补专用权限码。
-- 背景（R4-08）：这四个菜单的 create/update/delete 之前仅挂 :query 只读权限码，只读权一旦下发即等于授予写权限。
-- 本脚本新增独立写权限码（每个菜单 create/update/delete，时间投入为 create/delete）。
-- 授予策略（用户 2026-12-12 决定「保持 wsy2 现有能力」）：按 system_role_menu 的实际持有关系动态授予——
--   谁能用对应的 :query 按钮，就同时获得该模块的写权限码（不写死角色 id，也不额外扩大他人权限）。
--   sales 角色的开票 / 确认到账等其它权限不受影响（本脚本只碰下面这 11 个新码）。
-- 幂等可重跑：所有 INSERT 都用 NOT EXISTS 兜底，重复执行不会产生重复行。

SET NAMES utf8mb4;

-- ============================================================
-- 0) 定位四个模块 :query 按钮所在行的 parent_id（新按钮挂到它的父节点下）
--    注：:query 本身也是 type=3 按钮，其 parent_id 指向菜单页；新写按钮必须与其同级，故取 parent_id 而非 id 本身。
-- ============================================================
SET @commission_parent_id = (SELECT parent_id FROM system_menu WHERE permission = 'channel:commission-rule:query' AND deleted = b'0' LIMIT 1);
SET @annual_parent_id     = (SELECT parent_id FROM system_menu WHERE permission = 'channel:annual-target:query' AND deleted = b'0' LIMIT 1);
SET @partyrule_parent_id  = (SELECT parent_id FROM system_menu WHERE permission = 'channel:party-rule:query' AND deleted = b'0' LIMIT 1);
SET @timeentry_parent_id  = (SELECT parent_id FROM system_menu WHERE permission = 'channel:time-entry:query' AND deleted = b'0' LIMIT 1);

-- ============================================================
-- 1) 新增按钮权限点（type=3 按钮，挂到对应模块菜单下；仅当父节点存在且权限码不存在时插入）
-- ============================================================
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '新增提成规则', 'channel:commission-rule:create', 3, 2, @commission_parent_id, '', '', '', 0
WHERE @commission_parent_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission = 'channel:commission-rule:create');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '修改提成规则', 'channel:commission-rule:update', 3, 3, @commission_parent_id, '', '', '', 0
WHERE @commission_parent_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission = 'channel:commission-rule:update');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '删除提成规则', 'channel:commission-rule:delete', 3, 4, @commission_parent_id, '', '', '', 0
WHERE @commission_parent_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission = 'channel:commission-rule:delete');

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '新增年度目标', 'channel:annual-target:create', 3, 2, @annual_parent_id, '', '', '', 0
WHERE @annual_parent_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission = 'channel:annual-target:create');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '修改年度目标', 'channel:annual-target:update', 3, 3, @annual_parent_id, '', '', '', 0
WHERE @annual_parent_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission = 'channel:annual-target:update');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '删除年度目标', 'channel:annual-target:delete', 3, 4, @annual_parent_id, '', '', '', 0
WHERE @annual_parent_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission = 'channel:annual-target:delete');

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '新增合作底线规则', 'channel:party-rule:create', 3, 2, @partyrule_parent_id, '', '', '', 0
WHERE @partyrule_parent_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission = 'channel:party-rule:create');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '修改合作底线规则', 'channel:party-rule:update', 3, 3, @partyrule_parent_id, '', '', '', 0
WHERE @partyrule_parent_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission = 'channel:party-rule:update');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '删除合作底线规则', 'channel:party-rule:delete', 3, 4, @partyrule_parent_id, '', '', '', 0
WHERE @partyrule_parent_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission = 'channel:party-rule:delete');

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '登记时间投入', 'channel:time-entry:create', 3, 2, @timeentry_parent_id, '', '', '', 0
WHERE @timeentry_parent_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission = 'channel:time-entry:create');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '删除时间投入', 'channel:time-entry:delete', 3, 3, @timeentry_parent_id, '', '', '', 0
WHERE @timeentry_parent_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission = 'channel:time-entry:delete');

-- ============================================================
-- 2) 动态授予：持有某模块 :query 的角色，同时获得该模块对应的写权限码（= 保持现有可用范围）
--    每个模块用「持有 :query 的 role_id」JOIN「对应写码 menu_id」插入，幂等。
-- ============================================================
-- 2.1 提成规则
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT q.role_id, m.id, 'system', 'system', q.tenant_id
FROM system_role_menu q
JOIN system_menu qm ON qm.id = q.menu_id AND qm.permission = 'channel:commission-rule:query' AND qm.deleted = b'0'
JOIN system_menu m ON m.deleted = b'0'
    AND m.permission IN ('channel:commission-rule:create', 'channel:commission-rule:update', 'channel:commission-rule:delete')
WHERE q.deleted = b'0'
  AND NOT EXISTS (SELECT 1 FROM system_role_menu x WHERE x.role_id = q.role_id AND x.menu_id = m.id AND x.deleted = b'0');

-- 2.2 年度目标
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT q.role_id, m.id, 'system', 'system', q.tenant_id
FROM system_role_menu q
JOIN system_menu qm ON qm.id = q.menu_id AND qm.permission = 'channel:annual-target:query' AND qm.deleted = b'0'
JOIN system_menu m ON m.deleted = b'0'
    AND m.permission IN ('channel:annual-target:create', 'channel:annual-target:update', 'channel:annual-target:delete')
WHERE q.deleted = b'0'
  AND NOT EXISTS (SELECT 1 FROM system_role_menu x WHERE x.role_id = q.role_id AND x.menu_id = m.id AND x.deleted = b'0');

-- 2.3 合作底线规则
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT q.role_id, m.id, 'system', 'system', q.tenant_id
FROM system_role_menu q
JOIN system_menu qm ON qm.id = q.menu_id AND qm.permission = 'channel:party-rule:query' AND qm.deleted = b'0'
JOIN system_menu m ON m.deleted = b'0'
    AND m.permission IN ('channel:party-rule:create', 'channel:party-rule:update', 'channel:party-rule:delete')
WHERE q.deleted = b'0'
  AND NOT EXISTS (SELECT 1 FROM system_role_menu x WHERE x.role_id = q.role_id AND x.menu_id = m.id AND x.deleted = b'0');

-- 2.4 时间投入
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT q.role_id, m.id, 'system', 'system', q.tenant_id
FROM system_role_menu q
JOIN system_menu qm ON qm.id = q.menu_id AND qm.permission = 'channel:time-entry:query' AND qm.deleted = b'0'
JOIN system_menu m ON m.deleted = b'0'
    AND m.permission IN ('channel:time-entry:create', 'channel:time-entry:delete')
WHERE q.deleted = b'0'
  AND NOT EXISTS (SELECT 1 FROM system_role_menu x WHERE x.role_id = q.role_id AND x.menu_id = m.id AND x.deleted = b'0');
