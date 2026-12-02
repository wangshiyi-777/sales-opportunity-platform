-- 第二批：应收平账、跨期开票、立项快照和正式催收。
SET NAMES utf8mb4;
-- MySQL 8 的 ADD COLUMN 通过元数据判定后执行。
DROP PROCEDURE IF EXISTS channel_add_column_batch2;
DELIMITER $$
CREATE PROCEDURE channel_add_column_batch2(IN table_name_arg varchar(64), IN column_name_arg varchar(64), IN column_definition varchar(255))
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema=DATABASE() AND table_name=table_name_arg AND column_name=column_name_arg
  ) THEN
    SET @channel_ddl = CONCAT('ALTER TABLE `',table_name_arg,'` ADD COLUMN `',column_name_arg,'` ',column_definition);
    PREPARE channel_stmt FROM @channel_ddl;
    EXECUTE channel_stmt;
    DEALLOCATE PREPARE channel_stmt;
  END IF;
END$$
DELIMITER ;
CALL channel_add_column_batch2('channel_party', 'tax_no', 'varchar(64) NULL');
CALL channel_add_column_batch2('channel_party', 'bank_name', 'varchar(200) NULL');
CALL channel_add_column_batch2('channel_party', 'bank_account', 'varchar(100) NULL');
CALL channel_add_column_batch2('channel_party', 'billing_address_phone', 'varchar(300) NULL');
-- B-24：合同默认税率 / 票种不再用 NOT NULL DEFAULT 6.00 / 'special' 臆造存量（详见下方 2.4 说明）。
CALL channel_add_column_batch2('channel_contract', 'default_tax_rate', 'decimal(5,2) NULL COMMENT ''合同默认税率%，未约定为空''');
CALL channel_add_column_batch2('channel_contract', 'default_invoice_type', 'varchar(16) NULL COMMENT ''合同默认票种 normal/special，未约定为空''');
CALL channel_add_column_batch2('channel_contract', 'warranty_ratio', 'decimal(5,2) NULL');
CALL channel_add_column_batch2('channel_contract', 'warranty_months', 'int NULL');
CALL channel_add_column_batch2('channel_receivable_plan', 'plan_kind', 'varchar(24) NOT NULL DEFAULT ''progress''');
CALL channel_add_column_batch2('channel_receivable_plan', 'warranty_days', 'int NULL');
CALL channel_add_column_batch2('channel_project', 'budget_man_days', 'decimal(10,2) NULL');
CALL channel_add_column_batch2('channel_project', 'man_day_factor_snapshot', 'decimal(6,2) NULL');
CALL channel_add_column_batch2('channel_project', 'man_day_cost_snapshot', 'decimal(18,2) NULL');
CALL channel_add_column_batch2('channel_project', 'manual_man_days_override', 'decimal(10,2) NULL');
CALL channel_add_column_batch2('channel_project', 'frozen_used_man_days', 'decimal(10,2) NULL');
CALL channel_add_column_batch2('channel_project', 'frozen_internal_labor_cost', 'decimal(18,2) NULL');
CALL channel_add_column_batch2('channel_project', 'payment_handover_note', 'varchar(1000) NULL');
CALL channel_add_column_batch2('channel_payable', 'linked_receivable_plan_id', 'bigint NULL');
CALL channel_add_column_batch2('channel_payable', 'cost_category', 'varchar(32) NOT NULL DEFAULT ''outsource''');
CALL channel_add_column_batch2('channel_payable', 'input_invoice_status', 'varchar(16) NOT NULL DEFAULT ''none''');
CALL channel_add_column_batch2('channel_payable', 'input_tax_rate', 'decimal(5,2) NULL');
CALL channel_add_column_batch2('channel_payable', 'input_invoice_no', 'varchar(64) NULL');
CALL channel_add_column_batch2('channel_payable', 'file_ids', 'json NULL');
CALL channel_add_column_batch2('channel_invoice', 'red_of_invoice_id', 'bigint NULL');
DROP PROCEDURE channel_add_column_batch2;

