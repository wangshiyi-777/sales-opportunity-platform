-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-11-15）
--   里程碑与收款节点：
--     1. 里程碑复用 channel_acceptance：
--        - 加 sort_no（同项目内排序）、offset_days（相对签约日的累计天数）
--        - 状态 pending → not_started，新增 in_progress（进行中）
--     2. 新增里程碑模板表 channel_milestone_template，并写入默认一套
--     3. 应收触发依据 acceptance 合并进 milestone（「某个里程碑完成后 N 天」）
--     4. 新增两条提醒规则：里程碑快到期 / 里程碑超期
--
--   幂等，可重复执行。
--   租户：单租户部署业务数据落在 tenant 0（与 channel-business-init.sql 一致）。
-- ============================================================================
SET NAMES utf8mb4;
SET @channel_tenant_id = 0;

-- 1) channel_acceptance 加列（MySQL 8 没有 ADD COLUMN IF NOT EXISTS，用元数据判断）-----
SET @ddl = IF(
  (SELECT COUNT(*) FROM information_schema.columns
     WHERE table_schema = DATABASE() AND table_name = 'channel_acceptance' AND column_name = 'sort_no') = 0,
  'ALTER TABLE channel_acceptance ADD COLUMN sort_no int NOT NULL DEFAULT 0 COMMENT ''同项目内排序，越小越靠前'' AFTER kind',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF(
  (SELECT COUNT(*) FROM information_schema.columns
     WHERE table_schema = DATABASE() AND table_name = 'channel_acceptance' AND column_name = 'offset_days') = 0,
  'ALTER TABLE channel_acceptance ADD COLUMN offset_days int NULL COMMENT ''相对本方合同签订日的累计天数，用于按签约日排计划日期'' AFTER planned_date',
  'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 状态值：pending → not_started（in_progress 由「开始」写入）
UPDATE channel_acceptance SET status = 'not_started' WHERE status = 'pending';

-- 扩展状态 CHECK 约束，允许 not_started / in_progress（否则插入会被 ck_acceptance_status 拦住）
SET @ddl = (SELECT IF(COUNT(*) > 0,
    'ALTER TABLE channel_acceptance DROP CONSTRAINT ck_acceptance_status',
    'SELECT 1') FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'channel_acceptance' AND constraint_name = 'ck_acceptance_status');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_acceptance ADD CONSTRAINT ck_acceptance_status CHECK (status IN ('
    '''pending'', ''not_started'', ''in_progress'', ''passed'', ''failed''))',
    'SELECT 1') FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'channel_acceptance' AND constraint_name = 'ck_acceptance_status');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 「已完成/没通过」只要求确认人；未开始 / 进行中不要求。
-- 注意：不再要求 completed_time，Excel 导入补标只写确认人、不写完成时间，否则会被约束拒绝。
SET @ddl = (SELECT IF(COUNT(*) > 0,
    'ALTER TABLE channel_acceptance DROP CONSTRAINT ck_acceptance_result',
    'SELECT 1') FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'channel_acceptance' AND constraint_name = 'ck_acceptance_result');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_acceptance ADD CONSTRAINT ck_acceptance_result CHECK (status IN ('
    '''pending'', ''not_started'', ''in_progress'') OR confirmed_by IS NOT NULL)',
    'SELECT 1') FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'channel_acceptance' AND constraint_name = 'ck_acceptance_result');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2) 里程碑模板 ------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `channel_milestone_template`
(
    `id`          bigint       NOT NULL AUTO_INCREMENT COMMENT '编号',
    `name`        varchar(100) NOT NULL COMMENT '模板名称',
    `steps`       json         NOT NULL COMMENT '步骤数组：[{"name":"需求设计","days":5}]，最后一步为终验',
    `is_default`  bit(1)       NOT NULL DEFAULT b'0' COMMENT '是否默认模板',
    `remark`      varchar(500) NULL COMMENT '说明',
    `creator`     varchar(64)  DEFAULT '' COMMENT '创建者',
    `create_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater`     varchar(64)  DEFAULT '' COMMENT '更新者',
    `update_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     bit(1)       NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `tenant_id`   bigint       NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`),
    KEY `idx_milestone_template_default` (`tenant_id`, `deleted`, `is_default`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='里程碑模板';

INSERT INTO channel_milestone_template (name, steps, is_default, remark, creator, updater, tenant_id)
SELECT '标准交付',
       JSON_ARRAY(JSON_OBJECT('name', '需求设计', 'days', 5),
                  JSON_OBJECT('name', '开发', 'days', 15),
                  JSON_OBJECT('name', '测试', 'days', 5),
                  JSON_OBJECT('name', '试运行', 'days', 10),
                  JSON_OBJECT('name', '终验', 'days', NULL)),
       b'1', '默认模板：需求设计 → 开发 → 测试 → 试运行 → 终验', 'system', 'system', @channel_tenant_id
WHERE NOT EXISTS (SELECT 1 FROM channel_milestone_template WHERE tenant_id = @channel_tenant_id AND deleted = 0);

-- 3) 应收触发依据：acceptance 合并进 milestone ------------------------------------
UPDATE channel_receivable_plan SET trigger_type = 'milestone' WHERE trigger_type = 'acceptance';
DELETE FROM system_dict_data WHERE dict_type = 'channel_receivable_plan_trigger_type' AND value = 'acceptance';

