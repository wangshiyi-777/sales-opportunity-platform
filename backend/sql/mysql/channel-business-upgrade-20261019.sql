-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-10-19，优化路线图阶段二：能对账）
--
-- 适用：已执行过 channel-business-upgrade-20261018.sql 的环境。可重复执行。
-- 执行：mysql --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261019.sql
--
-- 内容（见 docs/product/优化路线图.md）：
--   第 65 条 留存利润台账：商机留存利润（原表值）、手工支出/补记
--   第 8 条  约定价凭证
--   第 1 条  渠道对账单
--   第 28 条 还款承诺跟踪
-- ============================================================================
SET NAMES utf8mb4;

-- 65-1. 商机留存利润（原表「留存利润」列）
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_opportunity ADD COLUMN retained_profit decimal(18,2) NULL COMMENT ''留存利润（原表填写的值）：电信多给我们、存在我们公司的部分；为空时按约定价−成本价的正数部分推算'' AFTER debt_exempt_reason',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_opportunity' AND column_name = 'retained_profit');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 65-2. 留存利润手工记录（支出、补记）
CREATE TABLE IF NOT EXISTS channel_retained_profit_entry (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  channel_party_id bigint NULL COMMENT '渠道（电信），为空表示未指定',
  opportunity_id bigint NULL COMMENT '关联项目，可空',
  direction varchar(8) NOT NULL COMMENT 'in 补记留存、out 支出（如商务费）',
  amount decimal(18,2) NOT NULL COMMENT '金额',
  occurred_date date NOT NULL COMMENT '发生日期',
  purpose varchar(200) NULL COMMENT '用途，如商务费',
  source varchar(1000) NULL COMMENT '原话或依据',
  request_key varchar(100) NOT NULL COMMENT '录入幂等键',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_retained_request (tenant_id, request_key),
  KEY idx_retained_party (tenant_id, deleted, channel_party_id),
  CONSTRAINT ck_retained_direction CHECK (direction IN ('in', 'out')),
  CONSTRAINT ck_retained_amount CHECK (amount > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='留存利润台账的手工记录（项目留存按约定价−成本价或原表值自动算，不存这里）';

-- 8-1. 价格凭证
CREATE TABLE IF NOT EXISTS channel_price_evidence (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  opportunity_id bigint NOT NULL COMMENT '商机编号',
  price_type varchar(16) NOT NULL COMMENT 'cost 成本价、agreed 约定价、contract 合同价',
  amount decimal(18,2) NOT NULL COMMENT '凭证中的价格',
  evidence_type varchar(16) NOT NULL COMMENT 'document 文件、email 邮件、chat 聊天、minutes 会议纪要、verbal 口头',
  occurred_date date NOT NULL COMMENT '约定发生日期',
  counterpart varchar(100) NULL COMMENT '对方经办人',
  content text NULL COMMENT '粘贴的聊天或邮件原文',
  file_ids json NULL COMMENT '截图、附件（infra_file 编号数组）',
  content_hash char(64) NOT NULL COMMENT '内容、附件、金额、日期的 SHA-256，保存后不变，供存证',
  remark varchar(500) NULL COMMENT '说明',
  request_key varchar(100) NOT NULL COMMENT '录入幂等键',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_price_evidence_request (tenant_id, request_key),
  KEY idx_price_evidence_opp (tenant_id, deleted, opportunity_id),
  CONSTRAINT ck_price_evidence_type CHECK (price_type IN ('cost', 'agreed', 'contract') AND evidence_type IN ('document', 'email', 'chat', 'minutes', 'verbal')),
  CONSTRAINT ck_price_evidence_amount CHECK (amount >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='价格凭证：约定价等是怎么谈定的（聊天、邮件、纪要、文件）';

-- 1-1. 渠道对账单
CREATE TABLE IF NOT EXISTS channel_debt_statement (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  statement_no varchar(64) NOT NULL COMMENT '对账单编号',
  channel_party_id bigint NULL COMMENT '对账渠道，为空表示全部渠道',
  as_of_date date NOT NULL COMMENT '对账截至日',
  snapshot json NOT NULL COMMENT '生成时冻结的完整内容，之后数据变化不影响',
  total_owed decimal(18,2) NOT NULL COMMENT '还欠（冗余，便于列表）',
  status varchar(16) NOT NULL DEFAULT 'draft' COMMENT 'draft 草稿、sent 已发出、confirmed 对方确认、disputed 有异议、void 作废',
  sent_time datetime NULL COMMENT '发出时间',
  confirmed_date date NULL COMMENT '对方确认日期',
  confirm_by varchar(100) NULL COMMENT '对方确认人',
  confirm_file_ids json NULL COMMENT '对方签字盖章件、确认截图',
  dispute_note text NULL COMMENT '异议说明',
  request_key varchar(100) NOT NULL COMMENT '幂等键',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_statement_no (tenant_id, statement_no),
  UNIQUE KEY uk_statement_request (tenant_id, request_key),
  KEY idx_statement_party (tenant_id, deleted, channel_party_id),
  CONSTRAINT ck_statement_status CHECK (status IN ('draft', 'sent', 'confirmed', 'disputed', 'void'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='渠道对账单（快照）';

-- 28-1. 还款承诺
CREATE TABLE IF NOT EXISTS channel_debt_promise (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  channel_party_id bigint NULL COMMENT '承诺还款的渠道',
  contact_name varchar(100) NULL COMMENT '承诺人',
  amount decimal(18,2) NULL COMMENT '承诺金额，可为空（如「年底前处理」）',
  promised_date date NOT NULL COMMENT '承诺日期（到期日）',
  made_date date NOT NULL COMMENT '做出承诺的日期',
  written bit(1) NOT NULL DEFAULT b'0' COMMENT '是否书面（用于诉讼时效）',
  source varchar(1000) NULL COMMENT '原话或来源',
  file_ids json NULL COMMENT '截图等附件',
  status varchar(16) NOT NULL DEFAULT 'open' COMMENT 'open 待兑现、partial 部分兑现、fulfilled 已兑现、broken 未兑现、cancelled 取消',
  fulfilled_amount decimal(18,2) NOT NULL DEFAULT 0 COMMENT '已兑现金额',
  fulfilled_date date NULL COMMENT '兑现完成的日期',
  request_key varchar(100) NOT NULL COMMENT '幂等键',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_promise_request (tenant_id, request_key),
  KEY idx_promise_due (tenant_id, deleted, status, promised_date),
  CONSTRAINT ck_promise_status CHECK (status IN ('open', 'partial', 'fulfilled', 'broken', 'cancelled')),
  CONSTRAINT ck_promise_amount CHECK (amount IS NULL OR amount > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='还款承诺';

CREATE TABLE IF NOT EXISTS channel_debt_promise_repayment (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  promise_id bigint NOT NULL COMMENT '承诺',
  repayment_id bigint NOT NULL COMMENT '还款',
  amount decimal(18,2) NOT NULL COMMENT '计入该承诺的金额',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_promise_repayment (tenant_id, promise_id, repayment_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='承诺与还款的关联';
