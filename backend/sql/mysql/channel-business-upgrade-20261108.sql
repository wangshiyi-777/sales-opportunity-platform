-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-11-08）
--   新方案第 4 步：「渠道」= 每个渠道一本账（渠道账）。
--   一个页面看一个渠道的还欠 / 今年还了 / 承诺兑现率 / 诉讼时效 / 账目流水
--   以及 还款承诺 · 催款 · 对账 · 联系人 · 合作底线 · 按项目。
--
-- 幂等：可重复执行。
-- ============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 1. 新增顶级入口「渠道」（挂在 渠道经营 6735 下）
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
                         status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
VALUES
  (7000, '渠道', '', 1, 3, 6735, 'ledger', 'ep:notebook', 'channel/ledger/index', 'ChannelLedger',
   0, b'1', b'1', b'1', '1', NOW(), '1', NOW(), b'0')
ON DUPLICATE KEY UPDATE
  name = VALUES(name), parent_id = VALUES(parent_id), path = VALUES(path), icon = VALUES(icon),
  component = VALUES(component), component_name = VALUES(component_name),
  sort = VALUES(sort), type = VALUES(type), status = 0, visible = b'1', deleted = b'0';

-- ---------------------------------------------------------------------------
-- 2. 「关系」先隐藏：渠道与客户 / 主体 / 联系人 / 健康度 / 规则 都在渠道账里看
--    新方案主菜单最终是：首页 / 项目 / 渠道 / 复盘 / 设置
-- ---------------------------------------------------------------------------
UPDATE system_menu SET visible = b'0' WHERE id = 6992;

-- ---------------------------------------------------------------------------
-- 3. 重排顶级入口顺序
-- ---------------------------------------------------------------------------
UPDATE system_menu SET sort = 1 WHERE id = 6986;  -- 工作台（首页）
UPDATE system_menu SET sort = 2 WHERE id = 6998;  -- 项目
UPDATE system_menu SET sort = 3 WHERE id = 7000;  -- 渠道
UPDATE system_menu SET sort = 4 WHERE id = 6990;  -- 目标与复盘（复盘）
UPDATE system_menu SET sort = 5 WHERE id = 6993;  -- 研发
UPDATE system_menu SET sort = 6 WHERE id = 6991;  -- 工具箱
UPDATE system_menu SET sort = 7 WHERE id = 6994;  -- 设置与其他
