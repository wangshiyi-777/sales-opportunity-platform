-- ===================================================================================================
-- 十期 Batch 1 · 主动推送闭环（按角色主动推送 + 随手记低阻力入账）
--
-- 只建两张表，绝不新建菜单 / 权限码；授权只补真实已存在的 channel:task:query / channel:task:update。
-- 全部语句幂等可重跑（CREATE TABLE IF NOT EXISTS / NOT EXISTS 守卫）。
-- ===================================================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 1) 推送端点：一人一平台一条（企微 / 飞书 / 钉钉）
--    webhook_url 与 sign_secret 由 EncryptTypeHandler 加密后落库，接口只回显主机名 + 末尾 4 位。
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_push_endpoint (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  user_id bigint NOT NULL COMMENT '接收人',
  platform varchar(16) NOT NULL COMMENT '推送平台：wecom、feishu、dingtalk',
  webhook_url varchar(1024) NOT NULL COMMENT 'Webhook 地址（加密存储）',
  sign_secret varchar(512) NULL COMMENT '签名密钥（加密存储，可空）',
  enabled bit(1) NOT NULL DEFAULT b'1' COMMENT '是否启用',
  last_status varchar(16) NULL COMMENT '最近一次推送结果：sent、failed',
  last_time datetime NULL COMMENT '最近一次推送时间',
  lock_version int NOT NULL DEFAULT 0 COMMENT '并发版本，更新时条件比较并递增',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_push_endpoint_user (tenant_id, user_id, platform, deleted),
  KEY idx_push_endpoint_user (tenant_id, deleted, user_id, enabled)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='渠道主动推送端点';

-- ---------------------------------------------------------------------------
-- 2) 推送流水：按 (租户, 去重键) 唯一，INSERT IGNORE 防当日重复推送
--    dedup_key = digest:{endpointId}:{yyyyMMdd}
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_push_log (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  endpoint_id bigint NOT NULL COMMENT '推送端点编号',
  user_id bigint NOT NULL COMMENT '接收人',
  dedup_key varchar(160) NOT NULL COMMENT '当日去重键：digest:{endpointId}:{yyyyMMdd}',
  status varchar(16) NOT NULL DEFAULT 'sending' COMMENT '状态：sending、sent、failed',
  attempts int NOT NULL DEFAULT 0 COMMENT '已尝试次数，达到 3 次不再重试',
  item_count int NOT NULL DEFAULT 0 COMMENT '本条摘要包含的待办条数',
  error_summary varchar(500) NULL COMMENT '失败原因摘要',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_push_log (tenant_id, dedup_key),
  KEY idx_push_log_user (tenant_id, deleted, user_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='渠道主动推送流水';

-- ---------------------------------------------------------------------------
-- 3) 防御性授权补强：确认 7 个标准角色都拿到 channel:task:query / channel:task:update
--    （权限码均为库中真实存在的旧码，不新建任何权限码，不插菜单）
-- ---------------------------------------------------------------------------
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT r.id, m.id, 'system', 'system', r.tenant_id
FROM system_role r
JOIN system_menu m ON m.deleted = b'0'
  AND m.permission IN ('channel:task:query', 'channel:task:update')
WHERE r.deleted = b'0'
  AND r.code IN ('channel_boss', 'channel_sales_mgr', 'channel_sales', 'channel_pm',
                 'channel_impl', 'channel_dev', 'channel_finance')
  AND NOT EXISTS (SELECT 1 FROM system_role_menu x
                  WHERE x.role_id = r.id AND x.menu_id = m.id AND x.deleted = b'0');
