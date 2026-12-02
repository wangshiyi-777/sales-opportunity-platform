-- 二期第二批（Batch B）：开发与实施「交付修改 / 任务池」+ 范围门禁 + 里程碑交期预警。
-- 依据 docs/product/二期智能收件箱与交付效能管控方案.md §2.3、§3.1(2)、§3.2。
-- 可重复执行。
SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS channel_add_column_batchb;
DELIMITER $$
CREATE PROCEDURE channel_add_column_batchb(IN table_name_arg varchar(64), IN column_name_arg varchar(64), IN column_definition varchar(255))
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

-- ============================================================
-- 1) 项目：微调警戒阈值 + 战略赠送人天
-- ============================================================
CALL channel_add_column_batchb('channel_project', 'free_tweak_ratio_limit', 'decimal(5,2) NOT NULL DEFAULT 15.00 COMMENT ''微调人天占预算的警戒线（%）''');
CALL channel_add_column_batchb('channel_project', 'gifted_man_days', 'decimal(10,2) NOT NULL DEFAULT 0.00 COMMENT ''战略免费赠送客户的人天（单独记账，不算超支）''');
DROP PROCEDURE channel_add_column_batchb;

-- ============================================================
-- 2) 交付修改 / 任务池
-- ============================================================
CREATE TABLE IF NOT EXISTS `channel_delivery_item`
(
    `id`                  bigint        NOT NULL AUTO_INCREMENT COMMENT '编号',
    `project_id`          bigint        NOT NULL COMMENT '项目编号',
    `opportunity_id`      bigint        NULL COMMENT '商机编号（行级权限用）',
    `milestone_id`        bigint        NULL COMMENT '挂钩的目标里程碑（交期预警用）',
    `source_inbox_id`     bigint        NULL COMMENT '来自哪条随手丢收件',
    `code`                varchar(32)   NULL COMMENT '事项编码',
    `title`               varchar(300)  NOT NULL COMMENT '标题',
    `description`         text          NULL COMMENT '问题描述 / 详细说明',
    `file_ids`            json          NULL COMMENT '附件',
    `item_kind`           varchar(24)   NOT NULL DEFAULT 'bug' COMMENT 'impl_task/bug/minor_tweak/new_feature',
    `scope_gate_status`   varchar(24)   NOT NULL DEFAULT 'not_required' COMMENT 'not_required/pending_decision/to_formal_change/approved_free_gift',
    `linked_change_id`    bigint        NULL COMMENT '出口 A：关联的正式变更单',
    `gate_decided_by`     bigint        NULL COMMENT '范围拍板人',
    `gate_decided_time`   datetime      NULL COMMENT '范围拍板时间',
    `assignee_user_id`    bigint        NULL COMMENT '处理人',
    `verifier_user_id`    bigint        NULL COMMENT '验证人',
    `estimated_man_days`  decimal(8, 2) NOT NULL DEFAULT 0.50 COMMENT '预估人天',
    `actual_man_days`     decimal(8, 2) NULL COMMENT '实际人天（关单时确认）',
    `due_date`            date          NULL COMMENT '期望完成日',
    `status`              varchar(24)   NOT NULL DEFAULT 'todo' COMMENT 'todo/doing/to_verify/closed',
    `closed_time`         datetime      NULL COMMENT '关闭时间',
    `lock_version`        int           NOT NULL DEFAULT 0 COMMENT '并发版本',
    `creator`             varchar(64)   DEFAULT '' COMMENT '创建者',
    `create_time`         datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater`             varchar(64)   DEFAULT '' COMMENT '更新者',
    `update_time`         datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`             bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `tenant_id`           bigint        NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`),
    KEY `idx_delivery_item_project` (`tenant_id`, `deleted`, `project_id`, `status`),
    KEY `idx_delivery_item_assignee` (`tenant_id`, `deleted`, `assignee_user_id`, `status`),
    KEY `idx_delivery_item_opp` (`tenant_id`, `deleted`, `opportunity_id`),
    KEY `idx_delivery_item_milestone` (`tenant_id`, `deleted`, `milestone_id`, `status`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='开发与实施交付修改 / 任务池';

-- ============================================================
-- 3) 字典：事项类型、范围门禁状态、出口
-- ============================================================
INSERT INTO system_dict_type(name, type, status, remark, creator, updater, deleted)
SELECT '交付事项类型', 'channel_delivery_item_kind', 0, '实施任务/缺陷/微调/新增功能', 'system', 'system', b'0'
WHERE NOT EXISTS (SELECT 1 FROM system_dict_type WHERE type = 'channel_delivery_item_kind' AND deleted = b'0');

INSERT INTO system_dict_data(sort, label, value, dict_type, status, color_type, creator, updater, deleted)
SELECT seed.sort, seed.label, seed.value, 'channel_delivery_item_kind', 0, seed.color, 'system', 'system', b'0'
FROM (
  SELECT 1 sort, '实施任务' label, 'impl_task' value, 'info' color UNION ALL
  SELECT 2, '缺陷修复', 'bug', 'danger' UNION ALL
  SELECT 3, '沟通微调', 'minor_tweak', 'warning' UNION ALL
  SELECT 4, '新增功能', 'new_feature', 'primary'
) seed
WHERE NOT EXISTS (SELECT 1 FROM system_dict_data d
                  WHERE d.dict_type = 'channel_delivery_item_kind' AND d.value = seed.value AND d.deleted = b'0');

-- ============================================================
-- 4) 权限码
-- ============================================================
SET @channel_root_menu_id_batchb = (SELECT id FROM system_menu WHERE path = '/channel' AND deleted = b'0' ORDER BY id LIMIT 1);

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, creator, updater)
SELECT seed.name, seed.permission, 3, seed.sort,
       COALESCE((SELECT id FROM system_menu WHERE component = 'channel/dashboard/index' AND deleted = b'0' ORDER BY id LIMIT 1),
                @channel_root_menu_id_batchb, 0),
       '', '', '', 0, 'system', 'system'
FROM (
  SELECT '查看交付修改池' name, 'channel:delivery-item:query' permission, 97 sort UNION ALL
  SELECT '登记交付事项', 'channel:delivery-item:create', 98 UNION ALL
  SELECT '派单与流转', 'channel:delivery-item:update', 99 UNION ALL
  SELECT '范围拍板（赠送/转变更）', 'channel:delivery-item:gate', 100
) seed
WHERE NOT EXISTS (SELECT 1 FROM system_menu m WHERE m.permission = seed.permission AND m.deleted = b'0');

INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT r.id, m.id, 'system', 'system', r.tenant_id
FROM system_role r
JOIN system_menu m ON m.deleted = b'0' AND m.permission IN (
  'channel:delivery-item:query', 'channel:delivery-item:create',
  'channel:delivery-item:update', 'channel:delivery-item:gate')
WHERE r.deleted = b'0' AND r.code IN ('channel_boss', 'channel_sales', 'channel_pm', 'channel_dev', 'channel_finance')
  AND (
    -- 查看权：全员
    m.permission = 'channel:delivery-item:query'
    -- 登记：总控、商务、PM；流转还要加上研发/实施（被指派人点「开始处理/提测」）
    OR (m.permission = 'channel:delivery-item:create'
        AND r.code IN ('channel_boss', 'channel_sales', 'channel_pm'))
    OR (m.permission = 'channel:delivery-item:update'
        AND r.code IN ('channel_boss', 'channel_sales', 'channel_pm', 'channel_dev'))
    -- 范围拍板：总控、商务
    OR (m.permission = 'channel:delivery-item:gate' AND r.code IN ('channel_boss', 'channel_sales'))
  )
  AND NOT EXISTS (SELECT 1 FROM system_role_menu rm
                  WHERE rm.role_id = r.id AND rm.menu_id = m.id AND rm.deleted = b'0');
