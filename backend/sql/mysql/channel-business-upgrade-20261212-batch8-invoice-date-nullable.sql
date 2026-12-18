-- ===================================================================================================
-- 第 8 批（数据 / 并发 / 导入导出）· R2-10：放宽开票「已开票必须有开票日」的约束
--
-- 现状：ck_invoice_issued 要求 status='issued' 时 issued_date 不能为空。但 R2-10 要求：
--   Excel / 财务指令导入时原表没记开票日的，开票日期留空、前端显示「原表未记录」，
--   不再用导入当天冒充（否则老账「距开票天」永远从导入日出算）。
--
-- 方案：把约束放宽成「已开票必须有发票号」（发票号仍有“原表未记录”占位），开票日期允许为空。
--   只替换这一条 CHECK，不动其它数据与约束；幂等可重跑（先删后加，用 information_schema 守卫）。
-- ===================================================================================================
SET NAMES utf8mb4;

-- 已经是「只要求发票号、不要求开票日」的新定义就跳过，避免每次部署都无谓地删了再加。
-- check_clause 里带 `invoice_no is not null` 但不带 `issued_date` 即视为已放宽（LOWER 后匹配，避免大小写差异）。
SET @already := (SELECT COUNT(*) FROM information_schema.check_constraints
  WHERE constraint_schema = DATABASE() AND constraint_name = 'ck_invoice_issued'
    AND LOWER(check_clause) LIKE '%invoice_no%is not null%' AND LOWER(check_clause) NOT LIKE '%issued_date%');

-- 不是新定义才动手：先删旧约束
SET @ddl := (SELECT IF(@already = 0 AND
  (SELECT COUNT(*) FROM information_schema.table_constraints
     WHERE table_schema = DATABASE() AND table_name = 'channel_invoice' AND constraint_name = 'ck_invoice_issued') > 0,
  'ALTER TABLE channel_invoice DROP CHECK ck_invoice_issued',
  'DO 0'));
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 不是新定义才动手：再加放宽后的约束（已开票只要求有发票号，开票日期可空）
SET @ddl := (SELECT IF(@already = 0 AND
  (SELECT COUNT(*) FROM information_schema.table_constraints
     WHERE table_schema = DATABASE() AND table_name = 'channel_invoice' AND constraint_name = 'ck_invoice_issued') = 0,
  'ALTER TABLE channel_invoice ADD CONSTRAINT ck_invoice_issued CHECK (status <> ''issued'' OR invoice_no IS NOT NULL)',
  'DO 0'));
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
