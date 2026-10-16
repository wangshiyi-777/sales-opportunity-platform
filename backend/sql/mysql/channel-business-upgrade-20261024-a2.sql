-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-10-24，优化路线图阶段七/八：接单谈判与经营洞察）
--
-- 适用：已执行过 channel-business-upgrade-20261023.sql 的环境。可重复执行。
-- 执行：mysql --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261024-a2.sql
--
-- 内容（见 docs/product/优化路线图.md）：
--   15 报价建议        （查询聚合，无需改表）
--   55 相似项目参考    （查询聚合，无需改表）
--   34 成本价校准      （查询聚合，无需改表）
--   58 谈判陪练        （查询聚合，无需改表）
--   57 渠道健康度      （channel_party_health 日快照表）
--   39 项目风险评分    （查询聚合，无需改表）
-- ============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 57. 渠道健康度：画像指标合成分数，按日留存快照
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_party_health (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  channel_party_id bigint NOT NULL COMMENT '渠道主体',
  stat_date date NOT NULL COMMENT '统计日期（快照日）',
  score decimal(6,2) NOT NULL COMMENT '健康度综合分 0-100，越高越健康',
  level varchar(16) NOT NULL COMMENT '等级：excellent 优秀、good 良好、fair 一般、warning 预警',
  detail json NULL COMMENT '各分项得分与原始指标',
  audit varchar(64) NULL DEFAULT '' COMMENT '审计：计算来源/规则版本',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_party_health_date (tenant_id, channel_party_id, stat_date),
  KEY idx_party_health_date (tenant_id, deleted, stat_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='渠道健康度日快照';

-- ---------------------------------------------------------------------------
-- 菜单与权限：新增「接单谈判洞察」目录与 6 个功能页
-- ---------------------------------------------------------------------------
SET @channel_root_id = (SELECT id FROM system_menu WHERE parent_id=0 AND path='/channel' AND deleted=b'0' LIMIT 1);
INSERT INTO system_menu (name, type, sort, parent_id, path, icon, status)
SELECT '接单谈判洞察', 1, 10, @channel_root_id, 'deal-insight', 'ep:trend-charts', 0
WHERE @channel_root_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE parent_id=@channel_root_id AND path='deal-insight');
SET @insight_id = (SELECT id FROM system_menu WHERE parent_id=@channel_root_id AND path='deal-insight' AND deleted=b'0' LIMIT 1);

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '报价建议', '', 2, 1, @insight_id, 'quote-advice', 'ep:price-tag', 'channel/quoteadvice/index', 0, 'ChannelQuoteAdvice'
WHERE @insight_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/quoteadvice/index');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '相似项目参考', '', 2, 2, @insight_id, 'similar-projects', 'ep:connection', 'channel/similarproject/index', 0, 'ChannelSimilarProject'
WHERE @insight_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/similarproject/index');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '成本价校准', '', 2, 3, @insight_id, 'cost-calibration', 'ep:scale-to-original', 'channel/costcalibration/index', 0, 'ChannelCostCalibration'
WHERE @insight_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/costcalibration/index');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '谈判陪练', '', 2, 4, @insight_id, 'negotiation-roleplay', 'ep:chat-line-round', 'channel/negotiation/index', 0, 'ChannelNegotiation'
WHERE @insight_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/negotiation/index');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '渠道健康度', '', 2, 5, @insight_id, 'party-health', 'ep:first-aid-kit', 'channel/partyhealth/index', 0, 'ChannelPartyHealth'
WHERE @insight_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/partyhealth/index');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '项目风险评分', '', 2, 6, @insight_id, 'project-risk', 'ep:warning', 'channel/projectrisk/index', 0, 'ChannelProjectRisk'
WHERE @insight_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component='channel/projectrisk/index');

-- 已有欠款查询权限的角色，默认授予「接单谈判洞察」目录及全部页面
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT granted.role_id, added.id, 'system', 'system', granted.tenant_id
FROM system_role_menu granted
JOIN system_menu source_menu ON source_menu.id = granted.menu_id AND source_menu.permission = 'channel:debt:query'
JOIN system_menu added ON (added.id = @insight_id
    OR added.component IN ('channel/quoteadvice/index', 'channel/similarproject/index', 'channel/costcalibration/index',
        'channel/negotiation/index', 'channel/partyhealth/index', 'channel/projectrisk/index'))
  AND added.deleted = b'0'
WHERE granted.deleted = b'0' AND @insight_id IS NOT NULL
AND NOT EXISTS (SELECT 1 FROM system_role_menu existing WHERE existing.role_id = granted.role_id AND existing.menu_id = added.id AND existing.deleted = b'0');
