-- F-31：老板周报补「本周新签本方合同金额」字段（按签约日归周），移动端「本周签约」不再拿累计合同额冒充。
-- 历史快照没有这个值，允许 NULL（前端显示「—」），读时若为 NULL 会按签约日重算回填。
-- 幂等：可重复执行。MySQL 8 不支持 ADD COLUMN IF NOT EXISTS，用 information_schema 判断后动态执行。
SET @col_exists := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'channel_kpi_snapshot' AND COLUMN_NAME = 'week_sign_amount'
);
SET @ddl := IF(@col_exists = 0,
  'ALTER TABLE channel_kpi_snapshot ADD COLUMN week_sign_amount decimal(18,2) NULL DEFAULT NULL COMMENT ''本周新签本方合同金额（按签约日归周）；历史快照为 NULL''',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
-- 若之前已用 NOT NULL DEFAULT 0 建过列，把列改成可空，避免「未来」新建快照默认写 0 被当成真实值。
-- 注意：MODIFY 只改列定义，不会把「已经写进库里的历史 0」改回 NULL——那些 0 保持原样，
-- 由 ChannelKpiSnapshotService 读取时对 NULL 回填；已经落成 0 的老行若需纠偏，请人工核对后单独处理，
-- 不要在这里用 UPDATE 批量置 NULL（会把真实为 0 的周也误伤）。
ALTER TABLE channel_kpi_snapshot MODIFY COLUMN week_sign_amount decimal(18,2) NULL DEFAULT NULL COMMENT '本周新签本方合同金额（按签约日归周）；新建快照默认 NULL，历史 0 不会被本语句改回 NULL';
