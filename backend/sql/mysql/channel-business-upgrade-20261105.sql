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
--   * 复盘 / 工具箱 两个分组先建出来留空，等「目标与复盘」「工具箱」两批合并页做好再填。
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

-- 钱：回款台账、电信欠款（含它下面那批还款/催款/时效的子项）
UPDATE system_menu SET parent_id = 6989, sort = 1 WHERE id = 6973;
UPDATE system_menu SET parent_id = 6989, sort = 2 WHERE id = 6899;

-- 关系：渠道与客户
UPDATE system_menu SET parent_id = 6992, sort = 1 WHERE id = 6975;

-- 研发：代码仓库、研发设置、研发日志
UPDATE system_menu SET parent_id = 6993, sort = 1 WHERE id = 6977;
UPDATE system_menu SET parent_id = 6993, sort = 2 WHERE id = 6978;
UPDATE system_menu SET parent_id = 6993, sort = 3 WHERE id = 6985;

-- 设置与其他：AI 供应商（含「供应商与模型」）、待确认的外部消息
UPDATE system_menu SET parent_id = 6994, sort = 1 WHERE id = 6970;
UPDATE system_menu SET parent_id = 6994, sort = 2 WHERE id = 6823;

-- ---------------------------------------------------------------------------
-- 3. 搬空的老分组置为不可见
--    （6736 经营看板 / 6899 电信欠款 / 6970 AI 供应商 是整块搬走的，仍然可见；
--      6973/6974/6975 是叶子页，直接改父节点）
-- ---------------------------------------------------------------------------
UPDATE system_menu SET visible = b'0'
WHERE id IN (6751, 6770, 6783, 6796, 6812, 6822, 6738, 6837, 6935, 6949, 6921, 6914,
             6962, 6911, 6912, 6913, 6908, 6909, 6910, 6976);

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
