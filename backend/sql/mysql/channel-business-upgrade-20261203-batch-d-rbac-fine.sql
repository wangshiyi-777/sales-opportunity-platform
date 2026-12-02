-- 三期批次 1：七角色、七大原子能力权限点、菜单收敛、台账明细折叠目录。
-- 依据 docs/product/三期精细化权限矩阵与移动端工作台升级方案.md §1、§3.1、§5 批次 1。
-- 可重复执行。
SET NAMES utf8mb4;

-- ============================================================
-- 1) 角色：新增商务主管 / 现场实施；商务跟单收紧为「仅本人+协作」
-- ============================================================
INSERT INTO system_role (name, code, sort, data_scope, status, type, remark, creator, updater, tenant_id)
SELECT seed.name, seed.code, seed.sort, seed.data_scope, 0, 2, seed.remark, 'system', 'system', tenants.id
FROM (
  SELECT '商务主管' name, 'channel_sales_mgr' code, 15 sort, 4 data_scope, '看本部门及以下的商机、目标与复盘（不含老板私账）' remark UNION ALL
  SELECT '现场实施', 'channel_impl' code, 35, 5, '驻场交付：可看最终客户对接人、更新名下交付事项、拍照传验收单'
) seed
CROSS JOIN (SELECT 0 id UNION SELECT id FROM system_tenant WHERE deleted = b'0') tenants
WHERE NOT EXISTS (SELECT 1 FROM system_role r
                  WHERE r.tenant_id = tenants.id AND r.code = seed.code AND r.deleted = b'0');

-- 商务跟单：全量 -> 仅本人 + 显式协作
UPDATE system_role SET data_scope = 5, updater = 'system'
WHERE code = 'channel_sales' AND deleted = b'0';

-- 财务：全量 -> 仅本人（行由 ChannelAccessContext.financeVisibility 精确放行）。
-- 不改这一步的话，visibility() 会因 getAll()=true 提前 return "1=1"，财务起点过滤永远不生效。
UPDATE system_role SET data_scope = 5, updater = 'system'
WHERE code = 'channel_finance' AND deleted = b'0';

-- ============================================================
-- 2) 新增权限点：最终客户联系方式（实施/PM/商务/主管/总控可见，纯研发不可见）
-- ============================================================
SET @channel_root_id = (SELECT id FROM system_menu WHERE path = '/channel' AND deleted = b'0' ORDER BY id LIMIT 1);

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, creator, updater)
SELECT '查看最终客户对接人', 'channel:customer-contact:view', 3, 110, COALESCE(@channel_root_id, 0), '', '', '', 0, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM system_menu m
                  WHERE m.permission = 'channel:customer-contact:view' AND m.deleted = b'0');

-- 交付事项「流转」独立成一条（原 update 被当成创建+流转两用，研发要给流转不给创建）
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, creator, updater)
SELECT '交付事项流转状态', 'channel:delivery-item:update-status', 3, 111, COALESCE(@channel_root_id, 0), '', '', '', 0, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM system_menu m
                  WHERE m.permission = 'channel:delivery-item:update-status' AND m.deleted = b'0');

-- ============================================================
-- 3) 台账明细：折叠目录，收纳旧独立 CRUD 页，仅总控可见
-- ============================================================
-- 定位：不再按固定 id 7005 盲改（该 id 在旧库可能被其他菜单占用，盲改会改错名字）。
-- 先找 path='ledger-detail' 的菜单；没有就用 component_name='ChannelLedgerDetailGroup' 识别；
-- 都没有才新建（不指定 id，由自增分配）。找到后用法都走 @ledger_detail_id。
-- 可重复执行：存在则跳过创建，UPDATE 只改目标行；若旧行被软删过则一并恢复，避免重复建出第二行。
SET @ledger_detail_id = (
  SELECT id FROM system_menu
  WHERE path = 'ledger-detail' OR component_name = 'ChannelLedgerDetailGroup'
  ORDER BY (deleted = b'0') DESC, (path = 'ledger-detail') DESC, id LIMIT 1
);

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, component_name,
                         status, visible, keep_alive, always_show, creator, updater, deleted)
SELECT '台账明细', '', 2, 1, COALESCE(@channel_root_id, 0), 'ledger-detail', 'ep:files',
       'Layout', 'ChannelLedgerDetailGroup', 0, b'1', b'1', b'0', 'system', 'system', b'0'
