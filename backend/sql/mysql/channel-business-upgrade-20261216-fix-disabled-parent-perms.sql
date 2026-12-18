-- 修复：20261110 停用了一批已并入「设置」页签的旧子页面（status=1），
-- 但这些页面下的按钮权限（提醒规则、税率口径、数据自检、系统日志、消息草稿、经营看板查询）也随父菜单一起失效：
-- 权限列表只收启用菜单，导致非超管拿不到这些权限码、前端 checkPermi 恒为 false（例如「角色群推送」按钮永远不显示）。
-- 处理：把按钮菜单挂到仍启用的上级（设置 / 首页），旧页面本身保持停用。只改 parent_id，可重复执行。
UPDATE system_menu c
JOIN system_menu p ON p.id = c.parent_id
SET c.parent_id = p.parent_id, c.updater = 'fix-20261216'
WHERE p.id IN (6736, 6752, 6823, 6828, 6950, 6958)
  AND p.status = 1
  AND c.type = 3
  AND c.deleted = b'0';
