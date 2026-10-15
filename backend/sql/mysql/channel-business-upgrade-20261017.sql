-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-10-17，三价与电信欠款）
--
-- 适用：已执行过 channel-business-upgrade-20261016.sql 的环境。可重复执行。
-- 执行：mysql --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261017.sql
--
-- 口径：开发成本差额 = 成本价 − 约定价；实际收款差额 = 约定价 − 本方合同额（已签）。
--       正数计入电信欠款，负数单独列出不抵扣；电信还款只冲减欠款总额。
-- ============================================================================
SET NAMES utf8mb4;

-- 1. 商机增加成本价、约定价
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_opportunity ADD COLUMN cost_price decimal(18,2) NULL COMMENT ''成本价：我们报的开发成本，为空时取确认报价的我方成本'' AFTER awarded_amount',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_opportunity' AND column_name = 'cost_price');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_opportunity ADD COLUMN agreed_price decimal(18,2) NULL COMMENT ''约定价：电信约定给我们的价格，为空时取确认报价的给渠道结算价'' AFTER cost_price',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_opportunity' AND column_name = 'agreed_price');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_opportunity ADD CONSTRAINT ck_opportunity_price CHECK ((cost_price IS NULL OR cost_price >= 0) AND (agreed_price IS NULL OR agreed_price >= 0))',
    'SELECT 1') FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'channel_opportunity' AND constraint_name = 'ck_opportunity_price');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 1b. Excel 导入识别键（归属|客户|项目），反复导入时据此更新同一商机
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_opportunity ADD COLUMN import_key varchar(300) NULL COMMENT ''Excel 导入识别键：归属|客户|项目（规范化），反复导入时据此更新'' AFTER agreed_price',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_opportunity' AND column_name = 'import_key');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_opportunity ADD UNIQUE KEY uk_opportunity_import (tenant_id, import_key)',
    'SELECT 1') FROM information_schema.statistics
  WHERE table_schema = DATABASE() AND table_name = 'channel_opportunity' AND index_name = 'uk_opportunity_import');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2. 电信还款记录
CREATE TABLE IF NOT EXISTS channel_debt_repayment (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  channel_party_id bigint NULL COMMENT '还款渠道主体（如电信），可空',
  amount decimal(18,2) NOT NULL COMMENT '还款金额，冲减渠道欠款总额',
  repaid_date date NOT NULL COMMENT '还款日期',
  request_key varchar(100) NOT NULL COMMENT '录入幂等键',
  remark varchar(500) NULL COMMENT '说明',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_debt_repayment_request (tenant_id, request_key),
  KEY idx_debt_repayment_date (tenant_id, deleted, repaid_date),
  CONSTRAINT ck_debt_repayment_amount CHECK (amount > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='渠道欠款（开发成本差额、实际收款差额）还款记录';

-- 3. 菜单：开票回款 → 电信欠款
SET @finance_group_id = (SELECT parent_id FROM system_menu WHERE component='channel/receivableplan/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '电信欠款', '', 2, 5, @finance_group_id, 'debt', 'ep:money', 'channel/debt/index', 0, 'ChannelDebt'
WHERE @finance_group_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/debt/index');
SET @debt_menu_id = (SELECT id FROM system_menu WHERE component='channel/debt/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '欠款查询', 'channel:debt:query', 3, 1, @debt_menu_id, '', '', '', 0
WHERE @debt_menu_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:debt:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '登记还款', 'channel:debt:create', 3, 2, @debt_menu_id, '', '', '', 0
WHERE @debt_menu_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:debt:create');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '删除还款', 'channel:debt:delete', 3, 3, @debt_menu_id, '', '', '', 0
WHERE @debt_menu_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:debt:delete');

-- 已能登记到账的角色，默认授予欠款菜单与按钮
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT granted.role_id, added.id, 'system', 'system', granted.tenant_id
FROM system_role_menu granted
JOIN system_menu source_menu ON source_menu.id = granted.menu_id AND source_menu.permission = 'channel:receipt:create'
JOIN system_menu added ON (added.id = @debt_menu_id OR added.permission LIKE 'channel:debt:%') AND added.deleted = b'0'
WHERE granted.deleted = b'0'
AND NOT EXISTS (SELECT 1 FROM system_role_menu existing WHERE existing.role_id = granted.role_id AND existing.menu_id = added.id AND existing.deleted = b'0');

-- 4. 商机列表「导入 Excel」按钮权限；能新建商机的角色默认授予
SET @opportunity_menu_id = (SELECT id FROM system_menu WHERE component='channel/opportunity/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '导入 Excel', 'channel:opportunity:import', 3, 20, @opportunity_menu_id, '', '', '', 0
WHERE @opportunity_menu_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:opportunity:import');
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT granted.role_id, added.id, 'system', 'system', granted.tenant_id
FROM system_role_menu granted
JOIN system_menu source_menu ON source_menu.id = granted.menu_id AND source_menu.permission = 'channel:opportunity:create'
JOIN system_menu added ON added.permission = 'channel:opportunity:import' AND added.deleted = b'0'
WHERE granted.deleted = b'0'
AND NOT EXISTS (SELECT 1 FROM system_role_menu existing WHERE existing.role_id = granted.role_id AND existing.menu_id = added.id AND existing.deleted = b'0');
