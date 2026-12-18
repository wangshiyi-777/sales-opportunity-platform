-- ===================================================================================================
-- 修复：现场实施（channel_impl）登录后拿不到左侧「渠道经营」导航
--
-- 现象：channel_impl 已有 6735 下的全部叶子菜单授权，但缺根菜单 6735（path='/channel'）。
--      前端 buildMenus 以根节点为树根，根缺失 → 整棵渠道菜单树渲染不出来，只剩空白侧栏。
--
-- 处理：给每个租户的 channel_impl 角色补授根菜单 6735。幂等可重跑。
-- ===================================================================================================
SET NAMES utf8mb4;

SET @channel_root_id = (SELECT id FROM system_menu WHERE path = '/channel' AND parent_id = 0 AND deleted = b'0' ORDER BY id LIMIT 1);

INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT r.id, @channel_root_id, 'system', 'system', r.tenant_id
FROM system_role r
WHERE r.code = 'channel_impl' AND r.deleted = b'0'
  AND @channel_root_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM system_role_menu x
                  WHERE x.role_id = r.id AND x.menu_id = @channel_root_id AND x.deleted = b'0');
