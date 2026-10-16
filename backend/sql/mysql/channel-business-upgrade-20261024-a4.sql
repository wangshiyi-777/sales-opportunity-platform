-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-10-24，优化路线图阶段八：看清经营）
--
-- 适用：已执行过 channel-business-upgrade-20261023.sql 的环境。可重复执行。
-- 执行：mysql --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261024-a4.sql
--
-- 内容（见 docs/product/优化路线图.md 第 6 节阶段八 / 第 7 节）：
--   38 情景推演（复用欠款口径，无新表）
--   36 个人业绩与提成（channel_commission_rule）
--   59 年度目标（channel_annual_target）
--   60 时间投入（channel_time_entry）
--   35 背靠背应付（channel_payable）
--   37 按日期回看（基于 channel_event 快照，无新表）
-- ============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 36. 个人业绩与提成规则
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_commission_rule (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  user_id bigint NULL COMMENT '用户编号，为空即默认规则（对所有用户生效）',
  rate decimal(6,4) NOT NULL COMMENT '提成比例，如 0.0300 表示 3%',
  base varchar(16) NOT NULL COMMENT '提成基数：receipt 回款额、contract 合同额',
  remark varchar(500) NULL COMMENT '说明',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  KEY idx_commission_rule (tenant_id, deleted, user_id),
  CONSTRAINT ck_commission_rule_base CHECK (base IN ('receipt', 'contract')),
  CONSTRAINT ck_commission_rule_rate CHECK (rate >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='个人提成规则';

-- ---------------------------------------------------------------------------
-- 59. 年度目标
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_annual_target (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  year int NOT NULL COMMENT '目标年度',
  user_id bigint NULL COMMENT '用户编号，为空即全公司/全渠道',
  channel_party_id bigint NULL COMMENT '渠道主体，为空即不限渠道',
  sign_target decimal(18,2) NULL COMMENT '签约目标（本方合同额）',
  receipt_target decimal(18,2) NULL COMMENT '回款目标（已确认到账）',
  debt_target decimal(18,2) NULL COMMENT '追欠目标（电信还款）',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  KEY idx_annual_target (tenant_id, deleted, year, user_id, channel_party_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='年度目标';

-- ---------------------------------------------------------------------------
-- 60. 时间投入
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_time_entry (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  user_id bigint NOT NULL COMMENT '用户编号',
  week_start date NOT NULL COMMENT '周起始日（周一）',
  hours decimal(10,2) NOT NULL COMMENT '投入小时数',
  category varchar(32) NOT NULL COMMENT '类别：follow_up 跟进、bid 投标、delivery 交付、collection 催款、internal 内部、other 其他',
  remark varchar(500) NULL COMMENT '备注',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  KEY idx_time_entry (tenant_id, deleted, week_start, user_id),
  CONSTRAINT ck_time_entry_hours CHECK (hours >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='周时间投入';

-- ---------------------------------------------------------------------------
-- 35. 背靠背应付
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_payable (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  opportunity_id bigint NOT NULL COMMENT '关联商机编号',
  contract_id bigint NULL COMMENT '关联本方合同编号',
  payee varchar(200) NOT NULL COMMENT '收款方（外包/供应商）',
  amount decimal(18,2) NOT NULL COMMENT '应付金额',
  due_date date NULL COMMENT '约定付款日',
  status varchar(16) NOT NULL DEFAULT 'open' COMMENT '状态：open 待付、paid 已付',
  paid_date date NULL COMMENT '实际付款日',
  remark varchar(500) NULL COMMENT '备注',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  KEY idx_payable_opp (tenant_id, deleted, opportunity_id, status),
  CONSTRAINT ck_payable_status CHECK (status IN ('open', 'paid')),
  CONSTRAINT ck_payable_amount CHECK (amount >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='背靠背应付';

-- ---------------------------------------------------------------------------
-- 菜单与权限：经营分析（个人业绩、年度目标、时间投入、背靠背应付、情景推演、按日期回看）
-- ---------------------------------------------------------------------------
SET @channel_root_id = (SELECT id FROM system_menu WHERE parent_id=0 AND path='/channel' AND deleted=b'0' LIMIT 1);

INSERT INTO system_menu (name, type, sort, parent_id, path, icon, status)
SELECT '经营分析', 1, 9, @channel_root_id, 'insight', 'ep:trend-charts', 0
WHERE @channel_root_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE parent_id=@channel_root_id AND path='insight' AND deleted=b'0');
SET @insight_id = (SELECT id FROM system_menu WHERE parent_id=@channel_root_id AND path='insight' AND deleted=b'0' LIMIT 1);

-- 个人业绩与提成
INSERT INTO system_menu (name, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '个人业绩与提成', 2, 1, @insight_id, 'performance', '', 'channel/performance/index', 0, 'ChannelPerformance'
WHERE @insight_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/performance/index');
SET @performance_menu_id = (SELECT id FROM system_menu WHERE component='channel/performance/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '业绩查询', 'channel:performance:query', 3, 1, @performance_menu_id, '', '', '', 0
WHERE @performance_menu_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:performance:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '提成规则', 'channel:commission-rule:query', 3, 2, @performance_menu_id, '', '', '', 0
WHERE @performance_menu_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:commission-rule:query');

-- 年度目标
INSERT INTO system_menu (name, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '年度目标', 2, 2, @insight_id, 'annual-target', '', 'channel/annualtarget/index', 0, 'ChannelAnnualTarget'
WHERE @insight_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/annualtarget/index');
SET @annual_menu_id = (SELECT id FROM system_menu WHERE component='channel/annualtarget/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '年度目标', 'channel:annual-target:query', 3, 1, @annual_menu_id, '', '', '', 0
WHERE @annual_menu_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:annual-target:query');

-- 时间投入
INSERT INTO system_menu (name, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '时间投入', 2, 3, @insight_id, 'time-entry', '', 'channel/timeentry/index', 0, 'ChannelTimeEntry'
WHERE @insight_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/timeentry/index');
SET @time_menu_id = (SELECT id FROM system_menu WHERE component='channel/timeentry/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '时间投入', 'channel:time-entry:query', 3, 1, @time_menu_id, '', '', '', 0
WHERE @time_menu_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:time-entry:query');

-- 背靠背应付
INSERT INTO system_menu (name, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '背靠背应付', 2, 4, @insight_id, 'payable', '', 'channel/payable/index', 0, 'ChannelPayable'
WHERE @insight_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/payable/index');
SET @payable_menu_id = (SELECT id FROM system_menu WHERE component='channel/payable/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '应付查询', 'channel:payable:query', 3, 1, @payable_menu_id, '', '', '', 0
WHERE @payable_menu_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:payable:query');

-- 情景推演
INSERT INTO system_menu (name, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '情景推演', 2, 5, @insight_id, 'scenario', '', 'channel/scenario/index', 0, 'ChannelScenario'
WHERE @insight_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/scenario/index');
SET @scenario_menu_id = (SELECT id FROM system_menu WHERE component='channel/scenario/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '情景推演', 'channel:scenario:query', 3, 1, @scenario_menu_id, '', '', '', 0
WHERE @scenario_menu_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:scenario:query');

-- 按日期回看
INSERT INTO system_menu (name, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '按日期回看', 2, 6, @insight_id, 'state-at', '', 'channel/stateat/index', 0, 'ChannelStateAt'
WHERE @insight_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/stateat/index');
SET @state_menu_id = (SELECT id FROM system_menu WHERE component='channel/stateat/index' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '按日期回看', 'channel:state-at:query', 3, 1, @state_menu_id, '', '', '', 0
WHERE @state_menu_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='channel:state-at:query');

-- 已能查询欠款的角色，默认授予新增的经营分析菜单与按钮
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT granted.role_id, added.id, 'system', 'system', granted.tenant_id
FROM system_role_menu granted
JOIN system_menu source_menu ON source_menu.id = granted.menu_id AND source_menu.permission = 'channel:debt:query'
JOIN system_menu added ON (added.id IN (@insight_id, @performance_menu_id, @annual_menu_id, @time_menu_id, @payable_menu_id, @scenario_menu_id, @state_menu_id)
        OR added.permission IN ('channel:performance:query', 'channel:commission-rule:query', 'channel:annual-target:query',
                'channel:time-entry:query', 'channel:payable:query', 'channel:scenario:query', 'channel:state-at:query'))
    AND added.deleted = b'0'
WHERE granted.deleted = b'0'
AND NOT EXISTS (SELECT 1 FROM system_role_menu existing WHERE existing.role_id = granted.role_id AND existing.menu_id = added.id AND existing.deleted = b'0');
