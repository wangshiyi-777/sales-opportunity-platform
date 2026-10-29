-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-11-09）
--   新方案第 5 步：「首页」= 老板四问 + 今天要做的。
--   原来的「工作台」下面挂着 经营看板 / 今天要做的 两个页面，现在合成一个「首页」。
--
-- 幂等：可重复执行。
-- ============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 1. 工作台 → 首页（直接挂页面组件，不再当目录）
-- ---------------------------------------------------------------------------
UPDATE system_menu
SET name = '首页', path = 'workbench', icon = 'ep:home-filled',
    component = 'channel/dashboard/index', component_name = 'ChannelDashboard',
    type = 1, visible = b'1', keep_alive = b'1', always_show = b'0'
WHERE id = 6986;

-- ---------------------------------------------------------------------------
-- 2. 原来的两个子页面停用（内容都进了首页；两周后连代码删）
--    注意：菜单带子节点会被前端当成目录、组件被忽略，所以必须停用子节点。
-- ---------------------------------------------------------------------------
UPDATE system_menu SET status = 1 WHERE id IN (6736, 6974);

-- ---------------------------------------------------------------------------
-- 3. 顶级入口顺序：首页 / 项目 / 渠道 / 复盘 / ...
-- ---------------------------------------------------------------------------
UPDATE system_menu SET sort = 1 WHERE id = 6986;
UPDATE system_menu SET sort = 2 WHERE id = 6998;
UPDATE system_menu SET sort = 3 WHERE id = 7000;
UPDATE system_menu SET sort = 4 WHERE id = 6990;

-- ---------------------------------------------------------------------------
-- 4. 「目标与复盘」→「复盘」：换成一份报告切周 / 月 / 年的新页面
-- ---------------------------------------------------------------------------
UPDATE system_menu
SET name = '复盘', path = 'review-board', icon = 'ep:data-analysis',
    component = 'channel/reviewboard/index', component_name = 'ChannelReviewBoard',
    type = 1, visible = b'1', keep_alive = b'1'
WHERE id = 6990;

-- ---------------------------------------------------------------------------
-- 5. 原来的「目标与复盘」合并页留一条隐藏路由（年度目标设置 / 年终总结 / 年度结账 还在这）
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
                         status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
VALUES
  (7001, '复盘明细', '', 2, 98, 6735, 'review-detail', 'ep:document', 'channel/review/index', 'ChannelReview',
   0, b'0', b'1', b'0', '1', NOW(), '1', NOW(), b'0')
ON DUPLICATE KEY UPDATE
  name = VALUES(name), parent_id = VALUES(parent_id), path = VALUES(path), icon = VALUES(icon),
  component = VALUES(component), component_name = VALUES(component_name),
  sort = VALUES(sort), type = VALUES(type), status = 0, visible = b'0', deleted = b'0';
