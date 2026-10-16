-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-10-24，优化路线图阶段九：省心与对外 · a6）
--
-- 适用：已执行过 channel-business-upgrade-20261023.sql 的环境。可重复执行。
-- 执行：mysql --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261024-a6.sql
--
-- 内容（见 docs/product/优化路线图.md）：
--   25 发票照片识别（channel_invoice_recognition）—— 43 的子场景
--   26 每日一句话简报（channel_daily_brief）
--   41 月度复盘（channel_monthly_review）
--   44 合同文件归档与核对（channel_contract_archive）
--   47 中标公告自动发现（channel_bid_notice，默认不开启外网检索）
--   48 招投标日历（无新表，聚合既有节点）
--
-- 说明：本仓库未接入多模态/OCR 模型，25、44 的识别字段一律由用户手工填写，
--       识别状态与文件仅做留存，方便后续接入识别能力。
-- ============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 25. 发票照片识别：上传发票照片，登记待确认结果，确认后生成正式开票
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_invoice_recognition (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  opportunity_id bigint NULL COMMENT '商机编号，可空',
  file_id bigint NOT NULL COMMENT '发票照片（infra_file 编号）',
  recognized_amount decimal(18,2) NULL COMMENT '识别金额（无 OCR 模型时为用户手工填写）',
  recognized_no varchar(64) NULL COMMENT '识别发票号码（手工填写）',
  recognized_date date NULL COMMENT '识别开票日期（手工填写）',
  status varchar(16) NOT NULL DEFAULT 'pending' COMMENT 'pending 待确认、confirmed 已确认、rejected 已拒绝',
  confirmed_invoice_id bigint NULL COMMENT '确认后生成的 channel_invoice 编号',
  remark varchar(500) NULL COMMENT '备注',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  KEY idx_invoice_recognition_status (tenant_id, deleted, status),
  KEY idx_invoice_recognition_opp (tenant_id, deleted, opportunity_id),
  CONSTRAINT ck_invoice_recognition_status CHECK (status IN ('pending', 'confirmed', 'rejected'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='发票照片识别（无 OCR 模型，手工确认）';

-- ---------------------------------------------------------------------------
-- 26. 每日一句话简报：每个租户每天一条
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_daily_brief (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  brief_date date NOT NULL COMMENT '简报日期',
  content text NULL COMMENT '简报正文',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_daily_brief_date (tenant_id, brief_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='每日一句话简报';

-- ---------------------------------------------------------------------------
-- 41. 月度复盘：每个租户每月一条
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_monthly_review (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `month` varchar(7) NOT NULL COMMENT '月份 YYYY-MM',
  content text NULL COMMENT '复盘正文',
  snapshot json NULL COMMENT '生成时的结构化数字',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_monthly_review_month (tenant_id, `month`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='月度复盘';

-- ---------------------------------------------------------------------------
-- 44. 合同文件归档与核对：上传盖章合同，金额与合同额比对
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_contract_archive (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  contract_id bigint NULL COMMENT '本方合同编号，可空',
  file_id bigint NOT NULL COMMENT '盖章合同文件（infra_file 编号）',
  recognized_amount decimal(18,2) NULL COMMENT '合同金额（无 OCR 模型时为用户手工填写）',
  matched bit(1) NULL COMMENT '是否与系统合同额一致',
  diff decimal(18,2) NULL COMMENT '差额 = 填写金额 − 系统合同额',
  remark varchar(500) NULL COMMENT '备注',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  KEY idx_contract_archive_contract (tenant_id, deleted, contract_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='合同文件归档与核对（无 OCR 模型，金额手工填写）';

-- ---------------------------------------------------------------------------
-- 47. 中标公告自动发现：默认不开启外网检索，仅支持手工登记
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_bid_notice (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  opportunity_id bigint NULL COMMENT '关联商机，可空',
  title varchar(500) NOT NULL COMMENT '公告标题',
  url varchar(1000) NULL COMMENT '公告链接',
  source varchar(100) NULL COMMENT '来源（手工填写或检索来源）',
  found_date date NOT NULL COMMENT '发现日期',
  remark varchar(500) NULL COMMENT '备注',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  KEY idx_bid_notice_date (tenant_id, deleted, found_date),
  KEY idx_bid_notice_opp (tenant_id, deleted, opportunity_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='中标公告（默认不开启外网检索，手工登记）';

-- ---------------------------------------------------------------------------
-- 菜单：省心与对外（6 个页面，权限复用既有权限字符串）
-- ---------------------------------------------------------------------------
SET @channel_root_id = (SELECT id FROM system_menu WHERE parent_id=0 AND path='/channel' AND deleted=b'0' LIMIT 1);

INSERT INTO system_menu (name, type, sort, parent_id, path, icon, status)
SELECT '省心与对外', 1, 90, @channel_root_id, 'smart', 'ep:magic-stick', 0
WHERE @channel_root_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE parent_id=@channel_root_id AND path='smart' AND deleted=b'0');
SET @smart_parent_id = (SELECT id FROM system_menu WHERE parent_id=@channel_root_id AND path='smart' AND deleted=b'0' LIMIT 1);

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '发票照片识别', '', 2, 1, @smart_parent_id, 'invoice-recognition', '', 'channel/invoicerecognition/index', 0, 'ChannelInvoiceRecognition'
WHERE @smart_parent_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/invoicerecognition/index');

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '每日简报', '', 2, 2, @smart_parent_id, 'daily-brief', '', 'channel/dailybrief/index', 0, 'ChannelDailyBrief'
WHERE @smart_parent_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/dailybrief/index');

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '月度复盘', '', 2, 3, @smart_parent_id, 'monthly-review', '', 'channel/monthlyreview/index', 0, 'ChannelMonthlyReview'
WHERE @smart_parent_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/monthlyreview/index');

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '合同归档核对', '', 2, 4, @smart_parent_id, 'contract-archive', '', 'channel/contractarchive/index', 0, 'ChannelContractArchive'
WHERE @smart_parent_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/contractarchive/index');

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '中标公告', '', 2, 5, @smart_parent_id, 'bid-notice', '', 'channel/bidnotice/index', 0, 'ChannelBidNotice'
WHERE @smart_parent_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/bidnotice/index');

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '招投标日历', '', 2, 6, @smart_parent_id, 'bid-calendar', '', 'channel/bidcalendar/index', 0, 'ChannelBidCalendar'
WHERE @smart_parent_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/bidcalendar/index');

-- 已有「欠款查询」权限的角色，默认授予以上新菜单；如需按角色细分，请在角色管理中调整
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT granted.role_id, added.id, 'system', 'system', granted.tenant_id
FROM system_role_menu granted
JOIN system_menu source_menu ON source_menu.id = granted.menu_id AND source_menu.permission = 'channel:debt:query'
JOIN system_menu added ON added.deleted = b'0'
     AND (added.id = @smart_parent_id OR added.component IN (
        'channel/invoicerecognition/index', 'channel/dailybrief/index', 'channel/monthlyreview/index',
        'channel/contractarchive/index', 'channel/bidnotice/index', 'channel/bidcalendar/index'))
WHERE granted.deleted = b'0'
AND NOT EXISTS (SELECT 1 FROM system_role_menu existing
     WHERE existing.role_id = granted.role_id AND existing.menu_id = added.id AND existing.deleted = b'0');
