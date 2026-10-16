-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-10-20，优化路线图阶段六：收款闭环）
--
-- 适用：已执行过 channel-business-upgrade-20261019.sql 的环境。可重复执行。
-- 执行：mysql --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261020.sql
--
-- 内容（见 docs/product/优化路线图.md 第 4 节阶段六）：
--   17 签了未开票、开了未回款提醒（两条新提醒规则）
--   18 年费与续签提醒（合同按年标记 + 提醒规则）
--   5  卡了多久（查询字段，无需改表）
--   11 欠款账龄（欠款产生日，写 opportunity.debt_since_date）
--   29 催款日志（channel_collection_log）
--   30 对接人档案（联系人与凭证/承诺/催款关联，无需改表，靠 contact_id）
--   31 坏账核销（channel_debt_writeoff）
--   10 以项目抵债（channel_debt_repayment 增加 non_cash 与 offset_opportunity_id）
--   27 催款材料包（查询聚合，无需改表）
--
-- 注意：channel_reminder_rule.kind 的 CHECK 需要扩展两个新类型，
-- 且 channel_task 允许「渠道级」待办（opportunity_id 可空 + channel_party_id）。
-- ============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 17 / 18. 扩展提醒规则类型：signed_not_invoiced、invoiced_not_received、annual_fee
-- ---------------------------------------------------------------------------
SET @ddl = (SELECT IF(COUNT(*) > 0,
    'ALTER TABLE channel_reminder_rule DROP CONSTRAINT ck_reminder_kind',
    'SELECT 1') FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'channel_reminder_rule' AND constraint_name = 'ck_reminder_kind');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_reminder_rule ADD CONSTRAINT ck_reminder_kind CHECK (kind IN ('
    '''stale_opportunity'', ''solution_feedback'', ''quote_feedback'', ''own_contract_unsigned'', '
    '''overdue_receivable'', ''unconfirmed_change'', ''signed_not_invoiced'', ''invoiced_not_received'', ''annual_fee''))',
    'SELECT 1') FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'channel_reminder_rule' AND constraint_name = 'ck_reminder_kind');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 17 / 18. 默认提醒规则（阈值：签了未开票 7 天、开了未回款 30 天、年费提前 30 天）
-- ---------------------------------------------------------------------------
INSERT INTO channel_reminder_rule
  (code, name, kind, enabled, threshold_days, repeat_interval_days, notify_channels, creator, updater, tenant_id)
SELECT d.code, d.name, d.kind, b'1', d.days, 7, JSON_ARRAY('internal_task'), 'system', 'system', 0
FROM (
  SELECT 'signed_not_invoiced' AS code, '已签未开票提醒' AS name, 'signed_not_invoiced' AS kind, 7 AS days
  UNION ALL SELECT 'invoiced_not_received', '已开票未回款提醒', 'invoiced_not_received', 30
  UNION ALL SELECT 'annual_fee', '年费与续签提醒', 'annual_fee', 30
) AS d
WHERE NOT EXISTS (SELECT 1 FROM channel_reminder_rule e WHERE e.tenant_id = 0 AND e.code = d.code);

