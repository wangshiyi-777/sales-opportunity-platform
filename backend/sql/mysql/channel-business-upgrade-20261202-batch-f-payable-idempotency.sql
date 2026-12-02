-- 四期批次 F：应付幂等键（D-6 剩余项）
--
-- 背景（代码审查 D-6）：应付登记没有幂等键，双击「保存」就会登记两笔应付；
-- 与到账 / 发票 / 核销 / 扣减的约定不一致（那几张表都是 request_key NOT NULL + 唯一键）。
--
-- 做法与既有表完全一致：request_key NOT NULL，唯一键 (tenant_id, request_key)。
-- 可重复执行：列已存在 / 索引已存在时跳过。

SET NAMES utf8mb4;

-- 1) 加列（可空，先补数据再加约束，避免存量数据插入失败）
SET @has_col = (SELECT COUNT(*) FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'channel_payable'
                  AND COLUMN_NAME = 'request_key');
SET @sql = IF(@has_col = 0,
    'ALTER TABLE channel_payable ADD COLUMN request_key varchar(100) NULL COMMENT ''登记幂等键'' AFTER remark',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 2) 存量行补值：没有键的老数据按 id 生成，保证唯一
UPDATE channel_payable
SET request_key = CONCAT('legacy-payable-', id)
WHERE request_key IS NULL OR request_key = '';

-- 3) 改为 NOT NULL（NULL 不参与唯一约束，否则重复提交仍然挡不住）
--    已为 NOT NULL 时跳过 MODIFY（全表 DDL 不必每次重跑都做）。
SET @needs_nn = (SELECT COUNT(*) FROM information_schema.COLUMNS
                 WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'channel_payable'
                   AND COLUMN_NAME = 'request_key' AND IS_NULLABLE = 'YES');
SET @sql = IF(@needs_nn = 0, 'SELECT 1',
    'ALTER TABLE channel_payable MODIFY COLUMN request_key varchar(100) NOT NULL COMMENT ''登记幂等键''');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 4) 唯一键（可重复执行）
SET @has_idx = (SELECT COUNT(*) FROM information_schema.STATISTICS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'channel_payable'
                  AND INDEX_NAME = 'uk_payable_request');
SET @sql = IF(@has_idx = 0,
    'ALTER TABLE channel_payable ADD UNIQUE KEY uk_payable_request (tenant_id, request_key)',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- ============================================================
-- 5) 索引补强（B-27），与 backend/sql/mysql/channel-business-index.sql 同为「元数据判断 + 动态 DDL」
-- ============================================================
DROP PROCEDURE IF EXISTS channel_add_index_batchf;
DELIMITER $$
CREATE PROCEDURE channel_add_index_batchf(IN table_name_arg varchar(64), IN index_name_arg varchar(64), IN columns_arg varchar(255))
BEGIN
  IF EXISTS (SELECT 1 FROM information_schema.tables
             WHERE table_schema = DATABASE() AND table_name = table_name_arg)
     AND NOT EXISTS (SELECT 1 FROM information_schema.statistics
                     WHERE table_schema = DATABASE() AND table_name = table_name_arg AND index_name = index_name_arg) THEN
    SET @channel_ddl = CONCAT('CREATE INDEX `', index_name_arg, '` ON `', table_name_arg, '` (', columns_arg, ')');
    PREPARE channel_stmt FROM @channel_ddl;
    EXECUTE channel_stmt;
    DEALLOCATE PREPARE channel_stmt;
  END IF;
END$$
DELIMITER ;

-- 催收记录按商机追溯（收款详情/商机时间线）
CALL channel_add_index_batchf('channel_receivable_collection', 'idx_receivable_collection_opp', 'tenant_id, opportunity_id');
-- 平账扣减审批流按状态扫描
CALL channel_add_index_batchf('channel_receivable_deduction', 'idx_deduction_status', 'tenant_id, status, deleted');
-- 红冲发票反查原蓝票
CALL channel_add_index_batchf('channel_invoice', 'idx_invoice_red_of', 'red_of_invoice_id');

DROP PROCEDURE IF EXISTS channel_add_index_batchf;

-- ============================================================
-- 6) 财务指令「同一应收期次只能有一条待办」唯一约束（B-27）
-- ============================================================
-- 先清理存量重复，再加约束（否则 ADD UNIQUE 会失败）：
--   同一 (tenant_id, receivable_plan_id) 下 status='pending' 且未删除的多行，保留 id 最小的一条，
--   其余按「取消」处理：status 改为 cancelled，handled_time 记为清理时间，reply_note 追加清理说明（保留原回执供追溯）。
--   这是保守处理——不改金额、不删行；财务若确认仍需办理，可重新发起一条待办。
-- 约束形态：软删除模型下直接对 (tenant_id, receivable_plan_id) 建唯一键会把「历史已完成 + 新待办」也挡住
-- （同一期次先后多次开票/查账是合法的）。因此增加生成列 pending_guard：
--   status='pending' 且未删除时为 receivable_plan_id，否则为 NULL；
-- 唯一键建在 (tenant_id, receivable_plan_id, pending_guard)，NULL 不参与唯一，待办之外的记录不受限。
SET @has_col = (SELECT COUNT(*) FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'channel_finance_instruction'
                  AND COLUMN_NAME = 'pending_guard');
SET @sql = IF(@has_col = 0,
    'ALTER TABLE channel_finance_instruction ADD COLUMN pending_guard bigint GENERATED ALWAYS AS (IF(status = ''pending'' AND deleted = b''0'', receivable_plan_id, NULL)) VIRTUAL COMMENT ''待办唯一约束辅助列：pending 时等于应收期次，供唯一键使用'' AFTER receivable_plan_id',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 可重复执行：清理后不再有重复；约束已存在则跳过。
UPDATE channel_finance_instruction d
JOIN (
  SELECT tenant_id, receivable_plan_id, MIN(id) keep_id
  FROM channel_finance_instruction
  WHERE receivable_plan_id IS NOT NULL AND status = 'pending' AND deleted = b'0'
  GROUP BY tenant_id, receivable_plan_id
  HAVING COUNT(*) > 1
) dup ON dup.tenant_id = d.tenant_id AND dup.receivable_plan_id = d.receivable_plan_id
SET d.status = 'cancelled',
    d.handled_time = COALESCE(d.handled_time, NOW()),
    d.reply_note = CONCAT_WS(' ', NULLIF(d.reply_note, ''),
      CONCAT('[系统清理] 同一应收期次存在多条待办指令，保留 id=', dup.keep_id, '，本行已取消')),
    d.updater = 'system'
WHERE d.deleted = b'0' AND d.status = 'pending' AND d.id <> dup.keep_id;

SET @has_idx = (SELECT COUNT(*) FROM information_schema.STATISTICS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'channel_finance_instruction'
                  AND INDEX_NAME = 'uk_finance_instruction_pending_plan');
SET @sql = IF(@has_idx = 0,
    'ALTER TABLE channel_finance_instruction ADD UNIQUE KEY uk_finance_instruction_pending_plan (tenant_id, receivable_plan_id, pending_guard)',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
