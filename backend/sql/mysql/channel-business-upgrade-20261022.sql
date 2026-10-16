-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-10-22，优化路线图阶段四：看利润和将来）
--
-- 适用：已执行过 channel-business-upgrade-20261021.sql 的环境。可重复执行。
-- 执行：mysql --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261022.sql
--
-- 内容（见 docs/product/优化路线图.md 第 6 节阶段四）：
--   33 实际成本（channel_project_cost）
--   46 最终客户回款追踪（channel_end_customer_payment）
--   16 回款预测（查询聚合，无需改表）
-- ============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 33. 实际成本
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_project_cost (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  opportunity_id bigint NOT NULL COMMENT '商机编号',
  cost_type varchar(16) NOT NULL COMMENT 'labor 人工、outsource 外包、purchase 采购、travel 差旅、other 其他',
  amount decimal(18,2) NOT NULL COMMENT '金额',
  man_days decimal(10,2) NULL COMMENT '人天（人工成本）',
  unit_price decimal(18,2) NULL COMMENT '人天单价',
  occurred_date date NOT NULL COMMENT '发生日期',
  payee varchar(200) NULL COMMENT '收款方',
  remark varchar(500) NULL COMMENT '备注',
  file_ids json NULL COMMENT '附件（infra_file 编号数组）',
  request_key varchar(100) NOT NULL COMMENT '幂等键',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_cost_request (tenant_id, request_key),
  KEY idx_cost_opp (tenant_id, deleted, opportunity_id),
  CONSTRAINT ck_cost_type CHECK (cost_type IN ('labor', 'outsource', 'purchase', 'travel', 'other')),
  CONSTRAINT ck_cost_amount CHECK (amount >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='项目实际成本';

-- ---------------------------------------------------------------------------
-- 46. 最终客户回款追踪
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_end_customer_payment (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  opportunity_id bigint NOT NULL COMMENT '商机编号',
  pay_date date NOT NULL COMMENT '最终客户付款日期',
  amount decimal(18,2) NOT NULL COMMENT '金额',
  source varchar(16) NOT NULL COMMENT 'telecom 电信告知、public 公开信息、customer 客户告知',
  remark varchar(500) NULL COMMENT '备注',
  file_ids json NULL COMMENT '凭证（infra_file 编号数组）',
  request_key varchar(100) NOT NULL COMMENT '幂等键',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_ecp_request (tenant_id, request_key),
  KEY idx_ecp_opp (tenant_id, deleted, opportunity_id),
  CONSTRAINT ck_ecp_source CHECK (source IN ('telecom', 'public', 'customer')),
  CONSTRAINT ck_ecp_amount CHECK (amount > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='最终客户回款追踪';