FROM DUAL
WHERE @channel_root_id IS NOT NULL
  AND @ledger_detail_id IS NULL;

-- 新建后重新取一次 id（走 path，保证拿到刚插入的那一行）
SET @ledger_detail_id = COALESCE(@ledger_detail_id, (
  SELECT id FROM system_menu WHERE path = 'ledger-detail' ORDER BY id LIMIT 1
));

-- 只校正命中的这一行（按 path / component_name 定位，而不是按 id）
UPDATE system_menu SET name = '台账明细', path = 'ledger-detail', icon = 'ep:files',
       component = 'Layout', component_name = 'ChannelLedgerDetailGroup',
       visible = b'1', always_show = b'0', deleted = b'0', updater = 'system'
WHERE @ledger_detail_id IS NOT NULL AND id = @ledger_detail_id;

-- 把旧独立 CRUD 页挂进台账明细（只改父级，不动页面本身）
UPDATE system_menu SET parent_id = @ledger_detail_id, updater = 'system'
WHERE @ledger_detail_id IS NOT NULL AND deleted = b'0'
  AND path IN ('deal', 'money', 'contract-delivery', 'party-overview', 'debt', 'opportunity',
               'receivable', 'receipt', 'invoice', 'contract', 'change', 'acceptance',
               'renewal', 'bid-calendar', 'intelligence', 'saved-search', 'competitor')
  AND parent_id = @channel_root_id;

-- ============================================================
-- 4) 角色授权：按七角色矩阵重整（先清掉本脚本管理的几条，再重新授予）
-- ============================================================
-- 4.1 收回财务的成员贡献（方案 §3.4：财务详情页不该看到成员产出面板）
DELETE rm FROM system_role_menu rm
JOIN system_role r ON r.id = rm.role_id AND r.deleted = b'0'
JOIN system_menu m ON m.id = rm.menu_id AND m.deleted = b'0'
WHERE r.code = 'channel_finance' AND m.permission = 'channel:member-share:query';

-- 4.2 商务主管：把商务的全部权限 + 部门数据权限
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT mgr.id, rm.menu_id, 'system', 'system', mgr.tenant_id
FROM system_role mgr
JOIN system_role sales ON sales.code = 'channel_sales' AND sales.tenant_id = mgr.tenant_id AND sales.deleted = b'0'
JOIN system_role_menu rm ON rm.role_id = sales.id AND rm.deleted = b'0'
WHERE mgr.code = 'channel_sales_mgr' AND mgr.deleted = b'0'
  AND NOT EXISTS (SELECT 1 FROM system_role_menu x
                  WHERE x.role_id = mgr.id AND x.menu_id = rm.menu_id AND x.deleted = b'0');

-- 商务主管额外：目标与复盘
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT r.id, m.id, 'system', 'system', r.tenant_id
FROM system_role r
JOIN system_menu m ON m.deleted = b'0'
  AND (m.component IN ('channel/reviewboard/index') OR m.path = 'review-board')
WHERE r.code = 'channel_sales_mgr' AND r.deleted = b'0'
  AND NOT EXISTS (SELECT 1 FROM system_role_menu x
                  WHERE x.role_id = r.id AND x.menu_id = m.id AND x.deleted = b'0');

-- 4.2b 商务主管：收回老板私密的渠道欠款总账（历史上可能已被授过，脚本要能清掉）
DELETE rm FROM system_role_menu rm
JOIN system_role r ON r.id = rm.role_id AND r.deleted = b'0'
JOIN system_menu m ON m.id = rm.menu_id AND m.deleted = b'0'
WHERE r.code IN ('channel_sales_mgr', 'channel_sales', 'channel_pm', 'channel_impl', 'channel_dev', 'channel_finance')
  AND (m.path = 'ledger' OR m.component = 'channel/ledger/index');

