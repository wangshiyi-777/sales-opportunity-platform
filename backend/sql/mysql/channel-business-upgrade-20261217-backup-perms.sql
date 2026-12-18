-- ===================================================================================================
-- 修复：导入与备份页 403 —— 后端 ChannelBackupController 用 @PreAuthorize 校验
--      channel:backup:query / channel:backup:export，但库里从来不存在这两条权限码，
--      非超管打开「设置 › 导入与备份」必然 403（对账/下载还额外要求 channel:finance:secret）。
--
-- 处理：在「设置 › 导入与备份」(6997) 下补两条按钮权限，只授给总控（channel_boss）。
--      全部语句幂等可重跑。
-- ===================================================================================================
SET NAMES utf8mb4;

SET @import_backup_id = (SELECT id FROM system_menu WHERE path = 'import-backup' AND deleted = b'0' ORDER BY id LIMIT 1);
SET @settings_id = (SELECT id FROM system_menu WHERE path = 'settings' AND deleted = b'0' ORDER BY id LIMIT 1);

-- 1) 两条权限码：挂到「导入与备份」页；该页缺失时退到「设置」；都没有才挂到渠道根目录
SET @parent_id = COALESCE(@import_backup_id, @settings_id,
                          (SELECT id FROM system_menu WHERE path = '/channel' AND deleted = b'0' ORDER BY id LIMIT 1), 0);

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, visible, creator, updater)
SELECT '查看导入与备份', 'channel:backup:query', 3, 1, @parent_id, '', '', '', 0, b'1', 'system', 'system'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM system_menu m WHERE m.permission = 'channel:backup:query' AND m.deleted = b'0');

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, visible, creator, updater)
SELECT '导出备份', 'channel:backup:export', 3, 2, @parent_id, '', '', '', 0, b'1', 'system', 'system'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM system_menu m WHERE m.permission = 'channel:backup:export' AND m.deleted = b'0');

-- 2) 授权：只有总控拿这两条（财务/商务/PM/实施/研发都不给）
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT r.id, m.id, 'system', 'system', r.tenant_id
FROM system_role r
JOIN system_menu m ON m.deleted = b'0' AND m.permission IN ('channel:backup:query', 'channel:backup:export')
WHERE r.code = 'channel_boss' AND r.deleted = b'0'
  AND NOT EXISTS (SELECT 1 FROM system_role_menu x
                  WHERE x.role_id = r.id AND x.menu_id = m.id AND x.deleted = b'0');

-- 3) 清掉历史上误授给非总控的这些按钮（例如整目录批量授权时被顺手带上）
UPDATE system_role_menu rm
JOIN system_role r ON r.id = rm.role_id AND r.deleted = b'0'
JOIN system_menu m ON m.id = rm.menu_id AND m.deleted = b'0'
SET rm.deleted = b'1', rm.updater = 'system'
WHERE r.code <> 'channel_boss'
  AND m.permission IN ('channel:backup:query', 'channel:backup:export')
  AND rm.deleted = b'0';