-- ============================================================
-- 2.4) 合同默认税率 / 票种（B-24：不臆造业务数据）
-- ============================================================
-- 旧做法：直接加 NOT NULL DEFAULT 6.00 / 'special' 的列，存量合同会被静默写成「6% 专票」。
-- 这些臆造值会直接进入损益净额（有效金额 / (1+default_tax_rate/100)）和开票表单默认值，污染毛利。
-- 新做法：列一律可空、不设默认值，存量行保持 NULL 表示「未约定」，只由业务在合同上自行填写。
-- 对已用旧定义建过列的库：这里只去掉 NOT NULL 与默认值，让之后新插入的行默认为 NULL；
-- 之前被旧默认值真正写进表里的 6.00 / 'special' 与业务手工填写的值无法区分，故不回填、不改写。
-- 可重复执行：列已是 NULL 且无默认值时拼接 'SELECT 1'。
SET @channel_ddl = (
  SELECT IF(IS_NULLABLE = 'NO' OR COLUMN_DEFAULT IS NOT NULL,
    'ALTER TABLE channel_contract MODIFY COLUMN default_tax_rate decimal(5,2) NULL COMMENT ''合同默认税率%，未约定为空''',
    'SELECT 1')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_contract' AND column_name = 'default_tax_rate'
);
SET @channel_ddl = COALESCE(@channel_ddl, 'SELECT 1');
PREPARE channel_stmt FROM @channel_ddl; EXECUTE channel_stmt; DEALLOCATE PREPARE channel_stmt;
SET @channel_ddl = (
  SELECT IF(IS_NULLABLE = 'NO' OR COLUMN_DEFAULT IS NOT NULL,
    'ALTER TABLE channel_contract MODIFY COLUMN default_invoice_type varchar(16) NULL COMMENT ''合同默认票种 normal/special，未约定为空''',
    'SELECT 1')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_contract' AND column_name = 'default_invoice_type'
);
SET @channel_ddl = COALESCE(@channel_ddl, 'SELECT 1');
PREPARE channel_stmt FROM @channel_ddl; EXECUTE channel_stmt; DEALLOCATE PREPARE channel_stmt;

ALTER TABLE channel_invoice MODIFY COLUMN receivable_plan_id bigint NULL COMMENT '原单期发票的应收计划编号';
-- B-26：约束不存在时 SELECT ... FROM information_schema.check_constraints 返回空集，@channel_ddl 为 NULL，
-- 直接 PREPARE 会报“stmt is NULL”中断。这里不存在就改为直接 ADD（否则 red_offset 状态会被旧约束挡住），
-- 已包含 red_offset 就跳过。约束被手工删掉的情况也能自愈。
SET @channel_ddl = COALESCE((
  SELECT IF(LOCATE('red_offset', CHECK_CLAUSE) > 0, 'SELECT 1',
    'ALTER TABLE channel_invoice DROP CHECK ck_invoice_status')
  FROM information_schema.check_constraints WHERE constraint_schema=DATABASE() AND constraint_name='ck_invoice_status'
), 'SELECT 1');
PREPARE channel_stmt FROM @channel_ddl;
EXECUTE channel_stmt;
DEALLOCATE PREPARE channel_stmt;
SET @channel_ddl = COALESCE((
  SELECT IF(LOCATE('red_offset', CHECK_CLAUSE) > 0, 'SELECT 1', 'ALTER TABLE channel_invoice ADD CONSTRAINT ck_invoice_status CHECK (status IN (''draft'',''issued'',''void'',''red_offset''))')
  FROM information_schema.check_constraints WHERE constraint_schema=DATABASE() AND constraint_name='ck_invoice_status'
), 'ALTER TABLE channel_invoice ADD CONSTRAINT ck_invoice_status CHECK (status IN (''draft'',''issued'',''void'',''red_offset''))');
PREPARE channel_stmt FROM @channel_ddl;
EXECUTE channel_stmt;
DEALLOCATE PREPARE channel_stmt;

