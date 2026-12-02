-- 第一批：同步既有里程碑结构、初始化五类岗位和金额权限。
-- 在既有渠道菜单与 20261115 里程碑升级之后执行。此脚本可重复执行。
SET NAMES utf8mb4;

-- 1) channel_acceptance 加列（MySQL 8 没有 ADD COLUMN IF NOT EXISTS，用元数据判断）-----
SET @ddl = IF(
  (SELECT COUNT(*) FROM information_schema.columns
     WHERE table_schema = DATABASE() AND table_name = 'channel_acceptance' AND column_name = 'sort_no') = 0,
  'ALTER TABLE channel_acceptance ADD COLUMN sort_no int NOT NULL DEFAULT 0 COMMENT ''同项目内排序，越小越靠前'' AFTER kind',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF(
  (SELECT COUNT(*) FROM information_schema.columns
     WHERE table_schema = DATABASE() AND table_name = 'channel_acceptance' AND column_name = 'offset_days') = 0,
  'ALTER TABLE channel_acceptance ADD COLUMN offset_days int NULL COMMENT ''相对本方合同签订日的累计天数，用于按签约日排计划日期'' AFTER planned_date',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

CREATE TABLE IF NOT EXISTS `channel_milestone_template`
(
    `id`          bigint       NOT NULL AUTO_INCREMENT COMMENT '编号',
    `name`        varchar(100) NOT NULL COMMENT '模板名称',
    `steps`       json         NOT NULL COMMENT '步骤数组：[{"name":"需求设计","days":5}]，最后一步为终验',
    `is_default`  bit(1)       NOT NULL DEFAULT b'0' COMMENT '是否默认模板',
    `remark`      varchar(500) NULL COMMENT '说明',
    `creator`     varchar(64)  DEFAULT '' COMMENT '创建者',
    `create_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater`     varchar(64)  DEFAULT '' COMMENT '更新者',
    `update_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     bit(1)       NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `tenant_id`   bigint       NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`),
    KEY `idx_milestone_template_default` (`tenant_id`, `deleted`, `is_default`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='里程碑模板';

UPDATE system_menu SET visible=b'0', updater='system'
WHERE component='channel/sharelink/index' AND deleted=b'0';

SET @channel_project_menu_id = (
  SELECT id FROM system_menu WHERE component='channel/project/board' AND deleted=b'0' ORDER BY id LIMIT 1
);
SET @channel_root_menu_id = (SELECT id FROM system_menu WHERE path='/channel' AND deleted=b'0' ORDER BY id LIMIT 1);

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, creator, updater)
SELECT seed.name, seed.permission, 3, 90, COALESCE(@channel_project_menu_id, @channel_root_menu_id), '', '', '', 0, 'system', 'system'
FROM (
  SELECT '内部底账' name, 'channel:finance:secret' permission UNION ALL
  SELECT '售前金额', 'channel:finance:presales' UNION ALL
  SELECT '正式合同及应收', 'channel:finance:contract' UNION ALL
  SELECT '成本与应付核算', 'channel:finance:cost-accounting' UNION ALL
  SELECT '立项派单', 'channel:project:assign' UNION ALL
  SELECT '变更评估', 'channel:change:assess' UNION ALL
  SELECT '变更确认', 'channel:change:settle' UNION ALL
  SELECT '正式合同催收查看', 'channel:collection:query' UNION ALL
  SELECT '正式合同催收登记', 'channel:collection:manage' UNION ALL
  SELECT '新增应付', 'channel:payable:create' UNION ALL
  SELECT '修改应付与确认付款', 'channel:payable:update' UNION ALL
  SELECT '删除应付', 'channel:payable:delete'
) seed
-- 没有 /channel 根菜单时 parent_id 会为 NULL（列 NOT NULL，整条插入会中断），与下面按钮同级处理一样先判空
WHERE @channel_root_menu_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM system_menu m WHERE m.permission=seed.permission AND m.deleted=b'0');

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, creator, updater)
SELECT seed.name, '', 2, seed.sort, @channel_root_menu_id, seed.path, seed.icon, seed.component, seed.component_name, 0, b'1', 'system', 'system'
FROM (
  SELECT '渠道与客户' name, 4 sort, 'business-contacts' path, 'ep:user' icon,
         'channel/partyoverview/index' component, 'ChannelBusinessContacts' component_name
  UNION ALL SELECT '回款台账',5,'finance-receivables','ep:money','channel/receivableledger/index','ChannelFinanceReceivables'
  UNION ALL SELECT '开票台账',6,'finance-invoices','ep:tickets','channel/invoice/index','ChannelFinanceInvoices'
  UNION ALL SELECT '应付台账',7,'finance-payables','ep:wallet','channel/payable/index','ChannelFinancePayables'
  UNION ALL SELECT '合同归档',8,'finance-archive','ep:files','channel/contractarchive/index','ChannelFinanceArchive'
) seed
WHERE @channel_root_menu_id IS NOT NULL AND NOT EXISTS (
  SELECT 1 FROM system_menu m WHERE m.parent_id=@channel_root_menu_id AND m.path=seed.path AND m.deleted=0
);

INSERT INTO system_role (name, code, sort, data_scope, status, type, creator, updater, tenant_id)
SELECT seed.name, seed.code, seed.sort, seed.data_scope, 0, 2, 'system', 'system', tenants.id
FROM (
  SELECT '管理总控' name, 'channel_boss' code, 10 sort, 1 data_scope UNION ALL
  SELECT '商务跟单', 'channel_sales', 20, 1 UNION ALL
  SELECT '项目经理', 'channel_pm', 30, 5 UNION ALL
  SELECT '研发工程师', 'channel_dev', 40, 5 UNION ALL
  SELECT '财务内勤', 'channel_finance', 50, 1
) seed
CROSS JOIN (SELECT 0 id UNION SELECT id FROM system_tenant WHERE deleted=b'0') tenants
WHERE NOT EXISTS (SELECT 1 FROM system_role r WHERE r.tenant_id=tenants.id AND r.code=seed.code AND r.deleted=b'0');

INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
WITH RECURSIVE direct_grants AS (
  SELECT r.id role_id, r.tenant_id, m.id menu_id, m.parent_id, m.type
  FROM system_role r JOIN system_menu m ON m.deleted=b'0'
  WHERE r.deleted=b'0' AND (
    (r.code='channel_boss' AND (
      m.permission LIKE 'channel:%' OR m.permission LIKE 'agent:%' OR m.permission LIKE 'system:%'
      OR m.component LIKE 'channel/%' OR m.component LIKE 'system/%' OR m.path IN ('/channel','/dev-space','/system')
    )) OR
    (r.code IN ('channel_sales','channel_pm','channel_finance') AND (
      m.component IN ('channel/dashboard/index','channel/project/board','channel/project/detail','channel/mobile/index')
      OR m.permission IN ('channel:dashboard:query','channel:task:query','channel:task:update',
                          'channel:opportunity:query','channel:project:query')
    )) OR
    (r.code IN ('channel_sales','channel_finance') AND m.permission IN (
      'channel:finance:contract','channel:contract:query','channel:contract-party:query','channel:contract-adjustment:query',
      'channel:receivable-plan:query','channel:invoice:query','channel:receipt:query','channel:receipt-allocation:query',
      'channel:receivable-ledger:query','channel:collection:query','channel:acceptance:query','channel:event:query'
    )) OR
    -- 台账外层入口页（回款/开票/应付/归档）与「渠道与客户」入口页不在这里直授：batch-d 已把旧 CRUD 页收进「台账明细」且只给总控，
    -- 这里若直授，脚本重跑会把收回的页面又还回去（B-23）。外层的显隐改由 batch-e 的 visible=b'0' 处理。
    (r.code='channel_sales' AND (
      m.permission IN (
        'channel:finance:presales','channel:project:assign','channel:collection:manage','channel:change:settle',
        'channel:opportunity:create','channel:opportunity:update','channel:opportunity:change-stage','channel:opportunity:relate',
        'channel:party:query','channel:party-contact:query','channel:opportunity-party:query','channel:follow-up:query','channel:follow-up:create',
        'channel:follow-up:update','channel:requirement:query','channel:requirement:create','channel:requirement:update',
        'channel:solution-version:query','channel:solution-version:create','channel:solution-version:update','channel:solution-version:change-status',
        'channel:solution-item:query','channel:quote-version:query','channel:quote-version:create','channel:quote-version:update',
        'channel:quote-version:change-status','channel:quote-item:query','channel:contract:create','channel:contract:update',
        'channel:contract:change-status','channel:contract:link-party','channel:contract:link-relation',
        'channel:project:create','channel:change:query','channel:change:change-status','channel:change-item:query',
        'channel:assistant:query','channel:handover:query','channel:milestone-template:query'
      )
    )) OR
    (r.code IN ('channel_pm','channel_dev') AND (
      m.component IN ('channel/devrepository/index','channel/project/detail') OR m.permission IN (
        'channel:opportunity:query','channel:project:query','channel:project-scope:query',
        'channel:change:query','channel:change-item:query','channel:project-dev:query','channel:dev-code:view'
      )
    )) OR
    (r.code='channel_pm' AND (
      m.component IN ('channel/devsetting/index','channel/merged/devlog/index') OR m.permission IN (
        'channel:acceptance:query','channel:acceptance:create','channel:acceptance:confirm','channel:event:query',
        'channel:change:assess','channel:change:create','channel:change:update','channel:change:change-status',
        'channel:project-dev:update','channel:dev-setting:query','channel:dev-setting:update','channel:requirement:query'
      )
    )) OR
    (r.code='channel_dev' AND m.permission='channel:ai-review:feedback') OR
    -- 财务同理：不再直授 finance-* 外层页，只留页面内的明细权限（成本核算、往来主体、合同调整、收付开票经办等）。
    (r.code='channel_finance' AND (
      m.permission IN (
        'channel:finance:cost-accounting','channel:party:query','channel:party:update','channel:contract:update','channel:contract-archive:query','channel:contract-archive:create',
        'channel:contract-adjustment:create','channel:contract-adjustment:update','channel:contract-adjustment:confirm',
        'channel:receivable-plan:create','channel:receivable-plan:update','channel:receivable-plan:delete','channel:receivable-plan:cancel',
        'channel:invoice:create','channel:invoice:update','channel:invoice:issue','channel:invoice:void',
        'channel:receipt:create','channel:receipt:update','channel:receipt:confirm',
        'channel:receipt-allocation:allocate','channel:receipt-allocation:reverse',
        'channel:payable:query','channel:payable:create','channel:payable:update','channel:payable:delete'
      )
    ))
  )
), menu_tree AS (
  SELECT role_id, tenant_id, menu_id, parent_id, type FROM direct_grants
  UNION DISTINCT
  SELECT g.role_id, g.tenant_id, parent.id, parent.parent_id, parent.type
  FROM menu_tree g JOIN system_menu parent ON parent.id=g.parent_id AND parent.deleted=b'0'
  WHERE g.type<>3
)
SELECT menu_tree.role_id, menu_tree.menu_id, 'system', 'system', menu_tree.tenant_id
FROM menu_tree
WHERE NOT EXISTS (
  SELECT 1 FROM system_role_menu rm WHERE rm.role_id=menu_tree.role_id AND rm.menu_id=menu_tree.menu_id AND rm.deleted=b'0'
);
