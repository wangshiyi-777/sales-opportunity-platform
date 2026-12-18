-- ===================================================================================================
-- 第 8 批（数据 / 并发 / 导入导出）· R5-07：应付台账加并发版本列 lock_version
--
-- 现状：channel_payable 之前没有 lock_version，update() 只按 id 覆盖，两个页面同时编辑同一笔应付时
--   后写覆盖（Last-Writer-Wins），金额 / 状态容易被悄悄改掉。
--
-- 方案：补一列 lock_version int NOT NULL DEFAULT 0（与其它单据口径一致），服务层 update 时带上
--   WHERE lock_version=? 并递增，撞不到就报「数据已被他人修改」。只增列，不改现有数据；幂等可重跑。
-- ===================================================================================================
SET NAMES utf8mb4;

SET @ddl := (SELECT IF(
  (SELECT COUNT(*) FROM information_schema.columns
     WHERE table_schema = DATABASE() AND table_name = 'channel_payable' AND column_name = 'lock_version') = 0,
  'ALTER TABLE channel_payable ADD COLUMN lock_version int NOT NULL DEFAULT 0 COMMENT ''并发版本，更新时条件比较并递增'' AFTER paid_date',
  'DO 0'));
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
