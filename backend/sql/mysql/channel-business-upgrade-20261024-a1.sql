-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-10-24，优化路线图 28/9/54/23/45/22）
--
-- 适用：已执行过 channel-business-upgrade-20261023.sql 的环境。可重复执行。
-- 执行：mysql --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261024-a1.sql
--
-- 内容：
--   28 还款承诺到期提醒（扩展 ck_reminder_kind，新增 debt_promise_due 规则）
--   54 凭证存证（channel_evidence_proof）
--   45 分享链接安全（channel_share_link）
--   9 / 23 / 22 页面菜单
-- ============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 28. 扩展提醒规则类型：debt_promise_due
-- ---------------------------------------------------------------------------
SET @ddl = (SELECT IF(COUNT(*) > 0,
    'ALTER TABLE channel_reminder_rule DROP CONSTRAINT ck_reminder_kind',
    'SELECT 1') FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'channel_reminder_rule' AND constraint_name = 'ck_reminder_kind');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_reminder_rule ADD CONSTRAINT ck_reminder_kind CHECK (kind IN ('
    '''stale_opportunity'', ''solution_feedback'', ''quote_feedback'', ''own_contract_unsigned'', '
    '''overdue_receivable'', ''unconfirmed_change'', ''signed_not_invoiced'', ''invoiced_not_received'', ''annual_fee'', ''debt_promise_due''))',
    'SELECT 1') FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'channel_reminder_rule' AND constraint_name = 'ck_reminder_kind');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 28. 默认提醒规则：到期前 3 天与到期当天提醒
INSERT INTO channel_reminder_rule
  (code, name, kind, enabled, threshold_days, repeat_interval_days, notify_channels, creator, updater, tenant_id)
SELECT 'debt_promise_due', '还款承诺到期提醒', 'debt_promise_due', b'1', 3, 1, JSON_ARRAY('internal_task'), 'system', 'system', 0
WHERE NOT EXISTS (SELECT 1 FROM channel_reminder_rule e WHERE e.tenant_id = 0 AND e.code = 'debt_promise_due');

-- ---------------------------------------------------------------------------
-- 54. 凭证存证
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_evidence_proof (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  evidence_id bigint NOT NULL COMMENT '价格凭证编号',
  content_hash char(64) NOT NULL COMMENT '存证时凭证的内容哈希快照',
  proof_hash char(64) NOT NULL COMMENT '存证哈希 = SHA-256(content_hash + evidence_id + stamped_time)',
  stamped_time datetime NOT NULL COMMENT '存证时间',
  remark varchar(500) NULL COMMENT '说明',
  audit json NULL COMMENT '存证操作信息（操作人等）',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  KEY idx_evidence_proof (tenant_id, deleted, evidence_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='价格凭证存证（内容哈希 + 时间戳）';

-- ---------------------------------------------------------------------------
-- 45. 分享链接安全（有效期、水印、查看记录）
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_share_link (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  opportunity_id bigint NOT NULL COMMENT '商机编号',
  token varchar(64) NOT NULL COMMENT '分享令牌',
  expires_time datetime NULL COMMENT '过期时间，为空表示长期有效',
  watermark varchar(200) NULL COMMENT '水印文字',
  view_count int NOT NULL DEFAULT 0 COMMENT '查看次数',
  last_view_time datetime NULL COMMENT '最近查看时间',
  status varchar(16) NOT NULL DEFAULT 'active' COMMENT 'active 有效、revoked 已撤销',
  request_key varchar(100) NULL COMMENT '幂等键',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_share_token (tenant_id, token),
  KEY idx_share_opp (tenant_id, deleted, opportunity_id),
  CONSTRAINT ck_share_status CHECK (status IN ('active', 'revoked'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='商机分享链接（有效期、水印、查看记录）';

-- ---------------------------------------------------------------------------
-- 9 / 23 / 22 / 28 / 45 / 54. 页面菜单
-- ---------------------------------------------------------------------------
SET @channel_root_id = (SELECT id FROM system_menu WHERE parent_id=0 AND path='/channel' AND deleted=b'0' LIMIT 1);

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '还款承诺', '', 2, 40, @channel_root_id, 'debt-promise', 'ep:alarm-clock', 'channel/debtpromise/index', 0, 'ChannelDebtPromise'
WHERE @channel_root_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/debtpromise/index');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '约定价确认函', '', 2, 41, @channel_root_id, 'price-confirm', 'ep:document-checked', 'channel/priceconfirm/index', 0, 'ChannelPriceConfirm'
WHERE @channel_root_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/priceconfirm/index');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '凭证存证', '', 2, 42, @channel_root_id, 'evidence-proof', 'ep:stamp', 'channel/evidenceproof/index', 0, 'ChannelEvidenceProof'
WHERE @channel_root_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/evidenceproof/index');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '问答留痕', '', 2, 43, @channel_root_id, 'qa-log', 'ep:chat-dot-round', 'channel/qalog/index', 0, 'ChannelQaLog'
WHERE @channel_root_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/qalog/index');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '分享链接', '', 2, 44, @channel_root_id, 'share-link', 'ep:link', 'channel/sharelink/index', 0, 'ChannelShareLink'
WHERE @channel_root_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/sharelink/index');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '老板只读视图', '', 2, 45, @channel_root_id, 'readonly', 'ep:view', 'channel/readonly/index', 0, 'ChannelReadonlyView'
WHERE @channel_root_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/readonly/index');

-- 已有欠款查询权限的角色默认授予以上页面
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT granted.role_id, added.id, 'system', 'system', granted.tenant_id
FROM system_role_menu granted
JOIN system_menu source_menu ON source_menu.id = granted.menu_id AND source_menu.permission = 'channel:debt:query'
JOIN system_menu added ON added.component IN ('channel/debtpromise/index', 'channel/priceconfirm/index',
     'channel/evidenceproof/index', 'channel/qalog/index', 'channel/sharelink/index', 'channel/readonly/index')
     AND added.deleted = b'0'
WHERE granted.deleted = b'0'
AND NOT EXISTS (SELECT 1 FROM system_role_menu existing WHERE existing.role_id = granted.role_id AND existing.menu_id = added.id AND existing.deleted = b'0');
