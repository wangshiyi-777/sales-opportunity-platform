-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-10-24，优化路线图阶段六：口径与交接）
--
-- 适用：已执行过 channel-business-upgrade-20261023.sql 的环境。可重复执行。
-- 执行：mysql --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261024-a5.sql
--
-- 内容（见 docs/product/优化路线图.md）：
--   24 含税与不含税口径：全局税率配置（channel_config，默认 6%），含税/不含税换算
--   19 导出回 Excel：欠款/项目清单导出（后端接口 + 独立页面，不改欠款页）
--   61 一键交接包：渠道现状/欠款/承诺/对接人聚合与多 Sheet 导出
--   21 系统成为唯一来源：数据自检接口与清单页
--   62 多人预留：恢复 20261018 隐藏的框架菜单（工作流程 + 三个外链）
--   56 一句话问数据：白名单意图问答（固定 SQL，口径透明）
-- ============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 24. 全局配置表（首期用于税率；后续口径配置可复用）
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_config (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  config_key varchar(100) NOT NULL COMMENT '配置键，如 tax.rate',
  config_value varchar(500) NOT NULL COMMENT '配置值',
  remark varchar(500) NULL COMMENT '说明',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_channel_config_key (tenant_id, config_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='渠道模块全局配置（键值对）';

-- 默认税率 6%（值为百分数，例如 6 表示 6%）。租户未单独配置时服务端同样回退到 6%。
INSERT INTO channel_config (config_key, config_value, remark, creator, updater, tenant_id)
SELECT 'tax.rate', '6', '增值税率（百分数），默认 6%', 'system', 'system', 0
WHERE NOT EXISTS (SELECT 1 FROM channel_config WHERE tenant_id = 0 AND config_key = 'tax.rate');

-- ---------------------------------------------------------------------------
-- 菜单与权限：工具与设置（税率口径、导出、交接包、数据自检、一句话问数据）
-- ---------------------------------------------------------------------------
SET @channel_root_id = (SELECT id FROM system_menu WHERE parent_id = 0 AND path = '/channel' AND deleted = b'0' LIMIT 1);

INSERT INTO system_menu (name, type, sort, parent_id, path, icon, component, status)
SELECT '工具与设置', 1, 9, @channel_root_id, 'tools', 'ep:setting', '', 0
WHERE @channel_root_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE parent_id = @channel_root_id AND path = 'tools' AND deleted = b'0');
SET @tools_group_id = (SELECT id FROM system_menu WHERE parent_id = @channel_root_id AND path = 'tools' AND deleted = b'0' LIMIT 1);

-- 税率口径设置
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '税率口径', '', 2, 1, @tools_group_id, 'tax', 'ep:coin', 'channel/tax/index', 0, 'ChannelTax'
WHERE @tools_group_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component = 'channel/tax/index');
SET @tax_menu_id = (SELECT id FROM system_menu WHERE component = 'channel/tax/index' AND deleted = b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '查看税率', 'channel:tax:query', 3, 1, @tax_menu_id, '', '', '', 0
WHERE @tax_menu_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission = 'channel:tax:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '修改税率', 'channel:tax:update', 3, 2, @tax_menu_id, '', '', '', 0
WHERE @tax_menu_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission = 'channel:tax:update');

-- 导出中心
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '导出中心', '', 2, 2, @tools_group_id, 'export', 'ep:download', 'channel/export/index', 0, 'ChannelExport'
WHERE @tools_group_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component = 'channel/export/index');
SET @export_menu_id = (SELECT id FROM system_menu WHERE component = 'channel/export/index' AND deleted = b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '导出欠款清单', 'channel:export:debt', 3, 1, @export_menu_id, '', '', '', 0
WHERE @export_menu_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission = 'channel:export:debt');

-- 交接包
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '交接包', '', 2, 3, @tools_group_id, 'handover', 'ep:files', 'channel/handover/index', 0, 'ChannelHandover'
WHERE @tools_group_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component = 'channel/handover/index');
SET @handover_menu_id = (SELECT id FROM system_menu WHERE component = 'channel/handover/index' AND deleted = b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '查看交接包', 'channel:handover:query', 3, 1, @handover_menu_id, '', '', '', 0
WHERE @handover_menu_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission = 'channel:handover:query');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '导出交接包', 'channel:handover:export', 3, 2, @handover_menu_id, '', '', '', 0
WHERE @handover_menu_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission = 'channel:handover:export');

