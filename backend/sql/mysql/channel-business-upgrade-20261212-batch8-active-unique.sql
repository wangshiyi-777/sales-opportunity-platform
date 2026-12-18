-- ===================================================================================================
-- 第 8 批（数据 / 并发 / 导入导出）· R5-04：软删记录不再占用唯一编码
--
-- 现状：channel_party / channel_opportunity / channel_contract / channel_project 的唯一编码
--   UK 是 (tenant_id, code)，不含 deleted。旧代码走 MyBatis-Plus @TableLogic 软删（deleted=1），
--   删掉的编码仍留在唯一键里，重建同码就报「唯一编码或幂等键已存在」，而列表又看不到那条记录。
--
-- 方案（生产安全，零改现有数据）：把唯一编码改成「生成列 active_code」上的唯一索引——
--   deleted = 0 时 active_code = code（照常占码）；deleted = 1 时 active_code = NULL（不占码）。
--   MySQL/InnoDB 唯一索引允许多个 NULL，因此软删记录可以任意多、彼此不冲突，也不再挡住同码重建。
--   软删行仍保留原标题 code（导出/审计仍看得到原文），只是不再参与唯一约束。
--
-- 兼容性：不修改任何现有行的数据，DDL 在本批新 jar 启动前执行；老版本代码语义本就基于 (code)，
--   新索引对未删除记录仍是「同租户同码唯一」，行为不变。整段脚本幂等可重跑（information_schema 守卫）。
--
-- 校验：已确认码列与 deleted 列字符集/排序规则一致，生成列显式声明 utf8mb4_unicode_ci，
--   避免继承表默认规则后与父键不匹配（MySQL 错误 3780）。
-- ===================================================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------------------------------
-- channel_party：uk_party_code (tenant_id, code) → (tenant_id, active_code)
-- ---------------------------------------------------------------------------------------------------
SET @ddl := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.columns
     WHERE table_schema = DATABASE() AND table_name = 'channel_party' AND column_name = 'active_code') = 0,
  'ALTER TABLE channel_party ADD COLUMN active_code varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci GENERATED ALWAYS AS (CASE WHEN `deleted` = b''0'' THEN `code` ELSE NULL END) VIRTUAL COMMENT ''未删除时的编码：软删后置空，释放唯一码''',
  'DO 0'));
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.statistics
     WHERE table_schema = DATABASE() AND table_name = 'channel_party' AND index_name = 'uk_party_code'
       AND column_name = 'code') > 0,
  'ALTER TABLE channel_party DROP INDEX uk_party_code',
  'DO 0'));
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.statistics
     WHERE table_schema = DATABASE() AND table_name = 'channel_party' AND index_name = 'uk_party_code') = 0,
  'ALTER TABLE channel_party ADD UNIQUE KEY uk_party_code (tenant_id, active_code)',
  'DO 0'));
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------------------------------
-- channel_opportunity：uk_opportunity_code (tenant_id, code) → (tenant_id, active_code)
--   注意保留 uk_opportunity_import，只替换编码唯一键。
-- ---------------------------------------------------------------------------------------------------
SET @ddl := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.columns
     WHERE table_schema = DATABASE() AND table_name = 'channel_opportunity' AND column_name = 'active_code') = 0,
  'ALTER TABLE channel_opportunity ADD COLUMN active_code varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci GENERATED ALWAYS AS (CASE WHEN `deleted` = b''0'' THEN `code` ELSE NULL END) VIRTUAL COMMENT ''未删除时的编码：软删后置空，释放唯一码''',
  'DO 0'));
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.statistics
     WHERE table_schema = DATABASE() AND table_name = 'channel_opportunity' AND index_name = 'uk_opportunity_code'
       AND column_name = 'code') > 0,
  'ALTER TABLE channel_opportunity DROP INDEX uk_opportunity_code',
  'DO 0'));
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.statistics
     WHERE table_schema = DATABASE() AND table_name = 'channel_opportunity' AND index_name = 'uk_opportunity_code') = 0,
  'ALTER TABLE channel_opportunity ADD UNIQUE KEY uk_opportunity_code (tenant_id, active_code)',
  'DO 0'));
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------------------------------
-- channel_contract：uk_contract_code (tenant_id, code) → (tenant_id, active_code)
-- ---------------------------------------------------------------------------------------------------
SET @ddl := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.columns
     WHERE table_schema = DATABASE() AND table_name = 'channel_contract' AND column_name = 'active_code') = 0,
  'ALTER TABLE channel_contract ADD COLUMN active_code varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci GENERATED ALWAYS AS (CASE WHEN `deleted` = b''0'' THEN `code` ELSE NULL END) VIRTUAL COMMENT ''未删除时的编码：软删后置空，释放唯一码''',
  'DO 0'));
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.statistics
     WHERE table_schema = DATABASE() AND table_name = 'channel_contract' AND index_name = 'uk_contract_code'
       AND column_name = 'code') > 0,
  'ALTER TABLE channel_contract DROP INDEX uk_contract_code',
  'DO 0'));
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.statistics
     WHERE table_schema = DATABASE() AND table_name = 'channel_contract' AND index_name = 'uk_contract_code') = 0,
  'ALTER TABLE channel_contract ADD UNIQUE KEY uk_contract_code (tenant_id, active_code)',
  'DO 0'));
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------------------------------
-- channel_project：uk_project_code (tenant_id, code) → (tenant_id, active_code)
-- ---------------------------------------------------------------------------------------------------
SET @ddl := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.columns
     WHERE table_schema = DATABASE() AND table_name = 'channel_project' AND column_name = 'active_code') = 0,
  'ALTER TABLE channel_project ADD COLUMN active_code varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci GENERATED ALWAYS AS (CASE WHEN `deleted` = b''0'' THEN `code` ELSE NULL END) VIRTUAL COMMENT ''未删除时的编码：软删后置空，释放唯一码''',
  'DO 0'));
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.statistics
     WHERE table_schema = DATABASE() AND table_name = 'channel_project' AND index_name = 'uk_project_code'
       AND column_name = 'code') > 0,
  'ALTER TABLE channel_project DROP INDEX uk_project_code',
  'DO 0'));
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.statistics
     WHERE table_schema = DATABASE() AND table_name = 'channel_project' AND index_name = 'uk_project_code') = 0,
  'ALTER TABLE channel_project ADD UNIQUE KEY uk_project_code (tenant_id, active_code)',
  'DO 0'));
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------------------------------
-- 附：软删编码不再占唯一码后，原 (tenant_id, code) 唯一键没了，按 code 反查会失去索引。
-- 补普通二级索引 idx_*_code(tenant_id, code)，让「按编码查主体/商机/合同/项目」仍走索引。
-- ---------------------------------------------------------------------------------------------------
SET @ddl := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.statistics
     WHERE table_schema = DATABASE() AND table_name = 'channel_party' AND index_name = 'idx_party_code') = 0,
  'ALTER TABLE channel_party ADD KEY idx_party_code (tenant_id, code)',
  'DO 0'));
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.statistics
     WHERE table_schema = DATABASE() AND table_name = 'channel_opportunity' AND index_name = 'idx_opportunity_code') = 0,
  'ALTER TABLE channel_opportunity ADD KEY idx_opportunity_code (tenant_id, code)',
  'DO 0'));
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.statistics
     WHERE table_schema = DATABASE() AND table_name = 'channel_contract' AND index_name = 'idx_contract_code') = 0,
  'ALTER TABLE channel_contract ADD KEY idx_contract_code (tenant_id, code)',
  'DO 0'));
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.statistics
     WHERE table_schema = DATABASE() AND table_name = 'channel_project' AND index_name = 'idx_project_code') = 0,
  'ALTER TABLE channel_project ADD KEY idx_project_code (tenant_id, code)',
  'DO 0'));
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------------------------------
-- uk_opportunity_import (tenant_id, import_key)：改为「未删除时的 import_key」上的唯一键，
--   让软删掉的那条商机不再挡住同 key 再导入（导入按识别键更新，删了应当能重建）。
--   import_key 本身可空；生成列 active_import_key 在 deleted=1 时为 NULL（不占键）。
-- ---------------------------------------------------------------------------------------------------
SET @ddl := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.columns
     WHERE table_schema = DATABASE() AND table_name = 'channel_opportunity' AND column_name = 'active_import_key') = 0,
  'ALTER TABLE channel_opportunity ADD COLUMN active_import_key varchar(300) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci GENERATED ALWAYS AS (CASE WHEN `deleted` = b''0'' THEN `import_key` ELSE NULL END) VIRTUAL COMMENT ''未删除时的导入识别键：软删后置空，同键可再导入''',
  'DO 0'));
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.statistics
     WHERE table_schema = DATABASE() AND table_name = 'channel_opportunity' AND index_name = 'uk_opportunity_import'
       AND column_name = 'import_key') > 0,
  'ALTER TABLE channel_opportunity DROP INDEX uk_opportunity_import',
  'DO 0'));
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.statistics
     WHERE table_schema = DATABASE() AND table_name = 'channel_opportunity' AND index_name = 'uk_opportunity_import') = 0,
  'ALTER TABLE channel_opportunity ADD UNIQUE KEY uk_opportunity_import (tenant_id, active_import_key)',
  'DO 0'));
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
