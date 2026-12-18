-- ===================================================================================================
-- 第 8 批（数据 / 并发 / 导入导出）· R6-07 补充：收件箱机器人去重键改为「未删除时的 external_msg_id」
--
-- 现状：uk_inbox_external_msg (tenant_id, external_msg_id) 不含 deleted。解析失败要「软删占位后允许重投」时，
--   软删行仍占着唯一键，重投会一直被挡——所以才不得不物理删。改成生成列后：
--   deleted=0 时 active_external_msg_id = external_msg_id（照常占键）；deleted=1 时为 NULL（不占键）。
--   这样解析失败可以「置 status='failed' 并软删、保留原文」，平台重投即可重新占键进来。
--
-- 兼容：不修改任何现有行数据；未删除记录的键约束语义不变。幂等可重跑（information_schema 守卫）。
-- ===================================================================================================
SET NAMES utf8mb4;

-- 1) 生成列：未删除时的 external_msg_id
SET @ddl := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.columns
     WHERE table_schema = DATABASE() AND table_name = 'channel_inbox_item' AND column_name = 'active_external_msg_id') = 0,
  'ALTER TABLE channel_inbox_item ADD COLUMN active_external_msg_id varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci GENERATED ALWAYS AS (CASE WHEN `deleted` = b''0'' THEN `external_msg_id` ELSE NULL END) VIRTUAL COMMENT ''未删除时的外部消息号：软删后置空，允许重投''',
  'DO 0'));
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2) 删掉旧的 (tenant_id, external_msg_id) 唯一键
SET @ddl := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.statistics
     WHERE table_schema = DATABASE() AND table_name = 'channel_inbox_item' AND index_name = 'uk_inbox_external_msg'
       AND column_name = 'external_msg_id') > 0,
  'ALTER TABLE channel_inbox_item DROP INDEX uk_inbox_external_msg',
  'DO 0'));
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 3) 在生成列上重建唯一键
SET @ddl := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.statistics
     WHERE table_schema = DATABASE() AND table_name = 'channel_inbox_item' AND index_name = 'uk_inbox_external_msg') = 0,
  'ALTER TABLE channel_inbox_item ADD UNIQUE KEY uk_inbox_external_msg (tenant_id, active_external_msg_id)',
  'DO 0'));
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
