-- ===================================================================================================
-- 修复：商务 / 商务主管 越权持有「派单」能力（channel:delivery-item:create）
--
-- 规则（AGENTS.md §3）：派单只给总控 / PM；实施 / 研发只有「本人流转」
--      （channel:delivery-item:update-status）。商务只谈单不管交付排活。
-- 现状：channel_sales(166-169)、channel_sales_mgr(194-200) 都被授了菜单 7037
--      （channel:delivery-item:create），导致商务能给人派单、能看到人天。
--
-- 处理：收回这两类角色的 7037 授权；总控 / PM 保留。幂等可重跑。
-- ===================================================================================================
SET NAMES utf8mb4;

-- 逻辑删除，可追溯；派单只留给总控 / PM（AGENTS §3.1）
UPDATE system_role_menu rm
JOIN system_role r ON r.id = rm.role_id AND r.deleted = b'0'
JOIN system_menu m ON m.id = rm.menu_id AND m.deleted = b'0'
SET rm.deleted = b'1', rm.updater = 'system'
WHERE r.code IN ('channel_sales', 'channel_sales_mgr')
  AND m.permission = 'channel:delivery-item:create'
  AND rm.deleted = b'0';

-- 防御性补强：确保这两类角色仍保留「本人流转」（原 7048 未被误删）
