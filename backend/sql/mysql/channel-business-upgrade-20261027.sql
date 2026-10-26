-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-10-27，三目录优化：回款台账 / 待办 / 渠道与客户）
--
-- 适用：已执行过 channel-business-upgrade-20261026.sql 的环境。可重复执行。
-- 执行：mysql --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261027.sql
--
-- 侧边栏从「3 个目录、10 个页面」改为 4 个直接点开的页面：
--   回款台账     ← 替代 应收计划 / 开票管理 / 到账流水 / 核销记录
--   电信欠款     ← 原样保留，提到一级菜单
--   待办         ← 替代 待办任务 + 提醒规则
--   渠道与客户   ← 替代 参与主体 / 主体联系人；税率口径隐藏
-- 只把旧菜单 visible=0，不删除、不停用；按钮权限照常生效，旧链接仍能打开。
-- 菜单 id 是自增的，这里一律按 path / component / name 定位，不写死 id。
-- ============================================================================
SET NAMES utf8mb4;

SET @channel_root_id = (SELECT id FROM system_menu WHERE parent_id = 0 AND path = '/channel' AND deleted = b'0' LIMIT 1);

-- 0. 待办静默：稍后提醒 / 不再提醒这件事
CREATE TABLE IF NOT EXISTS channel_risk_snooze (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  kind varchar(32) NOT NULL COMMENT '提醒类型',
  opportunity_id bigint NULL COMMENT '商机编号（渠道级为空）',
  channel_party_id bigint NULL COMMENT '渠道主体编号',
  fingerprint varchar(200) NOT NULL COMMENT '情况指纹：kind|targetType|targetId|dueTime，变了就重新提醒',
  until_date date NULL COMMENT '静默到哪天；为空表示不再提醒（直到情况变化）',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_risk_snooze (tenant_id, fingerprint),
  KEY idx_risk_snooze_until (tenant_id, deleted, until_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='待办静默（稍后提醒/不再提醒）';

-- 1. 先隐藏旧的目录与页面（放在新增之前，避免误伤同名组件的新菜单）
UPDATE system_menu SET visible = b'0'
WHERE deleted = b'0' AND type = 2 AND component IN (
  'channel/receivableplan/index', 'channel/invoice/index', 'channel/receipt/index', 'channel/receiptallocation/index',
  'channel/task/index', 'channel/reminderrule/index', 'channel/partycontact/index', 'channel/tax/index'
);
-- 参与主体与新「渠道与客户」共用 channel/party/index，按 path 只隐藏旧的那个
UPDATE system_menu SET visible = b'0'
WHERE deleted = b'0' AND type = 2 AND component = 'channel/party/index' AND path = 'party';
-- 三个旧目录：下面已没有可见页面
UPDATE system_menu SET visible = b'0'
WHERE deleted = b'0' AND type = 1 AND parent_id = @channel_root_id AND path IN ('finance', 'reminder', 'party');

-- 2. 电信欠款提到一级菜单（顺序：回款台账 → 电信欠款 → 待办 → 渠道与客户）
UPDATE system_menu SET parent_id = @channel_root_id, sort = 9
WHERE deleted = b'0' AND type = 2 AND component = 'channel/debt/index' AND @channel_root_id IS NOT NULL;

-- 3. 新增三个一级菜单（排在「业务助手」前面：先给业务助手及其后的菜单腾位，用绝对值可重复执行）
UPDATE system_menu SET sort = 18
WHERE parent_id = @channel_root_id AND deleted = b'0' AND name = '业务助手';
UPDATE system_menu SET sort = 19
WHERE parent_id = @channel_root_id AND deleted = b'0' AND name IN ('工具与设置', '经营分析', '经营复盘');
UPDATE system_menu SET sort = 20
WHERE parent_id = @channel_root_id AND deleted = b'0' AND name = '接单谈判洞察';

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '回款台账', '', 2, 8, @channel_root_id, 'receivable-ledger', 'ep:money', 'channel/receivableledger/index', 0, 'ChannelReceivableLedger'
WHERE @channel_root_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component = 'channel/receivableledger/index');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '待办', '', 2, 10, @channel_root_id, 'todo', 'ep:alarm-clock', 'channel/todo/index', 0, 'ChannelTodo'
WHERE @channel_root_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component = 'channel/todo/index');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '渠道与客户', '', 2, 11, @channel_root_id, 'party-overview', 'ep:user', 'channel/partyoverview/index', 0, 'ChannelPartyOverview'
WHERE @channel_root_id IS NOT NULL AND NOT EXISTS (
  SELECT 1 FROM system_menu WHERE name = '渠道与客户' AND parent_id = @channel_root_id AND deleted = b'0');
-- 已建过的环境：把排序改到业务助手前面
UPDATE system_menu SET sort = 8
WHERE parent_id = @channel_root_id AND deleted = b'0' AND component = 'channel/receivableledger/index';
UPDATE system_menu SET sort = 10
WHERE parent_id = @channel_root_id AND deleted = b'0' AND component = 'channel/todo/index';
UPDATE system_menu SET sort = 11
WHERE parent_id = @channel_root_id AND deleted = b'0' AND component = 'channel/partyoverview/index';

-- 4. 授权：有对应查询权限的角色自动获得新菜单
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT DISTINCT granted.role_id, added.id, 'system', 'system', granted.tenant_id
FROM system_role_menu granted
JOIN system_menu perm ON perm.id = granted.menu_id AND perm.permission = 'channel:receivable-plan:query' AND perm.deleted = b'0'
JOIN system_menu added ON added.component = 'channel/receivableledger/index' AND added.deleted = b'0'
WHERE NOT EXISTS (SELECT 1 FROM system_role_menu x WHERE x.role_id = granted.role_id AND x.menu_id = added.id AND x.deleted = b'0');

INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT DISTINCT granted.role_id, added.id, 'system', 'system', granted.tenant_id
FROM system_role_menu granted
JOIN system_menu perm ON perm.id = granted.menu_id AND perm.permission = 'channel:task:query' AND perm.deleted = b'0'
JOIN system_menu added ON added.component = 'channel/todo/index' AND added.deleted = b'0'
WHERE NOT EXISTS (SELECT 1 FROM system_role_menu x WHERE x.role_id = granted.role_id AND x.menu_id = added.id AND x.deleted = b'0');

INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT DISTINCT granted.role_id, added.id, 'system', 'system', granted.tenant_id
FROM system_role_menu granted
JOIN system_menu perm ON perm.id = granted.menu_id AND perm.permission = 'channel:party:query' AND perm.deleted = b'0'
JOIN system_menu added ON added.name = '渠道与客户' AND added.parent_id = @channel_root_id AND added.deleted = b'0'
WHERE NOT EXISTS (SELECT 1 FROM system_role_menu x WHERE x.role_id = granted.role_id AND x.menu_id = added.id AND x.deleted = b'0');
