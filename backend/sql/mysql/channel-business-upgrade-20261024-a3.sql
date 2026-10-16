-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-10-24，优化路线图第 32、49、12、51、52、42 条）
--
-- 适用：已执行过 channel-business-upgrade-20261023.sql 的环境。可重复执行。
-- 执行：mysql --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261024-a3.sql
--
-- 内容：
--   32 渠道上级汇总：channel_party 增加 parent_id，欠款按上级汇总
--   12 年度结账快照：新增 channel_year_snapshot（每年年末冻结合同、回款、欠款）
--   49 客户预算节奏：无表结构变更，基于既有商机/最终客户回款统计
--   51 年度合作复盘报告：无表结构变更
--   52 付款条款对比：无表结构变更（channel_contract 无付款条款列，按应收计划期数分桶）
--   42 年终总结：复用 12 的年度快照
-- ============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 32. 渠道上级汇总：channel_party 增加上级主体
-- ---------------------------------------------------------------------------
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_party ADD COLUMN parent_id bigint NULL COMMENT ''上级渠道主体，用于按上级汇总欠款'' AFTER registration_no',
    'SELECT 1') FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'channel_party' AND column_name = 'parent_id');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_party ADD KEY idx_party_parent (tenant_id, deleted, parent_id)',
    'SELECT 1') FROM information_schema.statistics
  WHERE table_schema = DATABASE() AND table_name = 'channel_party' AND index_name = 'idx_party_parent');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 12. 年度结账快照：每年年末冻结当年合同、回款、欠款口径
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_year_snapshot (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  year int NOT NULL COMMENT '年度',
  contract_amount decimal(18,2) NOT NULL DEFAULT 0 COMMENT '合同额（截至年末，本方合同有效金额）',
  received_amount decimal(18,2) NOT NULL DEFAULT 0 COMMENT '回款额（截至年末，已确认到账）',
  outstanding_amount decimal(18,2) NOT NULL DEFAULT 0 COMMENT '电信欠款（截至年末，欠款−还款）',
  unpaid_amount decimal(18,2) NOT NULL DEFAULT 0 COMMENT '未收（截至年末，合同−回款）',
  snapshot json NULL COMMENT '明细快照（项目数、还款、生成时间等）',
  freeze_time datetime NULL COMMENT '冻结时间',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_year_snapshot (tenant_id, year)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='年度结账快照（年末冻结口径）';

-- ---------------------------------------------------------------------------
-- 菜单：经营复盘（第 32、49、12、51、52、42 条页面入口）
-- 依赖 channel-business-menu.sql 已创建「渠道经营」根菜单；未创建时自动跳过。
-- ---------------------------------------------------------------------------
SET @channel_root_id = (SELECT id FROM system_menu WHERE parent_id=0 AND path='/channel' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, type, sort, parent_id, path, icon, status)
  SELECT '经营复盘', 1, 9, @channel_root_id, 'review', 'ep:trend-charts', 0
  WHERE @channel_root_id IS NOT NULL
    AND NOT EXISTS (SELECT 1 FROM system_menu WHERE parent_id=@channel_root_id AND path='review' AND deleted=b'0');
SET @review_parent_id = (SELECT id FROM system_menu WHERE parent_id=@channel_root_id AND path='review' AND deleted=b'0' LIMIT 1);

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
  SELECT '渠道上级汇总', '', 2, 1, @review_parent_id, 'party-hierarchy', '', 'channel/partyhierarchy/index', 0, 'ChannelPartyHierarchy'
  WHERE @review_parent_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/partyhierarchy/index' AND deleted=b'0');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/partyhierarchy/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
  SELECT '渠道上级汇总查询', 'channel:party-hierarchy:query', 3, 1, @parentId, '', '', '', 0
  WHERE @parentId IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:party-hierarchy:query' AND deleted=b'0');

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
  SELECT '客户预算节奏', '', 2, 2, @review_parent_id, 'budget-rhythm', '', 'channel/budgetrhythm/index', 0, 'ChannelBudgetRhythm'
  WHERE @review_parent_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/budgetrhythm/index' AND deleted=b'0');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/budgetrhythm/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
  SELECT '客户预算节奏查询', 'channel:budget-rhythm:query', 3, 1, @parentId, '', '', '', 0
  WHERE @parentId IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:budget-rhythm:query' AND deleted=b'0');

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
  SELECT '年度结账快照', '', 2, 3, @review_parent_id, 'year-snapshot', '', 'channel/yearsnapshot/index', 0, 'ChannelYearSnapshot'
  WHERE @review_parent_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/yearsnapshot/index' AND deleted=b'0');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/yearsnapshot/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
  SELECT '年度结账快照查询', 'channel:year-snapshot:query', 3, 1, @parentId, '', '', '', 0
  WHERE @parentId IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:year-snapshot:query' AND deleted=b'0');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
  SELECT '年度结账快照冻结', 'channel:year-snapshot:freeze', 3, 2, @parentId, '', '', '', 0
  WHERE @parentId IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:year-snapshot:freeze' AND deleted=b'0');

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
  SELECT '年度合作复盘报告', '', 2, 4, @review_parent_id, 'annual-review', '', 'channel/annualreview/index', 0, 'ChannelAnnualReview'
  WHERE @review_parent_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/annualreview/index' AND deleted=b'0');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/annualreview/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
  SELECT '年度合作复盘报告查询', 'channel:annual-review:query', 3, 1, @parentId, '', '', '', 0
  WHERE @parentId IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:annual-review:query' AND deleted=b'0');

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
  SELECT '付款条款对比', '', 2, 5, @review_parent_id, 'payment-term', '', 'channel/paymentterm/index', 0, 'ChannelPaymentTerm'
  WHERE @review_parent_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/paymentterm/index' AND deleted=b'0');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/paymentterm/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
  SELECT '付款条款对比查询', 'channel:payment-term:query', 3, 1, @parentId, '', '', '', 0
  WHERE @parentId IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:payment-term:query' AND deleted=b'0');

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
  SELECT '年终总结', '', 2, 6, @review_parent_id, 'year-summary', '', 'channel/yearsummary/index', 0, 'ChannelYearSummary'
  WHERE @review_parent_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/yearsummary/index' AND deleted=b'0');
SET @parentId = (SELECT id FROM system_menu WHERE component='channel/yearsummary/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
  SELECT '年终总结查询', 'channel:year-summary:query', 3, 1, @parentId, '', '', '', 0
  WHERE @parentId IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:year-summary:query' AND deleted=b'0');
