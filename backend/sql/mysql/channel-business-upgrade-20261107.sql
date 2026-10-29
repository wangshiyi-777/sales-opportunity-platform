-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-11-07）
--   新方案第 3 步：「项目」把 商机 / 合同与交付 / 钱 三个入口收成一个。
--   一个商机就是一个项目，从线索一直到收完钱；原来的商机、合同、交付项目、应收
--   都进这一张表（表结构不动，只改入口和页面）。
--
-- 幂等：可重复执行。
-- ============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 1. 新增顶级入口「项目」（挂在 渠道经营 6735 下）
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
                         status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
VALUES
  (6998, '项目', '', 1, 2, 6735, 'project', 'ep:folder-opened', 'channel/project/board', 'ChannelProjectBoard',
   0, b'1', b'1', b'1', '1', NOW(), '1', NOW(), b'0')
ON DUPLICATE KEY UPDATE
  name = VALUES(name), parent_id = VALUES(parent_id), path = VALUES(path), icon = VALUES(icon),
  component = VALUES(component), component_name = VALUES(component_name),
  sort = VALUES(sort), type = VALUES(type), status = 0, visible = b'1', deleted = b'0';

-- ---------------------------------------------------------------------------
-- 2. 商机 / 合同与交付 / 钱 三个入口先隐藏（内容都进了「项目」；两周后连代码删）
--    新方案主菜单最终是：首页 / 项目 / 渠道 / 复盘 / 设置
-- ---------------------------------------------------------------------------
UPDATE system_menu SET visible = b'0' WHERE id IN (6987, 6988, 6989);

-- ---------------------------------------------------------------------------
-- 3. 重排剩下的顶级入口顺序
-- ---------------------------------------------------------------------------
UPDATE system_menu SET sort = 1 WHERE id = 6986;  -- 工作台（首页）
UPDATE system_menu SET sort = 3 WHERE id = 6990;  -- 目标与复盘（复盘）
UPDATE system_menu SET sort = 4 WHERE id = 6992;  -- 关系（渠道）
UPDATE system_menu SET sort = 5 WHERE id = 6993;  -- 研发
UPDATE system_menu SET sort = 6 WHERE id = 6991;  -- 工具箱
UPDATE system_menu SET sort = 7 WHERE id = 6994;  -- 设置与其他

-- ---------------------------------------------------------------------------
-- 4. 项目详情（从线索到收完钱一页到底）：不占菜单，用 visible=0 挂一条隐藏路由
--    注意：不能挂在「项目」(6998) 下——带子节点会被前端当成目录、组件被忽略（白屏）。
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
                         status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
VALUES
  (6999, '项目详情', '', 2, 99, 6735, 'project/detail', 'ep:document', 'channel/project/detail', 'ChannelProjectDetail',
   0, b'0', b'0', b'0', '1', NOW(), '1', NOW(), b'0')
ON DUPLICATE KEY UPDATE
  name = VALUES(name), parent_id = VALUES(parent_id), path = VALUES(path), icon = VALUES(icon),
  component = VALUES(component), component_name = VALUES(component_name),
  sort = VALUES(sort), type = VALUES(type), status = 0, visible = b'0', deleted = b'0';
