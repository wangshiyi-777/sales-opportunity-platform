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
--   * 复盘 / 工具箱 / 关系 这 3 个分组本身就是合并页（一个路由一层页签装若干原独立页面）；
--     钱 / 商机 / 合同与交付 / 工作台 / 研发 / 设置与其他 是目录，子项里放合并页。
--   * 合并页组件在 channel/merged/<名字>/index.vue。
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

-- 研发：代码仓库、研发日志（研发设置不单独占菜单，从代码仓库右上角进）
UPDATE system_menu SET parent_id = 6993, sort = 1 WHERE id = 6977;
UPDATE system_menu SET parent_id = 6993, sort = 2 WHERE id = 6985;

-- 设置与其他：见第 6 节（AI 设置 / 提醒规则 / 数据自检 / 系统日志 / 零散页面）

-- ---------------------------------------------------------------------------
-- 3. 搬空的老分组 / 被合并掉的页面置为不可见
--    （6736 经营看板 是整块搬走的，仍然可见）
--    6973 回款台账、6975 渠道与客户：合进了「回款与欠款」「渠道与客户」合并页
--    6899 电信欠款：整块（含下面那批还款/催款/时效的子项）合进了「回款与欠款」的页签
--    6755/6767/6780/6774：合进了「商机」；6787/6800/6797：合进了「合同」「交付项目」
--    6978 研发设置：不单独占菜单（从代码仓库右上角进）
--    6970/6971/6823/6828/6752/6950/6893/6943/6838/6841/6911：合进了第 6 节的合并页
-- ---------------------------------------------------------------------------
UPDATE system_menu SET visible = b'0'
WHERE id IN (6751, 6770, 6783, 6796, 6812, 6822, 6738, 6837, 6935, 6949, 6921, 6914,
             6962, 6911, 6912, 6913, 6908, 6909, 6910, 6976,
             6973, 6899, 6975,
             6755, 6767, 6780, 6774, 6787, 6800, 6797, 6978,
             6970, 6823, 6838, 6841);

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
-- 5. 关系 是合并页（改版样稿「⑤ 渠道与客户」）
--    渠道与客户 / 参与主体 / 主体联系人 / 渠道健康度 / 渠道上级汇总 / 合作底线规则（6 合 1）
-- ---------------------------------------------------------------------------
UPDATE system_menu
SET type = 2, path = 'relation', icon = 'ep:user',
    component = 'channel/relation/index', component_name = 'ChannelRelation'
WHERE id = 6992;

-- 钱：样稿里它下面有 3 项，所以改回目录（第 6 节挂上「回款与欠款 / 开票 / 应付与成本」）
UPDATE system_menu
SET type = 1, path = 'money', icon = 'ep:money', component = '', component_name = ''
WHERE id = 6989;

-- ---------------------------------------------------------------------------
-- 6. 第 3 批：按改版样稿把剩下的分组也收拢
--    工作台 / 商机 / 合同与交付 / 钱 / 目标与复盘 / 研发 / 设置与其他
--    合并页组件放在 channel/merged/<名字>/index.vue，页签指向原来的独立页面。
-- ---------------------------------------------------------------------------

-- 6.1 工作台：今天要做的 = 待办 + 任务
UPDATE system_menu
SET component = 'channel/merged/today/index', component_name = 'ChannelToday'
WHERE id = 6974;

-- 6.2 商机：商机列表/跟进记录/需求问题/方案版本/报价版本 合成「商机」一页；
--     再加一个「导入 Excel」入口（同一个页面挂 /import 路由，进去自动开导入抽屉）
UPDATE system_menu
SET name = '商机', component = 'channel/merged/deal/index', component_name = 'ChannelDeal', sort = 1
WHERE id = 6758;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
                         status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
VALUES
  (6996, '导入 Excel', '', 2, 2, 6987, 'import', 'ep:upload', 'channel/opportunity/index', 'ChannelImport',
   0, b'1', b'1', b'1', '1', NOW(), '1', NOW(), b'0')
ON DUPLICATE KEY UPDATE
  name = VALUES(name), parent_id = VALUES(parent_id), path = VALUES(path), icon = VALUES(icon),
  component = VALUES(component), component_name = VALUES(component_name),
  sort = VALUES(sort), type = VALUES(type), status = 0, visible = b'1', deleted = b'0';

