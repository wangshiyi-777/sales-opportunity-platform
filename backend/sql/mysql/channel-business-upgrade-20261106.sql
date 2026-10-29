-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-11-06）
--   1. 导入批次记录「Excel 侧的合计数」，用于迁移对账（Excel 合计 vs 系统合计）
--   2. 登记每周日凌晨导出全量 Excel 的定时任务
--
-- 前置：先执行 quartz.sql 创建 QRTZ_* 表（Quartz JDBC JobStore 依赖）。
-- 说明：定时任务只登记 infra_job；启动后需调用「系统管理 → 定时任务 → 同步」，
--       或执行 POST /admin-api/infra/job/sync 让 Quartz 加载调度。
-- 幂等：可重复执行。
-- ============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 1. channel_import_batch 加 excel_totals：导入时把「Excel 侧合计」按渠道记下来，
--    迁移对账时拿它和系统当前合计比（差额为 0 才算迁移完成）。
--    MySQL 不支持 ADD COLUMN IF NOT EXISTS，用 information_schema 判断一下。
-- ---------------------------------------------------------------------------
SET @add_excel_totals = (
  SELECT IF(
    (SELECT COUNT(*) FROM information_schema.COLUMNS
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'channel_import_batch'
        AND COLUMN_NAME = 'excel_totals') = 0,
    'ALTER TABLE channel_import_batch ADD COLUMN excel_totals json NULL COMMENT ''导入时 Excel 侧合计（按渠道：合同额/已收/还欠）''',
    'SELECT 1'
  )
);
PREPARE stmt_excel_totals FROM @add_excel_totals;
EXECUTE stmt_excel_totals;
DEALLOCATE PREPARE stmt_excel_totals;

-- ---------------------------------------------------------------------------
-- 2. 每周日凌晨 0:05 导出一份全量 Excel（项目 / 合同 / 应收 / 到账 / 开票 / 渠道欠款与还款）
--    服务器保留最近 8 份，可在「设置与其他 → 导入与备份」里下载或手动导一份。
-- ---------------------------------------------------------------------------
INSERT INTO infra_job (name, status, handler_name, handler_param, cron_expression,
                       retry_count, retry_interval, monitor_timeout, creator, updater)
SELECT '渠道全量 Excel 备份 Job', 1, 'channelExcelBackupJob', NULL, '0 5 0 ? * SUN', 0, 0, 0, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM infra_job WHERE handler_name = 'channelExcelBackupJob' AND deleted = b'0');

-- ---------------------------------------------------------------------------
-- 3. 设置与其他：加「导入与备份」、把「分享链接」从工具箱收进来、「零散页面」改名「税率口径」
--    顺序按方案：导入与备份 / AI / 提醒规则 / 税率口径 / 数据自检 / 分享链接 / 系统日志
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
                         status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
VALUES
  (6997, '导入与备份', '', 2, 1, 6994, 'import-backup', 'ep:folder-opened', 'channel/importbackup/index', 'ChannelImportBackup',
   0, b'1', b'1', b'1', '1', NOW(), '1', NOW(), b'0')
ON DUPLICATE KEY UPDATE
  name = VALUES(name), parent_id = VALUES(parent_id), path = VALUES(path), icon = VALUES(icon),
  component = VALUES(component), component_name = VALUES(component_name),
  sort = VALUES(sort), type = VALUES(type), status = 0, visible = b'1', deleted = b'0';

-- 分享链接：原来在「工具箱」里，按方案收进设置
UPDATE system_menu
SET parent_id = 6994, name = '分享链接', path = 'share-link', icon = 'ep:link',
    component = 'channel/sharelink/index', component_name = 'ChannelShareLinkSetting', type = 2, visible = b'1'
WHERE id = 6912;

-- 零散页面 → 税率口径（只留税率；约定价确认函按方案去「项目页 › 谈」）
UPDATE system_menu
SET name = '税率口径', path = 'tax-rate', icon = 'ep:coin',
    component = 'channel/tax/index', component_name = 'ChannelTaxSetting', type = 2, visible = b'1'
WHERE id = 6950;

UPDATE system_menu SET sort = 1 WHERE id = 6997;
UPDATE system_menu SET sort = 2 WHERE id = 6971;
UPDATE system_menu SET sort = 3 WHERE id = 6828;
UPDATE system_menu SET sort = 4 WHERE id = 6950;
UPDATE system_menu SET sort = 5 WHERE id = 6958;
UPDATE system_menu SET sort = 6 WHERE id = 6912;
UPDATE system_menu SET sort = 7 WHERE id = 6752;
