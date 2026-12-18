-- 2026-12-18 用户确认关闭租户功能：系统只有一个租户，收起「租户管理」（含租户列表、租户套餐）菜单。
-- 只改 visible，不删菜单和路由，旧书签仍能打开；需要时把 visible 改回 b'1' 即可。可重复执行。
SET NAMES utf8mb4;
UPDATE system_menu SET visible = b'0', updater = 'cleanup-20261218'
WHERE deleted = b'0' AND visible = b'1' AND parent_id = 1 AND path = 'tenant' AND name = '租户管理';
