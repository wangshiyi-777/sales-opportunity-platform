-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-10-21，优化路线图阶段三：接单把关）
--
-- 适用：已执行过 channel-business-upgrade-20261020.sql 的环境。可重复执行。
-- 执行：mysql --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261021.sql
--
-- 内容（见 docs/product/优化路线图.md 第 6 节阶段三）：
--   13 接单影响预估（商机新增预计合同价 expected_contract_amount）
--   14 渠道画像（channel_party_profile 快照表）
--   50 合作底线规则（channel_party_rule）
-- ============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 13. 接单影响预估：预计合同价
-- ---------------------------------------------------------------------------
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_opportunity ADD COLUMN expected_contract_amount decimal(18,2) NULL COMMENT ''预计合同价（接单影响预估用）''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_opportunity' AND column_name = 'expected_contract_amount');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 50. 合作底线规则（只提示，不拦截）
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_party_rule (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  channel_party_id bigint NULL COMMENT '渠道主体，为空即全局规则',
  rule_type varchar(32) NOT NULL COMMENT 'agreed_cost_floor 约定价/成本价下限、contract_agreed_floor 合同价/约定价下限、party_debt_cap 单渠道欠款上限、project_gap_cap 单项目差额上限',
  threshold decimal(18,4) NOT NULL COMMENT '阈值：比率为小数（如 0.8），金额为元',
  enabled bit(1) NOT NULL DEFAULT b'1' COMMENT '是否启用',
  remark varchar(500) NULL COMMENT '说明',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  KEY idx_party_rule (tenant_id, deleted, channel_party_id),
  CONSTRAINT ck_party_rule_type CHECK (rule_type IN ('agreed_cost_floor', 'contract_agreed_floor', 'party_debt_cap', 'project_gap_cap'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='合作底线规则（只提示，不拦截）';

-- ---------------------------------------------------------------------------
-- 14. 渠道画像（每晚 Quartz 计算，按日留存快照）
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_party_profile (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  channel_party_id bigint NOT NULL COMMENT '渠道主体',
  stat_date date NOT NULL COMMENT '统计日期（快照日）',
  months int NOT NULL DEFAULT 12 COMMENT '统计窗口月数，0 表示全部',
  project_count int NOT NULL DEFAULT 0 COMMENT '项目数',
  contract_amount decimal(18,2) NOT NULL DEFAULT 0 COMMENT '合同额',
  avg_price_cut decimal(8,4) NULL COMMENT '平均压价幅度 =（成本价−合同价）÷成本价',
  avg_collection_days int NULL COMMENT '平均回款周期（天）',
  current_debt decimal(18,2) NOT NULL DEFAULT 0 COMMENT '当前欠款',
  promise_fulfill_rate decimal(8,4) NULL COMMENT '承诺兑现率',
  last_repayment_date date NULL COMMENT '最近还款日',
  extra json NULL COMMENT '扩展指标',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_profile_party_date (tenant_id, channel_party_id, stat_date, months),
  KEY idx_profile_date (tenant_id, deleted, stat_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='渠道画像快照';

-- ---------------------------------------------------------------------------
-- 菜单与权限：合作底线规则
-- ---------------------------------------------------------------------------
SET @party_menu_id = (SELECT id FROM system_menu WHERE component='channel/party/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '合作底线规则', 'channel:party-rule:query', 2, 20, @party_menu_id, 'partyrule', '', 'channel/partyrule/index', 0
WHERE @party_menu_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:party-rule:query');
