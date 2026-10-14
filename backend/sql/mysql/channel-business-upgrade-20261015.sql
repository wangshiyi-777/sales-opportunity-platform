-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-10-15，分支 feat/agent-driven）
--
-- 内容：开票模块（表、菜单、按钮权限、字典）。可重复执行。
-- 新装与升级都需要执行：放在 channel-business-upgrade-20261014.sql 之后。
-- 执行：mysql --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261015.sql
-- ============================================================================
SET NAMES utf8mb4;

-- 1. 开票记录表（按应收计划开票，可部分开票）
CREATE TABLE IF NOT EXISTS channel_invoice (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  opportunity_id bigint NOT NULL COMMENT '商机编号，由合同带出',
  contract_id bigint NOT NULL COMMENT '本方合同编号',
  receivable_plan_id bigint NOT NULL COMMENT '对应应收计划，一期可多张发票',
  code varchar(64) NOT NULL COMMENT '内部开票编号',
  request_key varchar(100) NOT NULL COMMENT '录入幂等键',
  invoice_no varchar(64) NULL COMMENT '发票号码，开具后填写',
  invoice_type varchar(16) NOT NULL DEFAULT 'normal' COMMENT '发票类型：normal普票、special专票',
  buyer_party_id bigint NULL COMMENT '购方主体',
  amount decimal(18,2) NOT NULL COMMENT '价税合计金额',
  tax_rate decimal(5,2) NULL COMMENT '税率%，未知可空',
  currency char(3) NOT NULL DEFAULT 'CNY' COMMENT '币种',
  issued_date date NULL COMMENT '开票日期',
  status varchar(16) NOT NULL DEFAULT 'draft' COMMENT '状态：draft待开票、issued已开票、void作废/红冲',
  void_reason text NULL COMMENT '作废或红冲原因',
  owner_user_id bigint NOT NULL COMMENT '开票负责人',
  attachment_file_ids json NULL COMMENT '发票附件编号数组',
  remark text NULL COMMENT '备注',
  lock_version int NOT NULL DEFAULT 0 COMMENT '并发版本',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_invoice_code (tenant_id, code),
  UNIQUE KEY uk_invoice_request (tenant_id, request_key),
  KEY idx_invoice_plan (tenant_id, deleted, receivable_plan_id, status),
  KEY idx_invoice_contract (tenant_id, deleted, contract_id, status),
  KEY idx_invoice_opportunity (tenant_id, deleted, opportunity_id),
  CONSTRAINT ck_invoice_amount CHECK (amount > 0),
  CONSTRAINT ck_invoice_status CHECK (status IN ('draft', 'issued', 'void')),
  CONSTRAINT ck_invoice_type CHECK (invoice_type IN ('normal', 'special')),
  CONSTRAINT ck_invoice_issued CHECK (status <> 'issued' OR (invoice_no IS NOT NULL AND issued_date IS NOT NULL)),
  CONSTRAINT ck_invoice_currency CHECK (currency = 'CNY')
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='开票记录（按应收计划，可部分开票）';

-- 2. 菜单：放在「应收计划」同级
SET @receivable_group_id = (SELECT parent_id FROM system_menu WHERE component='channel/receivableplan/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '开票管理', '', 2, 2, @receivable_group_id, 'invoice', 'ep:tickets', 'channel/invoice/index', 0, 'ChannelInvoice'
WHERE @receivable_group_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/invoice/index');
SET @invoice_menu_id = (SELECT id FROM system_menu WHERE component='channel/invoice/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '开票查询', 'channel:invoice:query', 3, 1, @invoice_menu_id, '', '', '', 0
WHERE @invoice_menu_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:invoice:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '登记待开票', 'channel:invoice:create', 3, 2, @invoice_menu_id, '', '', '', 0
WHERE @invoice_menu_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:invoice:create');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '修改待开票', 'channel:invoice:update', 3, 3, @invoice_menu_id, '', '', '', 0
WHERE @invoice_menu_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:invoice:update');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '登记已开票', 'channel:invoice:issue', 3, 4, @invoice_menu_id, '', '', '', 0
WHERE @invoice_menu_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:invoice:issue');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '作废/红冲', 'channel:invoice:void', 3, 5, @invoice_menu_id, '', '', '', 0
WHERE @invoice_menu_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:invoice:void');

-- 兼容：已能创建应收计划的角色，默认授予开票权限
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT granted.role_id, added.id, 'system', 'system', granted.tenant_id
FROM system_role_menu granted
JOIN system_menu source_menu ON source_menu.id = granted.menu_id AND source_menu.permission = 'channel:receivable-plan:create'
JOIN system_menu added ON (added.id = @invoice_menu_id OR added.permission LIKE 'channel:invoice:%') AND added.deleted = b'0'
WHERE granted.deleted = b'0'
AND NOT EXISTS (SELECT 1 FROM system_role_menu existing WHERE existing.role_id = granted.role_id AND existing.menu_id = added.id AND existing.deleted = b'0');

-- 3. 字典
INSERT INTO system_dict_type (name, type, status, creator, updater) SELECT '开票记录-状态', 'channel_invoice_status', 0, 'system', 'system' WHERE NOT EXISTS (SELECT 1 FROM system_dict_type WHERE type='channel_invoice_status');
INSERT INTO system_dict_data (sort, label, value, dict_type, status, color_type, creator, updater) SELECT 1, '待开票', 'draft', 'channel_invoice_status', 0, 'warning', 'system', 'system' WHERE NOT EXISTS (SELECT 1 FROM system_dict_data WHERE dict_type='channel_invoice_status' AND value='draft');
INSERT INTO system_dict_data (sort, label, value, dict_type, status, color_type, creator, updater) SELECT 2, '已开票', 'issued', 'channel_invoice_status', 0, 'success', 'system', 'system' WHERE NOT EXISTS (SELECT 1 FROM system_dict_data WHERE dict_type='channel_invoice_status' AND value='issued');
INSERT INTO system_dict_data (sort, label, value, dict_type, status, color_type, creator, updater) SELECT 3, '作废/红冲', 'void', 'channel_invoice_status', 0, 'danger', 'system', 'system' WHERE NOT EXISTS (SELECT 1 FROM system_dict_data WHERE dict_type='channel_invoice_status' AND value='void');
INSERT INTO system_dict_type (name, type, status, creator, updater) SELECT '开票记录-发票类型', 'channel_invoice_type', 0, 'system', 'system' WHERE NOT EXISTS (SELECT 1 FROM system_dict_type WHERE type='channel_invoice_type');
INSERT INTO system_dict_data (sort, label, value, dict_type, status, color_type, creator, updater) SELECT 1, '增值税普通发票', 'normal', 'channel_invoice_type', 0, 'primary', 'system', 'system' WHERE NOT EXISTS (SELECT 1 FROM system_dict_data WHERE dict_type='channel_invoice_type' AND value='normal');
INSERT INTO system_dict_data (sort, label, value, dict_type, status, color_type, creator, updater) SELECT 2, '增值税专用发票', 'special', 'channel_invoice_type', 0, 'success', 'system', 'system' WHERE NOT EXISTS (SELECT 1 FROM system_dict_data WHERE dict_type='channel_invoice_type' AND value='special');
