-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-10-18，优化路线图阶段一）
--
-- 适用：已执行过 channel-business-upgrade-20261017.sql 的环境。可重复执行。
-- 执行：mysql --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261018.sql
--
-- 内容（见 docs/product/优化路线图.md）：
--   第 64 条 回款通道与通道费：结算方式、回款通道；通道费单独留存，不计欠款
--          实际收款差额 = 约定价 − 合同价 − 签约时扣的通道费；未收 = 合同价 − 已收 − 回款时扣的通道费
--   第 2 条  补齐缺价格：商机可标记「不计欠款」
--   第 63 条 备注时间线解析：解析结果的人工修正
--   第 3 条  导入变化记录与撤回：导入批次、逐项变化
--   第 20 条 导入校验：名称别名
--   第 7 条  收拾系统：隐藏用不到的菜单（工作流程/审批、框架自带的文档链接）
-- ============================================================================
SET NAMES utf8mb4;

-- 64-1. 商机增加结算方式、回款通道
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_opportunity ADD COLUMN settlement_method varchar(16) NULL COMMENT ''结算方式：bidding 招投标、cloud 云公司、selection 甄选（经季总）'' AFTER import_key',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_opportunity' AND column_name = 'settlement_method');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_opportunity ADD COLUMN collection_party_id bigint NULL COMMENT ''回款通道主体（如季总），为空表示直接回款'' AFTER settlement_method',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_opportunity' AND column_name = 'collection_party_id');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_opportunity ADD CONSTRAINT ck_opportunity_settlement CHECK (settlement_method IS NULL OR settlement_method IN (''bidding'', ''cloud'', ''selection''))',
    'SELECT 1') FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'channel_opportunity' AND constraint_name = 'ck_opportunity_settlement');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 64-2. 回款通道费
