-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-10-30，研发闭环第二期 2a：研发设置 + 仓库目录）
--
-- 适用：已执行过 channel-business-upgrade-20261029.sql 的环境。可重复执行。
-- 执行：mysql --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261030.sql
--
-- 内容：
--   1. channel_dev_setting      研发设置（Codeup 连接、AI Review 开关与额度、默认审查要点），每租户一条
--   2. channel_dev_repository   代码仓库目录（全量同步进来的仓库，匹配状态）
--   3. channel_dev_sync_log     同步日志
--   4. 菜单与权限：研发目录 + 代码仓库页面 + 研发设置页面
-- ============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 1. 研发设置（每租户一条）
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_dev_setting (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  domain varchar(128) NOT NULL DEFAULT 'openapi-rdc.aliyuncs.com' COMMENT 'Codeup 服务接入点域名',
  organization_id varchar(64) NOT NULL DEFAULT '' COMMENT '云效组织 ID（中心版必填）',
  token varchar(1000) NULL COMMENT '个人访问令牌（加密存储，接口只返回打码值）',
  review_enabled bit(1) NOT NULL DEFAULT b'1' COMMENT 'AI Review 总开关',
  review_push_enabled bit(1) NOT NULL DEFAULT b'0' COMMENT '默认分支直接推送是否也审',
  daily_token_budget bigint NOT NULL DEFAULT 2000000 COMMENT '每日 token 上限',
  default_review_rules text NULL COMMENT '默认审查要点（可被项目级覆盖）',
  last_full_sync_at datetime NULL COMMENT '最近一次全量同步仓库的时间',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_dev_setting (tenant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='研发设置';

-- ---------------------------------------------------------------------------
-- 2. 代码仓库目录
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_dev_repository (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  codeup_repository_id bigint NOT NULL COMMENT 'Codeup 仓库编号',
  name varchar(200) NOT NULL COMMENT '仓库名',
  path_with_namespace varchar(500) NULL COMMENT '完整路径（代码组/仓库）',
  description varchar(1000) NULL COMMENT '描述',
  web_url varchar(500) NULL COMMENT 'Codeup 网页地址',
  default_branch varchar(128) NULL COMMENT '默认分支',
  archived bit(1) NOT NULL DEFAULT b'0' COMMENT '是否已归档',
  visibility varchar(32) NULL COMMENT '可见性',
  last_activity_at datetime NULL COMMENT '最近活动时间',
  remote_deleted bit(1) NOT NULL DEFAULT b'0' COMMENT 'Codeup 上已删除（本地保留）',
  match_status varchar(16) NOT NULL DEFAULT 'unanalyzed' COMMENT 'unanalyzed 待分析、pending 待匹配、matched 已匹配、shelved 搁置、ignored 忽略、internal 内部项目',
  project_id bigint NULL COMMENT '已匹配的项目',
  opportunity_id bigint NULL COMMENT '冗余的商机编号，用于可见范围',
  webhook_secret varchar(1000) NULL COMMENT 'webhook 密钥（加密，可空）',
  last_commit_synced_at datetime NULL COMMENT '最近一次同步提交的时间',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_dev_repository (tenant_id, codeup_repository_id),
  KEY idx_dev_repository_status (tenant_id, deleted, match_status),
  KEY idx_dev_repository_project (tenant_id, deleted, project_id),
  CONSTRAINT ck_dev_repository_status CHECK (match_status IN ('unanalyzed', 'pending', 'matched', 'shelved', 'ignored', 'internal'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='代码仓库目录';

-- ---------------------------------------------------------------------------
-- 3. 同步日志
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_dev_sync_log (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  scope varchar(16) NOT NULL COMMENT 'catalog 仓库目录、repository 单个仓库',
  repository_id bigint NULL COMMENT '仓库编号（scope=repository 时）',
  trigger_type varchar(16) NOT NULL COMMENT 'manual / poll / webhook',
  status varchar(16) NOT NULL COMMENT 'running / success / failed',
  fetched int NOT NULL DEFAULT 0 COMMENT '本次同步条数',
  error varchar(1000) NULL COMMENT '失败原因',
  started_time datetime NOT NULL COMMENT '开始时间',
  ended_time datetime NULL COMMENT '结束时间',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  KEY idx_dev_sync_log (tenant_id, deleted, scope, started_time),
  CONSTRAINT ck_dev_sync_scope CHECK (scope IN ('catalog', 'repository')),
  CONSTRAINT ck_dev_sync_trigger CHECK (trigger_type IN ('manual', 'poll', 'webhook')),
  CONSTRAINT ck_dev_sync_status CHECK (status IN ('running', 'success', 'failed'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='研发同步日志';

-- ---------------------------------------------------------------------------
-- 4. 菜单与权限
-- ---------------------------------------------------------------------------
SET @channel_root_id = (SELECT id FROM system_menu WHERE parent_id = 0 AND path = '/channel' AND deleted = b'0' LIMIT 1);

-- 研发目录（排在业务助手前面，与三目录相邻）
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '研发', '', 1, 12, @channel_root_id, 'dev', 'ep:cpu', '', 0, ''
WHERE @channel_root_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE parent_id = @channel_root_id AND path = 'dev' AND deleted = b'0');
SET @dev_root_id = (SELECT id FROM system_menu WHERE parent_id = @channel_root_id AND path = 'dev' AND deleted = b'0' LIMIT 1);

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '代码仓库', '', 2, 1, @dev_root_id, 'dev-repository', 'ep:folder', 'channel/devrepository/index', 0, 'ChannelDevRepository'
WHERE @dev_root_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component = 'channel/devrepository/index');

-- 研发设置：优先挂在系统设置下，没有就挂在渠道根下
SET @system_root_id = (SELECT id FROM system_menu WHERE parent_id = 0 AND path = '/system' AND deleted = b'0' LIMIT 1);
SET @setting_parent_id = COALESCE(@system_root_id, @channel_root_id);
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, component_name)
SELECT '研发设置', '', 2, 90, @setting_parent_id, 'dev-setting', 'ep:setting', 'channel/devsetting/index', 0, 'ChannelDevSetting'
WHERE @setting_parent_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM system_menu WHERE component = 'channel/devsetting/index');

-- 权限点（type=3）：研发设置只给管理员（超管不受限，不自动授权）
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '研发设置查询', 'channel:dev-setting:query', 3, 1, s.id, '', '', '', 0 FROM system_menu s
WHERE s.component = 'channel/devsetting/index' AND s.deleted = b'0'
  AND NOT EXISTS (SELECT 1 FROM system_menu e WHERE e.permission = 'channel:dev-setting:query' AND e.deleted = b'0');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '研发设置修改', 'channel:dev-setting:update', 3, 2, s.id, '', '', '', 0 FROM system_menu s
WHERE s.component = 'channel/devsetting/index' AND s.deleted = b'0'
  AND NOT EXISTS (SELECT 1 FROM system_menu e WHERE e.permission = 'channel:dev-setting:update' AND e.deleted = b'0');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '研发查看', 'channel:project-dev:query', 3, 3, s.id, '', '', '', 0 FROM system_menu s
WHERE s.component = 'channel/devrepository/index' AND s.deleted = b'0'
  AND NOT EXISTS (SELECT 1 FROM system_menu e WHERE e.permission = 'channel:project-dev:query' AND e.deleted = b'0');
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status)
SELECT '研发操作', 'channel:project-dev:update', 3, 4, s.id, '', '', '', 0 FROM system_menu s
WHERE s.component = 'channel/devrepository/index' AND s.deleted = b'0'
  AND NOT EXISTS (SELECT 1 FROM system_menu e WHERE e.permission = 'channel:project-dev:update' AND e.deleted = b'0');

-- 授权：有「交付项目查询」权限的角色自动获得代码仓库菜单与研发查看
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT DISTINCT granted.role_id, added.id, 'system', 'system', granted.tenant_id
FROM system_role_menu granted
JOIN system_menu perm ON perm.id = granted.menu_id AND perm.permission = 'channel:project:query' AND perm.deleted = b'0'
JOIN system_menu added ON added.component = 'channel/devrepository/index' AND added.deleted = b'0'
WHERE NOT EXISTS (SELECT 1 FROM system_role_menu x WHERE x.role_id = granted.role_id AND x.menu_id = added.id AND x.deleted = b'0');

INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT DISTINCT granted.role_id, added.id, 'system', 'system', granted.tenant_id
FROM system_role_menu granted
JOIN system_menu perm ON perm.id = granted.menu_id AND perm.permission = 'channel:project:query' AND perm.deleted = b'0'
JOIN system_menu added ON added.permission = 'channel:project-dev:query' AND added.deleted = b'0'
WHERE NOT EXISTS (SELECT 1 FROM system_role_menu x WHERE x.role_id = granted.role_id AND x.menu_id = added.id AND x.deleted = b'0');