-- 数据自检
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '数据自检', '', 2, 4, @tools_group_id, 'data-check', 'ep:checked', 'channel/datacheck/index', 0, 'ChannelDataCheck'
WHERE @tools_group_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component = 'channel/datacheck/index');
SET @datacheck_menu_id = (SELECT id FROM system_menu WHERE component = 'channel/datacheck/index' AND deleted = b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '查看数据自检', 'channel:data-check:query', 3, 1, @datacheck_menu_id, '', '', '', 0
WHERE @datacheck_menu_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission = 'channel:data-check:query');

-- 一句话问数据
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '一句话问数据', '', 2, 5, @tools_group_id, 'nl-query', 'ep:magic-stick', 'channel/nlquery/index', 0, 'ChannelNlQuery'
WHERE @tools_group_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component = 'channel/nlquery/index');
SET @nlquery_menu_id = (SELECT id FROM system_menu WHERE component = 'channel/nlquery/index' AND deleted = b'0' LIMIT 1);
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '一句话问数据', 'channel:nl-query:ask', 3, 1, @nlquery_menu_id, '', '', '', 0
WHERE @nlquery_menu_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE permission = 'channel:nl-query:ask');

-- 已有「欠款查询」权限的角色，默认授予以上新菜单与按钮；如需按角色细分，请在角色管理中调整
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT granted.role_id, added.id, 'system', 'system', granted.tenant_id
FROM system_role_menu granted
JOIN system_menu source_menu ON source_menu.id = granted.menu_id AND source_menu.permission = 'channel:debt:query'
JOIN system_menu added ON added.id IN (@tools_group_id, @tax_menu_id, @export_menu_id, @handover_menu_id, @datacheck_menu_id, @nlquery_menu_id)
     AND added.deleted = b'0'
WHERE granted.deleted = b'0'
AND NOT EXISTS (SELECT 1 FROM system_role_menu existing WHERE existing.role_id = granted.role_id AND existing.menu_id = added.id AND existing.deleted = b'0');

INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT granted.role_id, added.id, 'system', 'system', granted.tenant_id
FROM system_role_menu granted
JOIN system_menu source_menu ON source_menu.id = granted.menu_id AND source_menu.permission = 'channel:debt:query'
JOIN system_menu added ON added.permission IN ('channel:tax:query', 'channel:tax:update', 'channel:export:debt',
        'channel:handover:query', 'channel:handover:export', 'channel:data-check:query', 'channel:nl-query:ask')
     AND added.deleted = b'0'
WHERE granted.deleted = b'0'
AND NOT EXISTS (SELECT 1 FROM system_role_menu existing WHERE existing.role_id = granted.role_id AND existing.menu_id = added.id AND existing.deleted = b'0');

-- ---------------------------------------------------------------------------
-- 62. 多人预留：恢复 20261018 隐藏的框架菜单
--
-- 背景：channel-business-upgrade-20261018.sql 第 7 条把「工作流程」（/bpm）与三个框架
--       外链（作者动态 / Boot 文档 / Cloud 文档）的 visible 置为 b'0'。本脚本把它们恢复为
--       可见，仅改 visible，不动菜单、权限与角色授权，可重复执行。
--
-- 如需再次隐藏（回退本脚本）：
--   UPDATE system_menu SET visible = b'0'
--   WHERE deleted = b'0' AND (path = '/bpm' OR path IN ('https://www.channel-sales.cn', 'https://doc.channel-sales.cn/', 'https://cloud.channel-sales.cn'));
-- ---------------------------------------------------------------------------
UPDATE system_menu SET visible = b'1'
WHERE parent_id = 0 AND deleted = b'0' AND visible = b'0'
  AND (path = '/bpm' OR path IN ('https://www.channel-sales.cn', 'https://doc.channel-sales.cn/', 'https://cloud.channel-sales.cn'));