-- 4) 验收状态字典：pending → 未开始 / 进行中 ---------------------------------------
UPDATE system_dict_type SET name = '项目验收记录-状态：not_started、in_progress、passed、failed'
WHERE type = 'channel_acceptance_status';
DELETE FROM system_dict_data WHERE dict_type = 'channel_acceptance_status' AND value = 'pending';
INSERT INTO system_dict_data (sort, label, value, dict_type, status, color_type, creator, updater)
SELECT 1, '未开始', 'not_started', 'channel_acceptance_status', 0, 'info', 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM system_dict_data WHERE dict_type = 'channel_acceptance_status' AND value = 'not_started');
INSERT INTO system_dict_data (sort, label, value, dict_type, status, color_type, creator, updater)
SELECT 2, '进行中', 'in_progress', 'channel_acceptance_status', 0, 'primary', 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM system_dict_data WHERE dict_type = 'channel_acceptance_status' AND value = 'in_progress');

-- 5) 提醒规则：里程碑快到期 / 里程碑超期 ------------------------------------------
INSERT INTO system_dict_data (sort, label, value, dict_type, status, color_type, creator, updater)
SELECT 20, '里程碑快到期', 'milestone_due', 'channel_reminder_rule_kind', 0, '', 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM system_dict_data WHERE dict_type = 'channel_reminder_rule_kind' AND value = 'milestone_due');
INSERT INTO system_dict_data (sort, label, value, dict_type, status, color_type, creator, updater)
SELECT 21, '里程碑超期', 'milestone_overdue', 'channel_reminder_rule_kind', 0, '', 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM system_dict_data WHERE dict_type = 'channel_reminder_rule_kind' AND value = 'milestone_overdue');

-- 扩展提醒规则类型的 CHECK 约束，允许两条新规则（否则 INSERT 会被 ck_reminder_kind 拦住）
SET @ddl = (SELECT IF(COUNT(*) > 0,
    'ALTER TABLE channel_reminder_rule DROP CONSTRAINT ck_reminder_kind',
    'SELECT 1') FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'channel_reminder_rule' AND constraint_name = 'ck_reminder_kind');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE channel_reminder_rule ADD CONSTRAINT ck_reminder_kind CHECK (kind IN ('
    '''stale_opportunity'', ''solution_feedback'', ''quote_feedback'', ''own_contract_unsigned'', '
    '''overdue_receivable'', ''unconfirmed_change'', ''signed_not_invoiced'', ''invoiced_not_received'', ''annual_fee'', '
    '''debt_promise_due'', ''debt_limitation'', ''payable_due'', ''accepted_not_invoiced'', ''dev_stale'', ''review_blocker'', '
    '''milestone_due'', ''milestone_overdue''))',
    'SELECT 1') FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'channel_reminder_rule' AND constraint_name = 'ck_reminder_kind');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

INSERT INTO channel_reminder_rule
  (code, name, kind, enabled, threshold_days, repeat_interval_days, notify_channels, remark, creator, updater, tenant_id)
SELECT 'milestone_due', '里程碑快到期', 'milestone_due', b'1', 3, 1, JSON_ARRAY('internal_task'),
       '计划日期前 N 天还没完成', 'system', 'system', @channel_tenant_id
WHERE NOT EXISTS (SELECT 1 FROM channel_reminder_rule WHERE tenant_id = @channel_tenant_id AND code = 'milestone_due');

INSERT INTO channel_reminder_rule
  (code, name, kind, enabled, threshold_days, repeat_interval_days, notify_channels, remark, creator, updater, tenant_id)
SELECT 'milestone_overdue', '里程碑超期', 'milestone_overdue', b'1', 0, 3, JSON_ARRAY('internal_task'),
       '过了计划日期还没完成，当天起每 3 天再提', 'system', 'system', @channel_tenant_id
WHERE NOT EXISTS (SELECT 1 FROM channel_reminder_rule WHERE tenant_id = @channel_tenant_id AND code = 'milestone_overdue');

-- 回滚（按需执行）：
--   DELETE FROM channel_reminder_rule WHERE code IN ('milestone_due','milestone_overdue');
--   DELETE FROM system_dict_data WHERE dict_type='channel_reminder_rule_kind' AND value IN ('milestone_due','milestone_overdue');
--   UPDATE channel_receivable_plan SET trigger_type='acceptance' WHERE trigger_type='milestone';
--   UPDATE channel_acceptance SET status='pending' WHERE status='not_started';
--   DROP TABLE IF EXISTS channel_milestone_template;
--   ALTER TABLE channel_acceptance DROP COLUMN sort_no, DROP COLUMN offset_days;
