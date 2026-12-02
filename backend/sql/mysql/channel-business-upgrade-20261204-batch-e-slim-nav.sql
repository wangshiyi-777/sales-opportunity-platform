-- 四期批次 1：菜单「极简 6 项」归并 + 后端视图分类拆分。
-- 依据 docs/product/四期界面减法降噪与双维权限细化方案.md §1.1、§7 批次 1。
-- 可重复执行。
SET NAMES utf8mb4;

SET @root = (SELECT id FROM system_menu WHERE path = '/channel' AND deleted = b'0' ORDER BY id LIMIT 1);

-- ============================================================
-- 1) 首页：收起「工作台」下的二级子菜单，点「首页」直达经营看板
-- ============================================================
UPDATE system_menu SET sort = 1, component = 'channel/dashboard/index', name = '首页', updater = 'system'
WHERE id = 6986 AND deleted = b'0';

-- 二级「今天要做的」并入首页单页（菜单隐藏，路由保留兼容）
UPDATE system_menu SET visible = b'0', updater = 'system'
WHERE id IN (6736, 6974) AND deleted = b'0';

-- ============================================================
-- 2) 财务：新建合并页，4 本台账收进去；外层 4 个旧菜单隐藏（路由保留）
-- ============================================================
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, component_name,
                         status, visible, keep_alive, always_show, creator, updater, deleted)
SELECT '财务', '', 2, 4, @root, 'finance', 'ep:money', 'channel/finance/index', 'ChannelFinanceGroup',
       0, b'1', b'1', b'0', 'system', 'system', b'0'
WHERE @root IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM system_menu WHERE deleted = b'0' AND component = 'channel/finance/index');

UPDATE system_menu SET visible = b'0', updater = 'system'
WHERE deleted = b'0' AND path IN ('finance-receivables', 'finance-invoices', 'finance-payables', 'finance-archive');

-- ============================================================
-- 3) 渠道：把「渠道与客户」并入「渠道」；外层名录菜单隐藏
-- ============================================================
-- 旧「渠道（欠款账本）」「渠道与客户」两个并列入口隐藏：功能已并入新的「渠道」容器页
UPDATE system_menu SET visible = b'0', updater = 'system'
WHERE deleted = b'0' AND (path = 'business-contacts' OR (path = 'ledger' AND component = 'channel/ledger/index'));

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, component_name,
                         status, visible, keep_alive, always_show, creator, updater, deleted)
SELECT '渠道', '', 2, 3, @root, 'channel-accounts', 'ep:user', 'channel/accounts/index', 'ChannelAccounts',
       0, b'1', b'1', b'0', 'system', 'system', b'0'
WHERE @root IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM system_menu WHERE deleted = b'0' AND path = 'channel-accounts');

-- 无论新建还是已存在，都把容器页指向真正的容器组件（曾误写成 channel/ledger/index）
UPDATE system_menu SET component = 'channel/accounts/index', component_name = 'ChannelAccounts', name = '渠道', updater = 'system'
WHERE deleted = b'0' AND path = 'channel-accounts';

-- ============================================================
-- 4) 其余主入口排序与命名
-- ============================================================
UPDATE system_menu SET sort = 2, name = '项目', updater = 'system'
-- 库里的「项目」是 id=6998 / component=channel/project/board；
-- channel/merged/project/index 是早年废弃停用的旧组件，按它匹配什么都改不到
WHERE deleted = b'0'
  AND (id = 6998 OR (path = 'project' AND component IN ('channel/project/board', 'channel/merged/project/index')));

UPDATE system_menu SET sort = 5, name = '复盘', updater = 'system'
WHERE id = 6990 AND deleted = b'0';

UPDATE system_menu SET sort = 6, updater = 'system'
WHERE deleted = b'0' AND component = 'channel/settings/index';

-- 台账明细沉底（按 path 定位，不再假设固定 id 7005）
UPDATE system_menu SET sort = 98, updater = 'system'
WHERE deleted = b'0' AND path = 'ledger-detail';

-- ============================================================
-- 5) 三个「入口打架」的外层菜单收起来（功能并入顶栏抽屉 / 设置页）
-- ============================================================
UPDATE system_menu SET visible = b'0', updater = 'system'
WHERE deleted = b'0' AND component IN ('channel/inbox/index', 'channel/membercost/index', 'channel/partyoverview/index');

-- ============================================================
-- 6) 角色授权：按「极简 6 项」重排
-- ============================================================
-- 6.1 收回非召见角色对「财务」「渠道」「复盘」的可见权
DELETE rm FROM system_role_menu rm
JOIN system_role r ON r.id = rm.role_id AND r.deleted = b'0'
JOIN system_menu m ON m.id = rm.menu_id AND m.deleted = b'0'
WHERE r.code IN ('channel_pm', 'channel_impl', 'channel_dev')
  AND (m.component IN ('channel/finance/index', 'channel/accounts/index', 'channel/ledger/index')
       OR m.path IN ('finance', 'channel-accounts', 'review-board'));

-- 财务页 / 渠道页：只给总控、财务、商务主管/跟单
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT r.id, m.id, 'system', 'system', r.tenant_id
FROM system_role r
JOIN system_menu m ON m.deleted = b'0'
  AND ((m.component = 'channel/finance/index' AND r.code IN ('channel_boss', 'channel_finance'))
       OR (m.component IN ('channel/accounts/index', 'channel/ledger/index') AND m.path = 'channel-accounts'
           AND r.code IN ('channel_boss', 'channel_sales_mgr', 'channel_sales'))
       OR (m.component = 'channel/reviewboard/index' AND r.code IN ('channel_boss', 'channel_sales_mgr'))
       OR (m.component = 'channel/dashboard/index' AND r.code IN ('channel_boss', 'channel_sales_mgr', 'channel_sales', 'channel_pm', 'channel_impl', 'channel_dev', 'channel_finance'))
       OR ((m.component = 'channel/project/board' OR m.id = 6998)
           AND r.code IN ('channel_boss', 'channel_sales_mgr', 'channel_sales', 'channel_pm', 'channel_impl', 'channel_dev', 'channel_finance')))
WHERE r.deleted = b'0'
  AND NOT EXISTS (SELECT 1 FROM system_role_menu x
                  WHERE x.role_id = r.id AND x.menu_id = m.id AND x.deleted = b'0');

-- 6.2 商务 / 实施 / 研发 / PM：彻底收起外层旧台账与收件箱菜单
DELETE rm FROM system_role_menu rm
JOIN system_role r ON r.id = rm.role_id AND r.deleted = b'0'
JOIN system_menu m ON m.id = rm.menu_id AND m.deleted = b'0'
WHERE r.code IN ('channel_sales', 'channel_sales_mgr', 'channel_pm', 'channel_impl', 'channel_dev', 'channel_finance')
  AND m.path IN ('finance-receivables', 'finance-invoices', 'finance-payables', 'finance-archive',
                 'business-contacts', 'inbox', 'member-cost');

-- 6.3 去重
DELETE rm FROM system_role_menu rm
JOIN (SELECT role_id, menu_id, MIN(id) keep_id FROM system_role_menu
      WHERE deleted = 0 GROUP BY role_id, menu_id HAVING COUNT(*) > 1) d
  ON d.role_id = rm.role_id AND d.menu_id = rm.menu_id AND rm.id <> d.keep_id
WHERE rm.deleted = 0;