CREATE TABLE IF NOT EXISTS channel_invoice_allocation (
  id bigint NOT NULL AUTO_INCREMENT,
  invoice_id bigint NOT NULL,
  contract_id bigint NOT NULL,
  receivable_plan_id bigint NOT NULL,
  amount decimal(18,2) NOT NULL COMMENT '蓝票为正，红冲释放为负',
  status varchar(16) NOT NULL DEFAULT 'active',
  creator varchar(64) DEFAULT '',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) DEFAULT '',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted bit(1) NOT NULL DEFAULT b'0',
  tenant_id bigint NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  UNIQUE KEY uk_inv_alloc (tenant_id, invoice_id, receivable_plan_id),
  KEY idx_inv_alloc_plan (tenant_id, deleted, receivable_plan_id, status),
  KEY idx_inv_alloc_inv (tenant_id, deleted, invoice_id),
  CONSTRAINT ck_inv_alloc_status CHECK (status IN ('active','void'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO channel_invoice_allocation
  (invoice_id, contract_id, receivable_plan_id, amount, status, creator, updater, tenant_id)
SELECT i.id, i.contract_id, i.receivable_plan_id, i.amount, IF(i.status='void','void','active'), i.creator, i.updater, i.tenant_id
FROM channel_invoice i
WHERE i.receivable_plan_id IS NOT NULL AND i.deleted=0 AND NOT EXISTS (
  SELECT 1 FROM channel_invoice_allocation a WHERE a.tenant_id=i.tenant_id AND a.invoice_id=i.id
);

CREATE TABLE IF NOT EXISTS channel_receivable_deduction (
  id bigint NOT NULL AUTO_INCREMENT,
  opportunity_id bigint NOT NULL,
  contract_id bigint NOT NULL,
  receivable_plan_id bigint NOT NULL,
  deduction_type varchar(32) NOT NULL,
  amount decimal(18,2) NOT NULL,
  reason varchar(500) NOT NULL,
  file_ids json NOT NULL,
  status varchar(24) NOT NULL DEFAULT 'pending_approval',
  approved_by bigint NULL,
  approved_time datetime NULL,
  reject_reason varchar(500) NULL,
  reversal_reason varchar(500) NULL,
  request_key varchar(100) NOT NULL,
  creator varchar(64) DEFAULT '',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) DEFAULT '',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted bit(1) NOT NULL DEFAULT b'0',
  tenant_id bigint NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  UNIQUE KEY uk_deduction_req (tenant_id, request_key),
  KEY idx_deduction_plan (tenant_id, receivable_plan_id, status, deleted),
  KEY idx_deduction_contract (tenant_id, contract_id, status, deleted),
  CONSTRAINT ck_deduction_amount CHECK (amount > 0),
  CONSTRAINT ck_deduction_type CHECK (deduction_type IN ('bank_fee','settlement_cut')),
  CONSTRAINT ck_deduction_status CHECK (status IN ('pending_approval','approved','rejected','reversed'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS channel_receivable_collection (
  id bigint NOT NULL AUTO_INCREMENT,
  opportunity_id bigint NOT NULL,
  contract_id bigint NOT NULL,
  receivable_plan_id bigint NOT NULL,
  contact_id bigint NULL,
  log_date date NOT NULL,
  way varchar(16) NOT NULL,
  result varchar(32) NULL,
  content text NOT NULL,
  promised_pay_date date NULL,
  promise_status varchar(16) NULL,
  file_ids json NULL,
  request_key varchar(100) NOT NULL,
  creator varchar(64) DEFAULT '',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) DEFAULT '',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted bit(1) NOT NULL DEFAULT b'0',
  tenant_id bigint NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  UNIQUE KEY uk_receivable_collection_req (tenant_id, request_key),
  KEY idx_receivable_collection_plan (tenant_id, receivable_plan_id, deleted, log_date),
  KEY idx_receivable_collection_promise (tenant_id, promise_status, promised_pay_date, deleted)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO channel_config (config_key, config_value, creator, updater, tenant_id)
SELECT seed.config_key, seed.config_value, 'system', 'system', tenants.id
FROM (SELECT 'dev.active_day_factor' config_key, '1.2' config_value UNION ALL SELECT 'dev.man_day_cost','1200') seed
CROSS JOIN (SELECT 0 id UNION SELECT id FROM system_tenant WHERE deleted=b'0') tenants
WHERE NOT EXISTS (SELECT 1 FROM channel_config c WHERE c.tenant_id=tenants.id AND c.config_key=seed.config_key);

-- 存量已结项项目在迁移时固化一次，不受后续提交同步和报价配置的影响。
UPDATE channel_project p
LEFT JOIN (
  SELECT r.tenant_id, r.project_id,
         COUNT(DISTINCT CONCAT(COALESCE(CAST(c.user_id AS CHAR),LOWER(NULLIF(c.author_email,''))), '|', DATE(c.committed_at))) active_days
  FROM channel_dev_repository r
  JOIN channel_dev_commit c ON c.repository_id=r.id AND c.tenant_id=r.tenant_id AND c.deleted=0
  WHERE r.deleted=0 AND r.project_id IS NOT NULL
  GROUP BY r.tenant_id, r.project_id
) work ON work.project_id=p.id AND work.tenant_id=p.tenant_id
SET p.frozen_used_man_days=COALESCE(p.frozen_used_man_days,p.manual_man_days_override,COALESCE(work.active_days,0)*p.man_day_factor_snapshot),
    p.frozen_internal_labor_cost=COALESCE(p.frozen_internal_labor_cost,
      COALESCE(p.frozen_used_man_days,p.manual_man_days_override,COALESCE(work.active_days,0)*p.man_day_factor_snapshot)*p.man_day_cost_snapshot)
WHERE p.deleted=0 AND p.status='closed' AND (p.frozen_used_man_days IS NULL OR p.frozen_internal_labor_cost IS NULL);

INSERT INTO channel_milestone_template (name, steps, is_default, creator, updater, tenant_id)
SELECT seed.name, seed.steps, seed.is_default, 'system', 'system', tenants.id
FROM (
  SELECT '标准交付' name, JSON_ARRAY(JSON_OBJECT('name','需求设计','days',5),JSON_OBJECT('name','开发','days',15),
         JSON_OBJECT('name','测试','days',5),JSON_OBJECT('name','试运行','days',10),JSON_OBJECT('name','终验','days',NULL)) steps, 1 is_default
  UNION ALL SELECT '轻量交付', JSON_ARRAY(JSON_OBJECT('name','实施','days',7),JSON_OBJECT('name','终验','days',NULL)), 0
  UNION ALL SELECT '定制研发', JSON_ARRAY(JSON_OBJECT('name','需求确认','days',10),JSON_OBJECT('name','研发','days',30),
         JSON_OBJECT('name','联调测试','days',10),JSON_OBJECT('name','试运行','days',15),JSON_OBJECT('name','终验','days',NULL)), 0
) seed
CROSS JOIN (SELECT 0 id UNION SELECT id FROM system_tenant WHERE deleted=b'0') tenants
WHERE NOT EXISTS (SELECT 1 FROM channel_milestone_template t WHERE t.tenant_id=tenants.id AND t.name=seed.name AND t.deleted=0);

-- B-26：同 ck_invoice_status，约束不存在时不能 PREPARE NULL；不存在就直接 ADD 新清单。
SET @channel_ddl = COALESCE((
  SELECT IF(LOCATE('deduction_pending_approval', CHECK_CLAUSE) > 0, 'SELECT 1',
    'ALTER TABLE channel_reminder_rule DROP CHECK ck_reminder_kind')
  FROM information_schema.check_constraints WHERE constraint_schema=DATABASE() AND constraint_name='ck_reminder_kind'
), 'SELECT 1');
PREPARE channel_stmt FROM @channel_ddl;
EXECUTE channel_stmt;
DEALLOCATE PREPARE channel_stmt;
SET @channel_ddl = COALESCE((
  SELECT IF(LOCATE('deduction_pending_approval', CHECK_CLAUSE) > 0, 'SELECT 1', 'ALTER TABLE channel_reminder_rule ADD CONSTRAINT ck_reminder_kind CHECK (kind IN (
       ''stale_opportunity'',''solution_feedback'',''quote_feedback'',''own_contract_unsigned'',''overdue_receivable'',
       ''unconfirmed_change'',''signed_not_invoiced'',''invoiced_not_received'',''annual_fee'',''debt_promise_due'',
       ''debt_limitation'',''payable_due'',''accepted_not_invoiced'',''dev_stale'',''review_blocker'',''milestone_due'',
       ''milestone_overdue'',''planned_follow_up'',''unplanned_receivable'',''receivable_due_soon'',''contract_promise_due'',
       ''deduction_pending_approval''))') AS ddl_text
  FROM information_schema.check_constraints WHERE constraint_schema=DATABASE() AND constraint_name='ck_reminder_kind'
), 'ALTER TABLE channel_reminder_rule ADD CONSTRAINT ck_reminder_kind CHECK (kind IN (
     ''stale_opportunity'',''solution_feedback'',''quote_feedback'',''own_contract_unsigned'',''overdue_receivable'',
     ''unconfirmed_change'',''signed_not_invoiced'',''invoiced_not_received'',''annual_fee'',''debt_promise_due'',
     ''debt_limitation'',''payable_due'',''accepted_not_invoiced'',''dev_stale'',''review_blocker'',''milestone_due'',
     ''milestone_overdue'',''planned_follow_up'',''unplanned_receivable'',''receivable_due_soon'',''contract_promise_due'',
     ''deduction_pending_approval''))');
PREPARE channel_stmt FROM @channel_ddl;
EXECUTE channel_stmt;
DEALLOCATE PREPARE channel_stmt;

INSERT INTO channel_reminder_rule
  (code, name, kind, enabled, threshold_days, repeat_interval_days, notify_channels, creator, updater, tenant_id)
SELECT seed.kind, seed.name, seed.kind, b'1', seed.days, 1, JSON_ARRAY('internal_task'), 'system', 'system', tenants.id
FROM (
  SELECT 'planned_follow_up' kind, '计划跟进' name, 0 days UNION ALL
  SELECT 'unplanned_receivable','新签合同待排正式应收分期',0 UNION ALL
  SELECT 'receivable_due_soon','应收临期',5 UNION ALL
  SELECT 'contract_promise_due','合同承诺打款到期',0 UNION ALL
  SELECT 'deduction_pending_approval','平账扣减待总控审批',0
) seed
CROSS JOIN (SELECT 0 id UNION SELECT id FROM system_tenant WHERE deleted=b'0') tenants
WHERE NOT EXISTS (SELECT 1 FROM channel_reminder_rule r WHERE r.tenant_id=tenants.id AND r.code=seed.kind);
