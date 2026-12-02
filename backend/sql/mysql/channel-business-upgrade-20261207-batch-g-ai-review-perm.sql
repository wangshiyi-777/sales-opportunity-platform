-- 四期批次 G：补 AI 评审反馈按钮权限（AGENTS.md「只用库里真实存在的权限码」）
--
-- 背景：`ChannelAiReviewController./feedback` 要求 `channel:ai-review:feedback`，
-- 但 system_menu 里从来没有这个权限码，导致这个按钮对所有人都是死的。
-- 这里补一个按钮权限，挂到「研发」页面菜单（6977）下，并授给已有 `channel:project-dev:query` 的角色。
--
-- 可重复执行。

SET NAMES utf8mb4;

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, component_name,
                         status, visible, keep_alive, always_show, creator, updater, deleted)
SELECT 'AI 评审反馈', 'channel:ai-review:feedback', 3, 5, 6977, '', '', NULL, NULL,
       0, b'1', b'1', b'0', 'system', 'system', b'0'
FROM DUAL
WHERE EXISTS (SELECT 1 FROM system_menu WHERE id = 6977 AND deleted = b'0')
  AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission = 'channel:ai-review:feedback' AND deleted = b'0');

-- 授给「当前拥有研发查看权限」的角色（总控、PM、研发）
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT DISTINCT rm.role_id, target.id, 'system', 'system', rm.tenant_id
FROM system_role_menu rm
JOIN system_menu source ON source.id = rm.menu_id AND source.deleted = b'0'
JOIN system_menu target ON target.deleted = b'0' AND target.permission = 'channel:ai-review:feedback'
WHERE source.permission = 'channel:project-dev:query'
  AND rm.deleted = b'0'
  AND NOT EXISTS (SELECT 1 FROM system_role_menu x
                  WHERE x.role_id = rm.role_id AND x.menu_id = target.id AND x.deleted = b'0');
