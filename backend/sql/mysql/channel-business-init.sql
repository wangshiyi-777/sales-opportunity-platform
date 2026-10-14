SET NAMES utf8mb4;
-- 租户编号：单租户部署（sales.tenant.enable=false，现有 local/server 配置）业务数据落在 tenant 0，这里必须为 0；
-- 开启多租户后，按目标租户分别执行并修改此值。
SET @channel_tenant_id = 0;

INSERT INTO channel_reminder_rule
  (code, name, kind, enabled, threshold_days, repeat_interval_days, notify_channels, creator, updater, tenant_id)
SELECT defaults.code, defaults.name, defaults.kind, b'1', defaults.threshold_days, 1,
       JSON_ARRAY('internal_task'), 'system', 'system', @channel_tenant_id
FROM (
  SELECT 'stale_opportunity' AS code, '商机停滞提醒' AS name, 'stale_opportunity' AS kind, 7 AS threshold_days
  UNION ALL SELECT 'solution_feedback', '方案反馈提醒', 'solution_feedback', 3
  UNION ALL SELECT 'quote_feedback', '报价反馈提醒', 'quote_feedback', 3
  UNION ALL SELECT 'own_contract_unsigned', '本方合同催签', 'own_contract_unsigned', 3
  UNION ALL SELECT 'overdue_receivable', '逾期回款提醒', 'overdue_receivable', 0
  UNION ALL SELECT 'unconfirmed_change', '变更确认提醒', 'unconfirmed_change', 3
) AS defaults
WHERE NOT EXISTS (
  SELECT 1 FROM channel_reminder_rule existing
  WHERE existing.tenant_id = @channel_tenant_id AND existing.code = defaults.code
);