CREATE TABLE IF NOT EXISTS channel_collection_fee (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  opportunity_id bigint NOT NULL COMMENT '商机编号',
  collection_party_id bigint NOT NULL COMMENT '回款通道主体（如季总）',
  deduct_mode varchar(16) NOT NULL COMMENT '扣法：contract 签约时扣（合同价因此变低）、receipt 回款时扣（实收少于应收）',
  rate decimal(6,4) NULL COMMENT '费率，例如 0.06；直接扣金额时为空',
  base_amount decimal(18,2) NULL COMMENT '计费基数，例如约定价',
  amount decimal(18,2) NOT NULL COMMENT '通道费金额',
  occurred_date date NOT NULL COMMENT '发生日期',
  request_key varchar(100) NOT NULL COMMENT '录入幂等键',
  source varchar(1000) NULL COMMENT '原话或备注原文',
  remark varchar(500) NULL COMMENT '说明',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_collection_fee_request (tenant_id, request_key),
  KEY idx_collection_fee_opp (tenant_id, deleted, opportunity_id),
  KEY idx_collection_fee_party (tenant_id, deleted, collection_party_id),
  CONSTRAINT ck_collection_fee_mode CHECK (deduct_mode IN ('contract', 'receipt')),
  CONSTRAINT ck_collection_fee_amount CHECK (amount > 0 AND (rate IS NULL OR (rate > 0 AND rate < 1)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='回款通道费（季总经手回款收取的费用），单独留存，不计欠款';

-- 2-1. 商机「不计欠款」标记（不经电信的直签项目等）
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_opportunity ADD COLUMN debt_exempt bit(1) NOT NULL DEFAULT b''0'' COMMENT ''不计入电信欠款（如不经电信的直签项目）'' AFTER collection_party_id',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_opportunity' AND column_name = 'debt_exempt');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_opportunity ADD COLUMN debt_exempt_reason varchar(200) NULL COMMENT ''不计欠款原因'' AFTER debt_exempt',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_opportunity' AND column_name = 'debt_exempt_reason');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 63-1. 备注解析人工修正
CREATE TABLE IF NOT EXISTS channel_import_remark_fix (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  import_key varchar(300) NOT NULL COMMENT 'Excel 导入识别键（归属|客户|项目）',
  text_hash char(32) NOT NULL COMMENT '备注条目哈希（日期写法 + 内容）',
  fixed_kind varchar(16) NULL COMMENT '修正后的类型：receipt、invoice、sign、won、bid、quote、no_progress、other、ignore',
  fixed_date date NULL COMMENT '修正后的日期',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_remark_fix (tenant_id, import_key, text_hash)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Excel 备注解析的人工修正，下次导入同一条不再问';

-- 3-1. 导入批次与逐项变化
CREATE TABLE IF NOT EXISTS channel_import_batch (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  file_name varchar(255) NOT NULL COMMENT '原文件名',
  file_hash char(64) NOT NULL COMMENT '文件 SHA-256，用于识别重复导入',
  status varchar(16) NOT NULL COMMENT 'applied 已应用、reverted 已撤回、partial 部分撤回',
  row_count int NOT NULL DEFAULT 0 COMMENT '表中项目行数',
  stats json NULL COMMENT '新建、更新、跳过、失败及各类变化计数',
  debt_before json NULL COMMENT '导入前欠款汇总（含按渠道）',
  debt_after json NULL COMMENT '导入后欠款汇总（含按渠道）',
  applied_time datetime NOT NULL COMMENT '导入完成时间',
  reverted_time datetime NULL COMMENT '撤回时间',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  KEY idx_import_batch_hash (tenant_id, file_hash),
  KEY idx_import_batch_time (tenant_id, deleted, applied_time),
  CONSTRAINT ck_import_batch_status CHECK (status IN ('applied', 'reverted', 'partial'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Excel 导入批次';

CREATE TABLE IF NOT EXISTS channel_import_change (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  batch_id bigint NOT NULL COMMENT '导入批次',
  seq int NOT NULL COMMENT '执行顺序，撤回时倒序',
  opportunity_id bigint NULL COMMENT '商机编号',
  import_key varchar(300) NULL COMMENT 'Excel 导入识别键',
  change_type varchar(32) NOT NULL COMMENT 'create_opportunity、settlement、price、stage、follow_up、create_contract、contract_amount、contract_date、create_plan、invoice、receipt、create_party',
  target_type varchar(32) NULL COMMENT '业务记录类型',
  target_id bigint NULL COMMENT '新建或修改的业务记录编号',
  before_value json NULL COMMENT '修改前（撤回时恢复）',
  after_value json NULL COMMENT '修改后',
  message varchar(500) NULL COMMENT '可读说明',
  reverted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否已撤回',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  KEY idx_import_change_batch (tenant_id, batch_id, seq),
  KEY idx_import_change_opp (tenant_id, opportunity_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Excel 导入逐项变化（用于查看与撤回）';

-- 20-1. 名称别名
CREATE TABLE IF NOT EXISTS channel_name_alias (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  kind varchar(16) NOT NULL DEFAULT 'party' COMMENT '类型：party 主体（客户、渠道）',
  alias varchar(200) NOT NULL COMMENT '别名（规范化：去空白、小写）',
  canonical_name varchar(200) NOT NULL COMMENT '规范名称',
  party_id bigint NULL COMMENT '对应主体',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_name_alias (tenant_id, kind, alias)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='名称别名：Excel 中同一客户/渠道的不同写法，确认后导入时自动合并';

-- 7-1. 隐藏用不到的菜单：只改 visible，不删菜单、不动权限，以后需要时把 visible 改回 b'1' 即可
--      工作流程（审批流，/bpm）；框架自带的「作者动态」「Boot 开发文档」「Cloud 开发文档」外链
--      渠道报备、撞单保护在本系统中没有对应模块，无需处理
UPDATE system_menu SET visible = b'0'
WHERE parent_id = 0 AND deleted = b'0'
  AND (path = '/bpm' OR path IN ('https://www.channel-sales.cn', 'https://doc.channel-sales.cn/', 'https://cloud.channel-sales.cn'));
