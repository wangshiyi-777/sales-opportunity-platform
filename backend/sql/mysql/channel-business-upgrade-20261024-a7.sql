-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-10-24，阶段二遗留：诉讼时效提醒）
--
-- 适用：已执行过 channel-business-upgrade-20261023.sql 及 a1..a6 的环境。可重复执行。
-- 执行：mysql --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261024-a7.sql
--
-- 内容：53 诉讼时效提醒
-- ============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 53. 时效事件（对账/承诺/发函/催款/还款），用于计算时效参考起点
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_debt_claim_event (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  channel_party_id bigint NULL COMMENT '渠道主体',
  opportunity_id bigint NULL COMMENT '商机编号，可空',
  event_type varchar(16) NOT NULL COMMENT 'letter 发函、call 催款、statement 对账、promise 承诺、repayment 还款',
  event_date date NOT NULL COMMENT '事件日期',
  written bit(1) NOT NULL DEFAULT b'0' COMMENT '是否书面',
  file_ids json NULL COMMENT '送达凭证等',
  remark varchar(500) NULL COMMENT '说明',
  request_key varchar(100) NOT NULL COMMENT '幂等键',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_claim_request (tenant_id, request_key),
  KEY idx_claim_party (tenant_id, deleted, channel_party_id, event_date),
  CONSTRAINT ck_claim_type CHECK (event_type IN ('letter', 'call', 'statement', 'promise', 'repayment'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='时效事件（诉讼时效参考）';

-- ---------------------------------------------------------------------------
-- 53. 扩展提醒规则类型：debt_limitation
-- ---------------------------------------------------------------------------
SET @ddl = (SELECT IF(COUNT(*) > 0,
    'ALTER TABLE channel_reminder_rule DROP CONSTRAINT ck_reminder_kind',
    'SELECT 1') FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'channel_reminder_rule' AND constraint_name = 'ck_reminder_kind');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_reminder_rule ADD CONSTRAINT ck_reminder_kind CHECK (kind IN ('
    '''stale_opportunity'', ''solution_feedback'', ''quote_feedback'', ''own_contract_unsigned'', '
    '''overdue_receivable'', ''unconfirmed_change'', ''signed_not_invoiced'', ''invoiced_not_received'', ''annual_fee'', '
    '''debt_promise_due'', ''debt_limitation''))',
    'SELECT 1') FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'channel_reminder_rule' AND constraint_name = 'ck_reminder_kind');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

INSERT INTO channel_reminder_rule
  (code, name, kind, enabled, threshold_days, repeat_interval_days, notify_channels, creator, updater, tenant_id)
SELECT 'debt_limitation', '诉讼时效提醒', 'debt_limitation', b'1', 180, 30, JSON_ARRAY('internal_task'), 'system', 'system', 0
WHERE NOT EXISTS (SELECT 1 FROM channel_reminder_rule e WHERE e.tenant_id = 0 AND e.code = 'debt_limitation');

-- ---------------------------------------------------------------------------
-- 53. 菜单
-- ---------------------------------------------------------------------------
SET @debt_menu_id = (SELECT id FROM system_menu WHERE component='channel/debt/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '诉讼时效', 'channel:debt-limitation:query', 3, 13, @debt_menu_id, '', '', '', 0
WHERE @debt_menu_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:debt-limitation:query');
