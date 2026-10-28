-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-11-05，菜单分组重组）
--
-- 适用：已执行过 channel-business-upgrade-20261104.sql 的环境。可重复执行。
--
-- 背景：原来渠道经营下面平铺了 26 个分组，侧边栏又长又乱。按全站改版样稿
--       「① 整体框架」把菜单收成 9 个分组：工作台 / 商机 / 合同与交付 / 钱 /
--       复盘 / 工具箱 / 关系 / 研发 / 设置与其他。
--
-- 说明：
--   * 只搬「显示」的页面，隐藏页面原地不动（它们是页面内部跳转用的，改路径容易断链）。
--   * 老的、搬空的分组统一置为不可见。
--   * 复盘 / 工具箱 / 钱 / 关系 这 4 个分组本身就是合并页（一个路由一层页签装若干原独立页面）。
--   * 菜单没有角色绑定（超管看全部），所以不用动 system_role_menu。
-- ============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 1. 新建 9 个分组
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
                         status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
VALUES
  (6986, '工作台',     '', 1, 1, 6735, 'workbench',         'ep:home-filled',  '', '', 0, b'1', b'1', b'1', '1', NOW(), '1', NOW(), b'0'),
  (6987, '商机',       '', 1, 2, 6735, 'deal',              'ep:briefcase',    '', '', 0, b'1', b'1', b'1', '1', NOW(), '1', NOW(), b'0'),
  (6988, '合同与交付', '', 1, 3, 6735, 'contract-delivery', 'ep:document',     '', '', 0, b'1', b'1', b'1', '1', NOW(), '1', NOW(), b'0'),
  (6989, '钱',         '', 1, 4, 6735, 'money',             'ep:money',        '', '', 0, b'1', b'1', b'1', '1', NOW(), '1', NOW(), b'0'),
  (6990, '复盘',       '', 1, 5, 6735, 'review-board',      'ep:data-analysis','', '', 0, b'1', b'1', b'1', '1', NOW(), '1', NOW(), b'0'),
  (6991, '工具箱',     '', 1, 6, 6735, 'toolbox',           'ep:tools',        '', '', 0, b'1', b'1', b'1', '1', NOW(), '1', NOW(), b'0'),
  (6992, '关系',       '', 1, 7, 6735, 'relation',          'ep:user',         '', '', 0, b'1', b'1', b'1', '1', NOW(), '1', NOW(), b'0'),
  (6993, '研发',       '', 1, 8, 6735, 'dev-center',        'ep:monitor',      '', '', 0, b'1', b'1', b'1', '1', NOW(), '1', NOW(), b'0'),
  (6994, '设置与其他', '', 1, 9, 6735, 'settings',          'ep:setting',      '', '', 0, b'1', b'1', b'1', '1', NOW(), '1', NOW(), b'0')
ON DUPLICATE KEY UPDATE
  name = VALUES(name), parent_id = VALUES(parent_id), path = VALUES(path), icon = VALUES(icon),
  sort = VALUES(sort), type = VALUES(type), status = 0, visible = b'1', deleted = b'0';

-- ---------------------------------------------------------------------------
-- 2. 把显示的页面搬到对应分组
--    （只动显示项；隐藏的页面原地不动，避免内部跳转断链）
-- ---------------------------------------------------------------------------

-- 工作台：经营看板、今天要做的
UPDATE system_menu SET parent_id = 6986, sort = 1 WHERE id = 6736;
UPDATE system_menu SET parent_id = 6986, sort = 2, name = '今天要做的' WHERE id = 6974;

-- 商机：商机列表、跟进记录、需求问题、方案版本、报价版本
UPDATE system_menu SET parent_id = 6987, sort = 1 WHERE id = 6758;
UPDATE system_menu SET parent_id = 6987, sort = 2 WHERE id = 6755;
UPDATE system_menu SET parent_id = 6987, sort = 3 WHERE id = 6767;
UPDATE system_menu SET parent_id = 6987, sort = 4 WHERE id = 6780;
UPDATE system_menu SET parent_id = 6987, sort = 5 WHERE id = 6774;

