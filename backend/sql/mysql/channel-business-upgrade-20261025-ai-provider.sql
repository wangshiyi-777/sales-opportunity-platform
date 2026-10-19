-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-10-25，AI 供应商/模型管理后台 - 阶段1）
--
-- 适用：已执行过 channel-business-upgrade-20261024-a7.sql 的环境。可重复执行。
-- 执行：mysql --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261025-ai-provider.sql
--
-- 内容：为 afv_api_config / afv_ai_model（融光 AI 供应商与模型）增加管理菜单与权限。
--   说明：afv_* 表与列已由 agent-module.sql 建好，这里只补菜单/权限。
-- ============================================================================
SET NAMES utf8mb4;

-- 目录：AI 供应商（挂在渠道根菜单下）
SET @channel_root_id = (SELECT id FROM system_menu WHERE parent_id = 0 AND path = '/channel' AND deleted = b'0' LIMIT 1);
INSERT INTO system_menu (name, type, sort, parent_id, path, icon, component, status)
SELECT 'AI 供应商', 1, 90, @channel_root_id, 'ai-provider', 'ep:cpu', NULL, 0
WHERE @channel_root_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM system_menu WHERE parent_id = @channel_root_id AND path = 'ai-provider' AND deleted = b'0');
SET @ai_group_id = (SELECT id FROM system_menu WHERE parent_id = @channel_root_id AND path = 'ai-provider' AND deleted = b'0' LIMIT 1);

-- 页面：接入配置 + 模型（一个页面两个标签）
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '供应商与模型', 'channel:ai-provider:query', 2, 1, @ai_group_id, 'model', 'ep:set-up', 'channel/aiprovider/index', 0, 'ChannelAiProvider'
WHERE @ai_group_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component = 'channel/aiprovider/index' AND deleted = b'0');
SET @ai_page_id = (SELECT id FROM system_menu WHERE component = 'channel/aiprovider/index' AND deleted = b'0' LIMIT 1);

-- 按钮权限：修改
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT 'AI 供应商修改', 'channel:ai-provider:update', 3, 1, @ai_page_id, '', '', '', 0
WHERE @ai_page_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission = 'channel:ai-provider:update' AND deleted = b'0');

-- 授权：查看（密钥打码显示）给能用助手的角色；修改（改密钥、接口地址）只给能管理菜单的管理员角色
INSERT INTO system_role_menu (role_id, menu_id)
SELECT DISTINCT rm.role_id, m.id
FROM system_role_menu rm
JOIN system_menu src ON src.id = rm.menu_id AND src.deleted = b'0'
JOIN system_menu m ON m.permission = 'channel:ai-provider:query' AND m.deleted = b'0'
WHERE src.permission = 'channel:assistant:query'
  AND NOT EXISTS (SELECT 1 FROM system_role_menu x WHERE x.role_id = rm.role_id AND x.menu_id = m.id);

INSERT INTO system_role_menu (role_id, menu_id)
SELECT DISTINCT rm.role_id, m.id
FROM system_role_menu rm
JOIN system_menu src ON src.id = rm.menu_id AND src.deleted = b'0'
JOIN system_menu m ON m.permission = 'channel:ai-provider:update' AND m.deleted = b'0'
WHERE src.permission = 'system:menu:update'
  AND NOT EXISTS (SELECT 1 FROM system_role_menu x WHERE x.role_id = rm.role_id AND x.menu_id = m.id);
