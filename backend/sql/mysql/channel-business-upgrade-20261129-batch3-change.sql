-- 第三批：变更评估与两步生效。
SET NAMES utf8mb4;
-- MySQL 8 的 ADD COLUMN 通过元数据判定后执行。
DROP PROCEDURE IF EXISTS channel_add_column_batch3;
DELIMITER $$
CREATE PROCEDURE channel_add_column_batch3(IN table_name_arg varchar(64), IN column_name_arg varchar(64), IN column_definition varchar(255))
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema=DATABASE() AND table_name=table_name_arg AND column_name=column_name_arg
  ) THEN
    SET @channel_ddl = CONCAT('ALTER TABLE `',table_name_arg,'` ADD COLUMN `',column_name_arg,'` ',column_definition);
    PREPARE channel_stmt FROM @channel_ddl;
    EXECUTE channel_stmt;
    DEALLOCATE PREPARE channel_stmt;
  END IF;
END$$
DELIMITER ;
CALL channel_add_column_batch3('channel_change', 'estimated_man_days', 'decimal(10,2) NULL');
CALL channel_add_column_batch3('channel_change', 'settle_mode', 'varchar(32) NULL');
CALL channel_add_column_batch3('channel_change', 'settled_amount', 'decimal(18,2) NULL');
CALL channel_add_column_batch3('channel_change', 'adjustment_id', 'bigint NULL');
CALL channel_add_column_batch3('channel_change', 'schedule_shifted', 'bit(1) NOT NULL DEFAULT b''0''');
CALL channel_add_column_batch3('channel_change', 'price_applied', 'bit(1) NOT NULL DEFAULT b''0''');
DROP PROCEDURE channel_add_column_batch3;
