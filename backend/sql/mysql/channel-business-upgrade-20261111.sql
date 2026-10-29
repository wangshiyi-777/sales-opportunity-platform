-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-11-11）
--   新方案第 6 步（二）：「研发」变成独立空间。
--   渠道经营主菜单里不再有研发；侧边栏底部一个开关在「渠道经营 / 研发空间」之间切。
--
-- 幂等：可重复执行。
-- ============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 1. 新增根菜单「研发空间」
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
                         status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
VALUES
  (7002, '研发空间', '', 1, 6, 0, '/dev-space', 'ep:monitor', NULL, NULL,
   0, b'1', b'1', b'1', '1', NOW(), '1', NOW(), b'0')
ON DUPLICATE KEY UPDATE
  name = VALUES(name), parent_id = 0, path = VALUES(path), icon = VALUES(icon),
  sort = VALUES(sort), type = 1, status = 0, visible = b'1', deleted = b'0';

-- ---------------------------------------------------------------------------
-- 2. 研发的三个页面从「渠道经营 › 研发」挪到「研发空间」下
-- ---------------------------------------------------------------------------
UPDATE system_menu SET parent_id = 7002, path = 'dev-repository', component = 'channel/devrepository/index',
                       component_name = 'ChannelDevRepository', type = 2, visible = b'1', sort = 1
WHERE id = 6977;
UPDATE system_menu SET parent_id = 7002, path = 'dev-setting', component = 'channel/devsetting/index',
                       component_name = 'ChannelDevSetting', type = 2, visible = b'1', sort = 2
WHERE id = 6978;
UPDATE system_menu SET parent_id = 7002, path = 'dev-run-log', component = 'channel/merged/devlog/index',
                       component_name = 'ChannelDevLog', type = 2, visible = b'1', sort = 3
WHERE id = 6985;

-- ---------------------------------------------------------------------------
-- 3. 渠道经营里的「研发」分组取消
-- ---------------------------------------------------------------------------
UPDATE system_menu SET visible = b'0', status = 1 WHERE id = 6993;

-- ---------------------------------------------------------------------------
-- 4. 手机版：底部四个入口（首页 / 项目 / 渠道 / 我的）
--    不占菜单，用 visible=0 挂一条隐藏路由：https://sj.letoak.top:8443/channel/m
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
                         status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
VALUES
  (7003, '手机版', '', 2, 97, 6735, 'm', 'ep:iphone', 'channel/mobile/index', 'ChannelMobile',
   0, b'0', b'0', b'0', '1', NOW(), '1', NOW(), b'0')
ON DUPLICATE KEY UPDATE
  name = VALUES(name), parent_id = VALUES(parent_id), path = VALUES(path), icon = VALUES(icon),
  component = VALUES(component), component_name = VALUES(component_name),
  sort = VALUES(sort), type = VALUES(type), status = 0, visible = b'0', deleted = b'0';
