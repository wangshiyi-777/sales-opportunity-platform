-- ===================================================================================================
-- 十期 Batch 2 · 个人随手记入站令牌 + 角色群零金额推送 + Webhook 发送人手机号映射
--
-- 只建两张表 + 给 channel_inbox_item 幂等加两列；不插菜单、不建权限码、不写 system_role_menu。
-- 全部语句幂等可重跑（CREATE TABLE IF NOT EXISTS / information_schema 守卫）。
-- ===================================================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 1) 个人随手记入站令牌：一人一条，明文不落库（只存 SHA-256 hex + 脱敏提示）
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_inbox_token (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  user_id bigint NOT NULL COMMENT '持有人',
  token_hash char(64) NOT NULL COMMENT 'SHA-256(明文) hex，明文不落库',
  token_hint varchar(24) NOT NULL COMMENT '前 8 位...后 4 位',
  enabled bit(1) NOT NULL DEFAULT b'1' COMMENT '是否启用',
  last_used_time datetime NULL COMMENT '最近一次使用时间',
  use_count int NOT NULL DEFAULT 0 COMMENT '累计使用次数',
  lock_version int NOT NULL DEFAULT 0 COMMENT '并发版本，更新时条件比较并递增',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_inbox_token_hash (token_hash),
  UNIQUE KEY uk_inbox_token_user (tenant_id, user_id, deleted)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='随手记个人入站令牌';

-- ---------------------------------------------------------------------------
-- 2) 角色群推送端点：7 个标准角色各一条（企微 / 飞书 / 钉钉）
--    webhook_url 与 sign_secret 由 EncryptTypeHandler 加密后落库，接口只回显主机名 + 末尾 4 位。
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_push_role_group (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  role_code varchar(64) NOT NULL COMMENT '标准角色码：channel_boss 等 7 类',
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
  UNIQUE KEY uk_push_role_group (tenant_id, role_code, platform, deleted),
  KEY idx_push_role_group_enabled (tenant_id, deleted, enabled)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='渠道角色群推送端点';

-- ---------------------------------------------------------------------------
-- 3) 收件箱幂等加列：经个人令牌入站时的令牌编号 + 发送人解析结果枚举
-- ---------------------------------------------------------------------------
SET @ddl := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.columns
     WHERE table_schema = DATABASE() AND table_name = 'channel_inbox_item' AND column_name = 'inbound_token_id') = 0,
  'ALTER TABLE channel_inbox_item ADD COLUMN inbound_token_id bigint NULL COMMENT ''经个人令牌入站时的令牌编号''',
  'DO 0'));
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.columns
     WHERE table_schema = DATABASE() AND table_name = 'channel_inbox_item' AND column_name = 'sender_resolve') = 0,
  'ALTER TABLE channel_inbox_item ADD COLUMN sender_resolve varchar(24) NULL COMMENT ''token / mobile_matched / mobile_none / mobile_ambiguous / mobile_no_perm / fallback''',
  'DO 0'));
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