-- ---------------------------------------------------------------------------
-- 18. 合同按年（年费/续签）
-- ---------------------------------------------------------------------------
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_contract ADD COLUMN annual bit(1) NOT NULL DEFAULT b''0'' COMMENT ''是否按年（年费/续签合同）''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_contract' AND column_name = 'annual');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_contract ADD COLUMN annual_amount decimal(18,2) NULL COMMENT ''年费金额（按年合同）''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_contract' AND column_name = 'annual_amount');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 11. 欠款产生日（账龄起算，同时用于诉讼时效参考起点）
-- ---------------------------------------------------------------------------
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_opportunity ADD COLUMN debt_since_date date NULL COMMENT ''欠款产生日：本方合同签订日，无合同取赢单日；用于账龄与诉讼时效参考''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_opportunity' AND column_name = 'debt_since_date');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 10. 以项目抵债：还款增加「非现金」与关联补偿项目
-- ---------------------------------------------------------------------------
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_debt_repayment ADD COLUMN non_cash bit(1) NOT NULL DEFAULT b''0'' COMMENT ''是否非现金（以项目抵债）''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_debt_repayment' AND column_name = 'non_cash');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_debt_repayment ADD COLUMN offset_opportunity_id bigint NULL COMMENT ''抵债的补偿项目商机编号''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_debt_repayment' AND column_name = 'offset_opportunity_id');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 10. 还款方式（现金/项目补偿）
-- ---------------------------------------------------------------------------
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_debt_repayment ADD COLUMN repay_kind varchar(16) NOT NULL DEFAULT ''cash'' COMMENT ''还款方式：cash 现金、offset 项目抵债''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_debt_repayment' AND column_name = 'repay_kind');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 29. 催款日志（含对接联系人；第 30 条对接人档案复用 contact_id）
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_collection_log (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  channel_party_id bigint NULL COMMENT '渠道主体，可空',
  opportunity_id bigint NULL COMMENT '商机编号，可空',
  contact_id bigint NULL COMMENT '对接联系人（channel_party_contact）',
  log_date date NOT NULL COMMENT '催款日期',
  way varchar(16) NOT NULL COMMENT '方式：call电话、wechat微信、visit拜访、letter函件、email邮件、other',
  result varchar(32) NOT NULL COMMENT '结果：promised承诺、paid已付、rejected拒绝、no_answer未接、pushed推诿、other其他',
  next_action varchar(200) NULL COMMENT '下一步动作',
  next_date date NULL COMMENT '下次跟进日期',
  content text NULL COMMENT '沟通内容',
  file_ids json NULL COMMENT '凭证（通话记录、截图、函件）',
  request_key varchar(100) NOT NULL COMMENT '幂等键',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_collection_log_request (tenant_id, request_key),
  KEY idx_collection_log_party (tenant_id, deleted, channel_party_id, log_date),
  KEY idx_collection_log_opportunity (tenant_id, deleted, opportunity_id, log_date),
  CONSTRAINT ck_collection_log_way CHECK (way IN ('call', 'wechat', 'visit', 'letter', 'email', 'other')),
  CONSTRAINT ck_collection_log_result CHECK (result IN ('promised', 'paid', 'rejected', 'no_answer', 'pushed', 'other'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='催款日志';

-- ---------------------------------------------------------------------------
-- 31. 坏账核销（单独统计，不计入还款）
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_debt_writeoff (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  channel_party_id bigint NULL COMMENT '渠道主体，可空（表示全部）',
  opportunity_id bigint NULL COMMENT '商机编号，可空（项目级核销）',
  amount decimal(18,2) NOT NULL COMMENT '核销金额',
  reason varchar(500) NOT NULL COMMENT '核销原因',
  approve_note varchar(500) NULL COMMENT '审批说明',
  writeoff_date date NOT NULL COMMENT '核销日期',
  request_key varchar(100) NOT NULL COMMENT '幂等键',
  file_ids json NULL COMMENT '说明材料',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_writeoff_request (tenant_id, request_key),
  KEY idx_writeoff_party (tenant_id, deleted, channel_party_id, writeoff_date),
  CONSTRAINT ck_writeoff_amount CHECK (amount > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='坏账核销（单独统计，不计入还款）';

-- ---------------------------------------------------------------------------
-- 提醒任务支持渠道级（opportunity_id 可空 + channel_party_id）
-- ---------------------------------------------------------------------------
SET @ddl = (SELECT IF(COUNT(*) > 0,
    'ALTER TABLE channel_task MODIFY COLUMN opportunity_id bigint NULL COMMENT ''商机编号，渠道级待办可空''',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_task' AND column_name = 'opportunity_id' AND is_nullable = 'NO');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_task ADD COLUMN channel_party_id bigint NULL COMMENT ''渠道主体编号，渠道级待办使用'' AFTER opportunity_id',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_task' AND column_name = 'channel_party_id');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 菜单与权限：「催收」相关
-- ---------------------------------------------------------------------------
SET @debt_menu_id = (SELECT id FROM system_menu WHERE component='channel/debt/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '催款日志', 'channel:debt:collection-log', 3, 10, @debt_menu_id, '', '', '', 0
WHERE @debt_menu_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:debt:collection-log');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '坏账核销', 'channel:debt:writeoff', 3, 11, @debt_menu_id, '', '', '', 0
WHERE @debt_menu_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:debt:writeoff');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '催款材料包', 'channel:debt:collection-pack', 3, 12, @debt_menu_id, '', '', '', 0
WHERE @debt_menu_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:debt:collection-pack');

-- 已有欠款权限的角色默认授予上面三个
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT granted.role_id, added.id, 'system', 'system', granted.tenant_id
FROM system_role_menu granted
JOIN system_menu source_menu ON source_menu.id = granted.menu_id AND source_menu.permission = 'channel:debt:query'
JOIN system_menu added ON added.permission IN ('channel:debt:collection-log', 'channel:debt:writeoff', 'channel:debt:collection-pack')
     AND added.deleted = b'0'
WHERE granted.deleted = b'0'
AND NOT EXISTS (SELECT 1 FROM system_role_menu existing WHERE existing.role_id = granted.role_id AND existing.menu_id = added.id AND existing.deleted = b'0');