-- 6.3 合同与交付：合同 3 合 1、交付项目 6 合 1
UPDATE system_menu
SET name = '合同', component = 'channel/merged/contract/index', component_name = 'ChannelContractMerge', sort = 1
WHERE id = 6784;

UPDATE system_menu
SET name = '交付项目', component = 'channel/merged/project/index', component_name = 'ChannelProjectMerge', sort = 2
WHERE id = 6806;

-- 6.4 钱：回款与欠款 / 开票 / 应付与成本
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
                         status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
VALUES
  (6995, '回款与欠款', '', 2, 1, 6989, 'receivable', 'ep:money', 'channel/money/index', 'ChannelMoney',
   0, b'1', b'1', b'1', '1', NOW(), '1', NOW(), b'0')
ON DUPLICATE KEY UPDATE
  name = VALUES(name), parent_id = VALUES(parent_id), path = VALUES(path), icon = VALUES(icon),
  component = VALUES(component), component_name = VALUES(component_name),
  sort = VALUES(sort), type = VALUES(type), status = 0, visible = b'1', deleted = b'0';

-- 开票（原来藏在「开票回款」分组里的「开票管理」）
UPDATE system_menu
SET parent_id = 6989, name = '开票', path = 'invoice', icon = 'ep:tickets', sort = 2,
    component = 'channel/invoice/index', component_name = 'ChannelInvoice', type = 2, visible = b'1'
WHERE id = 6893;

-- 应付与成本（原「背靠背应付」+「税率口径」）
UPDATE system_menu
SET parent_id = 6989, name = '应付与成本', path = 'payable-cost', icon = 'ep:coin', sort = 3,
    component = 'channel/merged/payablecost/index', component_name = 'ChannelPayableCost', type = 2, visible = b'1'
WHERE id = 6943;

-- 6.5 目标与复盘（原「复盘」，页签按样稿重排）
UPDATE system_menu SET name = '目标与复盘' WHERE id = 6990;

-- 6.6 研发：研发日志 = 研发日志 + AI 运行记录 + AI 工具调用
UPDATE system_menu
SET component = 'channel/merged/devlog/index', component_name = 'ChannelDevLog', sort = 2
WHERE id = 6985;

-- 6.7 设置与其他：AI 设置 / 提醒规则 / 数据自检 / 系统日志 / 零散页面

-- AI 设置（模型配置 + 调用监控 + 工具调用 + 问答记录）
UPDATE system_menu
SET parent_id = 6994, name = 'AI 设置', path = 'ai-setting', icon = 'ep:magic-stick', sort = 1,
    component = 'channel/merged/aisetting/index', component_name = 'ChannelAiSetting', type = 2, visible = b'1'
WHERE id = 6971;

-- 提醒规则（提醒规则 + 待发通知）
UPDATE system_menu
SET parent_id = 6994, name = '提醒规则', path = 'reminder', icon = 'ep:bell', sort = 2,
    component = 'channel/merged/reminder/index', component_name = 'ChannelReminderSetting', type = 2, visible = b'1'
WHERE id = 6828;

-- 数据自检
UPDATE system_menu
SET parent_id = 6994, name = '数据自检', path = 'data-check', icon = 'ep:circle-check', sort = 3,
    component = 'channel/datacheck/index', component_name = 'ChannelDataCheck', type = 2, visible = b'1'
WHERE id = 6958;

-- 系统日志（原「事件」页：业务数据的改动记录）
UPDATE system_menu
SET parent_id = 6994, name = '系统日志', path = 'system-log', icon = 'ep:document', sort = 4,
    component = 'channel/event/index', component_name = 'ChannelEvent', type = 2, visible = b'1'
WHERE id = 6752;

-- 零散页面（税率口径 / 约定价确认函 / 凭证存证）
UPDATE system_menu
SET parent_id = 6994, name = '零散页面', path = 'misc', icon = 'ep:more', sort = 5,
    component = 'channel/merged/misc/index', component_name = 'ChannelMisc', type = 2, visible = b'1'
WHERE id = 6950;