-- 4.3 现场实施：首页、项目、收件箱、交付事项、最终客户联系方式；零金额
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT r.id, m.id, 'system', 'system', r.tenant_id
FROM system_role r
JOIN system_menu m ON m.deleted = b'0'
WHERE r.code = 'channel_impl' AND r.deleted = b'0'
  AND (
    m.component IN ('channel/dashboard/index', 'channel/project/board', 'channel/project/detail',
                    'channel/inbox/index', 'channel/mobile/index')
    OR m.path IN ('workbench', 'project', 'inbox')
    OR m.permission IN (
      'channel:dashboard:query', 'channel:opportunity:query', 'channel:project:query',
      'channel:project-scope:query', 'channel:acceptance:query',
      'channel:delivery-item:query', 'channel:delivery-item:update-status',
      'channel:customer-contact:view',
      'channel:inbox:query', 'channel:inbox:create', 'channel:inbox:adopt', 'channel:inbox:ignore',
      'channel:task:query', 'channel:task:update', 'channel:event:query',
      -- 现场拍验收单需要能提交里程碑完成
      'channel:acceptance:confirm',
      'channel:requirement:query', 'channel:follow-up:create', 'channel:party:query'
    )
  )
  AND NOT EXISTS (SELECT 1 FROM system_role_menu x
                  WHERE x.role_id = r.id AND x.menu_id = m.id AND x.deleted = b'0');

-- 4.4 研发：补首页 / 收件箱 / 任务 / 交付事项流转（此前点不了流转、进不了首页）
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT r.id, m.id, 'system', 'system', r.tenant_id
FROM system_role r
JOIN system_menu m ON m.deleted = b'0'
WHERE r.code = 'channel_dev' AND r.deleted = b'0'
  AND (
    m.component IN ('channel/dashboard/index', 'channel/inbox/index')
    OR m.path IN ('workbench', 'inbox')
    OR m.permission IN (
      'channel:dashboard:query', 'channel:delivery-item:query', 'channel:delivery-item:update-status',
      'channel:inbox:query', 'channel:inbox:create', 'channel:inbox:adopt',
      'channel:task:query', 'channel:task:update'
    )
  )
  AND NOT EXISTS (SELECT 1 FROM system_role_menu x
                  WHERE x.role_id = r.id AND x.menu_id = m.id AND x.deleted = b'0');

-- 4.5 商务 / 主管 / PM / 总控：最终客户联系方式
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT r.id, m.id, 'system', 'system', r.tenant_id
FROM system_role r
JOIN system_menu m ON m.deleted = b'0' AND m.permission = 'channel:customer-contact:view'
WHERE r.code IN ('channel_boss', 'channel_sales_mgr', 'channel_sales', 'channel_pm') AND r.deleted = b'0'
  AND NOT EXISTS (SELECT 1 FROM system_role_menu x
                  WHERE x.role_id = r.id AND x.menu_id = m.id AND x.deleted = b'0');

-- 4.6 交付事项流转细节权限：PM / 实施 / 研发
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT r.id, m.id, 'system', 'system', r.tenant_id
FROM system_role r
JOIN system_menu m ON m.deleted = b'0' AND m.permission = 'channel:delivery-item:update-status'
WHERE r.code IN ('channel_boss', 'channel_pm', 'channel_impl', 'channel_dev') AND r.deleted = b'0'
  AND NOT EXISTS (SELECT 1 FROM system_role_menu x
                  WHERE x.role_id = r.id AND x.menu_id = m.id AND x.deleted = b'0');

-- 4.7 台账明细（按 path 定位）仅总控
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT r.id, @ledger_detail_id, 'system', 'system', r.tenant_id
FROM system_role r
WHERE r.code = 'channel_boss' AND r.deleted = b'0' AND @ledger_detail_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM system_role_menu x
                  WHERE x.role_id = r.id AND x.menu_id = @ledger_detail_id AND x.deleted = b'0');

-- 4.8 非总控角色：彻底收起旧独立 CRUD 菜单（否则侧栏还是十几项）
DELETE rm FROM system_role_menu rm
JOIN system_role r ON r.id = rm.role_id AND r.deleted = b'0'
JOIN system_menu m ON m.id = rm.menu_id AND m.deleted = b'0'
WHERE r.code IN ('channel_sales', 'channel_sales_mgr', 'channel_pm', 'channel_impl', 'channel_dev', 'channel_finance')
  AND (@ledger_detail_id IS NOT NULL AND (m.parent_id = @ledger_detail_id OR m.id = @ledger_detail_id));

-- ============================================================
-- 5) 去重：重复绑定只留一条（历史上脚本重跑导致的多余行）
-- ============================================================
DELETE rm FROM system_role_menu rm
JOIN (SELECT role_id, menu_id, MIN(id) keep_id FROM system_role_menu
      WHERE deleted = 0 GROUP BY role_id, menu_id HAVING COUNT(*) > 1) dup
  ON dup.role_id = rm.role_id AND dup.menu_id = rm.menu_id AND rm.id <> dup.keep_id
WHERE rm.deleted = 0;