-- 合同与交付：合同列表、合同调整、交付项目、需求变更、项目验收
UPDATE system_menu SET parent_id = 6988, sort = 1 WHERE id = 6784;
UPDATE system_menu SET parent_id = 6988, sort = 2 WHERE id = 6787;
UPDATE system_menu SET parent_id = 6988, sort = 3 WHERE id = 6806;
UPDATE system_menu SET parent_id = 6988, sort = 4 WHERE id = 6800;
UPDATE system_menu SET parent_id = 6988, sort = 5 WHERE id = 6797;

-- 钱 / 关系：不搬子页面了，这两个分组本身就是合并页（见第 5 节）

-- 研发：代码仓库、研发设置、研发日志
UPDATE system_menu SET parent_id = 6993, sort = 1 WHERE id = 6977;
UPDATE system_menu SET parent_id = 6993, sort = 2 WHERE id = 6978;
UPDATE system_menu SET parent_id = 6993, sort = 3 WHERE id = 6985;

-- 设置与其他：AI 供应商（含「供应商与模型」）、待确认的外部消息
UPDATE system_menu SET parent_id = 6994, sort = 1 WHERE id = 6970;
UPDATE system_menu SET parent_id = 6994, sort = 2 WHERE id = 6823;

-- ---------------------------------------------------------------------------
-- 3. 搬空的老分组 / 被合并掉的页面置为不可见
--    （6736 经营看板 / 6970 AI 供应商 是整块搬走的，仍然可见）
--    6973 回款台账、6975 渠道与客户：合进了「回款与欠款」「渠道与客户」合并页
--    6899 电信欠款：整块（含下面那批还款/催款/时效的子项）合进了「回款与欠款」的页签
-- ---------------------------------------------------------------------------
UPDATE system_menu SET visible = b'0'
WHERE id IN (6751, 6770, 6783, 6796, 6812, 6822, 6738, 6837, 6935, 6949, 6921, 6914,
             6962, 6911, 6912, 6913, 6908, 6909, 6910, 6976,
             6973, 6899, 6975);

-- 「钱」「关系」要当合并页用，就<b>不能有子节点</b>：前端生成路由时，有子节点的节点会被
-- 当成目录（渲染 router-view），挂在它身上的 component 会被忽略，内容区就是空白。
-- 上一次迁移把这三个页面挂到了「钱」「关系」下面，这里退回到渠道经营根节点（仍然是隐藏的）。
UPDATE system_menu SET parent_id = 6735 WHERE id IN (6973, 6899, 6975);

-- ---------------------------------------------------------------------------
-- 4. 复盘 / 工具箱 两个分组本身就是合并页（一层页签装若干原独立页面）
--    （像「经营看板」那样：目录节点直接带组件，侧边栏就是一项）
-- ---------------------------------------------------------------------------
UPDATE system_menu
SET type = 2, path = 'review-board', icon = 'ep:data-line',
    component = 'channel/review/index', component_name = 'ChannelReview'
WHERE id = 6990;

UPDATE system_menu
SET type = 2, path = 'toolbox', icon = 'ep:tools',
    component = 'channel/toolbox/index', component_name = 'ChannelToolbox'
WHERE id = 6991;

-- ---------------------------------------------------------------------------
-- 5. 钱 / 关系 也是合并页（改版样稿「② 回款与欠款」「⑤ 渠道与客户」）
--    钱：电信欠款 / 应收计划 / 到账流水 / 核销记录 / 还款承诺 / 回款台账 / 诉讼时效（7 合 1）
--    关系：渠道与客户 / 参与主体 / 主体联系人 / 渠道健康度 / 渠道上级汇总 / 合作底线规则（6 合 1）
-- ---------------------------------------------------------------------------
UPDATE system_menu
SET type = 2, path = 'money', icon = 'ep:money',
    component = 'channel/money/index', component_name = 'ChannelMoney'
WHERE id = 6989;

UPDATE system_menu
SET type = 2, path = 'relation', icon = 'ep:user',
    component = 'channel/relation/index', component_name = 'ChannelRelation'
WHERE id = 6992;
