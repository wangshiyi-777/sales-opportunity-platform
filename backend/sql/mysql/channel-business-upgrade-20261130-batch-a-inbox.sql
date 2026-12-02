-- 二期第一批（Batch A）：随手丢收件箱、商机拿单作战卡、财务开票/查账指令池。
-- 依据 docs/product/二期智能收件箱与交付效能管控方案.md §3。
-- 可重复执行；未涉及的表（交付修改池 / 成员贡献 / 个人成本）在 Batch B、C 单独出脚本。
SET NAMES utf8mb4;

-- 通用的幂等加列过程（MySQL 8 没有 ADD COLUMN IF NOT EXISTS）
DROP PROCEDURE IF EXISTS channel_add_column_batcha;
DELIMITER $$
CREATE PROCEDURE channel_add_column_batcha(IN table_name_arg varchar(64), IN column_name_arg varchar(64), IN column_definition varchar(255))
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
-- 1) 商机「拿单作战卡」字段（§2.2）
-- ============================================================
CALL channel_add_column_batcha('channel_opportunity', 'win_probability', 'int NULL COMMENT ''赢单把握度，20/50/80/95；赢单 100、丢单 0''');
CALL channel_add_column_batcha('channel_opportunity', 'blocker_tags', 'json NULL COMMENT ''当前卡点标签数组''');
CALL channel_add_column_batcha('channel_opportunity', 'decision_maker', 'varchar(100) NULL COMMENT ''关键决策人，一句话''');
CALL channel_add_column_batcha('channel_opportunity', 'competitor_info', 'varchar(300) NULL COMMENT ''竞争对手，一句话''');
CALL channel_add_column_batcha('channel_opportunity', 'lost_reason_code', 'varchar(32) NULL COMMENT ''丢单主因分类：price/relationship/budget/feature/schedule/other''');
CALL channel_add_column_batcha('channel_opportunity', 'win_probability_changed_time', 'datetime NULL COMMENT ''把握度最近变动时间，用于「本周下调」红灯''');
DROP PROCEDURE channel_add_column_batcha;

-- ============================================================
-- 2) 随手丢与机器人收件箱（§2.1）
-- ============================================================
CREATE TABLE IF NOT EXISTS `channel_inbox_item`
(
    `id`                      bigint        NOT NULL AUTO_INCREMENT COMMENT '编号',
    `source_channel`          varchar(24)   NOT NULL DEFAULT 'web' COMMENT '来源：web/mobile/wecom/dingtalk/feishu',
    `submitter_user_id`       bigint        NOT NULL COMMENT '投递人',
    `raw_text`                text          NULL COMMENT '粘贴或识别出的原文',
    `file_ids`                json          NULL COMMENT '原始附件编号数组',
    `matched_opportunity_id`  bigint        NULL COMMENT 'AI 认领的商机',
    `matched_project_id`      bigint        NULL COMMENT 'AI 认领的项目',
    `ai_confidence`           decimal(5, 2) NULL COMMENT '认领置信度 0-100',
    `parsed_payload`          json          NULL COMMENT 'AI 拆解出的候选卡片数组',
    `adopted_summary`         json          NULL COMMENT '实际入库的内容摘要',
    `status`                  varchar(24)   NOT NULL DEFAULT 'pending_confirm' COMMENT 'pending_confirm/adopted/ignored',
    `external_msg_id`         varchar(128)  NULL COMMENT '机器人消息幂等去重键',
    `creator`                 varchar(64)   DEFAULT '' COMMENT '创建者',
    `create_time`             datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater`                 varchar(64)   DEFAULT '' COMMENT '更新者',
    `update_time`             datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`                 bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `tenant_id`               bigint        NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_inbox_external_msg` (`tenant_id`, `external_msg_id`),
    KEY `idx_inbox_submitter` (`tenant_id`, `deleted`, `submitter_user_id`, `status`),
    KEY `idx_inbox_opportunity` (`tenant_id`, `deleted`, `matched_opportunity_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='随手丢与机器人入站收件箱';

-- ============================================================
-- 3) 财务「待开票 / 待查账」极简指令（§2.5）
-- ============================================================
CREATE TABLE IF NOT EXISTS `channel_finance_instruction`
(
    `id`                  bigint        NOT NULL AUTO_INCREMENT COMMENT '编号',
    `instruction_type`    varchar(24)   NOT NULL COMMENT 'issue_invoice 通知开票 / check_receipt 请查到账',
    `opportunity_id`      bigint        NOT NULL COMMENT '商机编号',
    `contract_id`         bigint        NOT NULL COMMENT '合同编号',
    `receivable_plan_id`  bigint        NULL COMMENT '关联应收期次',
    `requester_user_id`   bigint        NOT NULL COMMENT '发起人（商务/PM/总控）',
    `requested_amount`    decimal(18, 2) NOT NULL COMMENT '申请开票金额 / 报称到账金额',
    `invoice_type`        varchar(16)   NULL COMMENT '票种',
    `tax_rate`            decimal(5, 2) NULL COMMENT '税率',
    `buyer_snapshot_json` json          NULL COMMENT '购方四要素快照（名称/税号/开户行/地址电话）',
    `requester_note`      varchar(500)  NULL COMMENT '发起说明',
    `requester_file_ids`  json          NULL COMMENT '发起方附件（客户回单截图等）',
    `status`              varchar(24)   NOT NULL DEFAULT 'pending' COMMENT 'pending/completed/not_arrived/rejected',
    `result_invoice_id`   bigint        NULL COMMENT '财务开出的发票编号',
    `result_receipt_id`   bigint        NULL COMMENT '财务确认的到账编号',
    `reply_file_ids`      json          NULL COMMENT '回传附件（电子发票 PDF）',
    `reply_note`          varchar(500)  NULL COMMENT '回执说明（如「未见入账」）',
    `handled_by`          bigint        NULL COMMENT '处理人（财务）',
    `handled_time`        datetime      NULL COMMENT '处理时间',
    `request_key`         varchar(100)  NULL COMMENT '幂等键',
    `creator`             varchar(64)   DEFAULT '' COMMENT '创建者',
    `create_time`         datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater`             varchar(64)   DEFAULT '' COMMENT '更新者',
    `update_time`         datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`             bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `tenant_id`           bigint        NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_finance_instruction_req` (`tenant_id`, `request_key`),
    KEY `idx_finance_instruction_pool` (`tenant_id`, `deleted`, `instruction_type`, `status`),
    KEY `idx_finance_instruction_opp` (`tenant_id`, `deleted`, `opportunity_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='财务开票与查账指令池';

-- ============================================================
-- 4) 二期新增权限码（system_menu type=3 按钮）
-- ============================================================
SET @channel_root_menu_id_batcha = (SELECT id FROM system_menu WHERE path = '/channel' AND deleted = b'0' ORDER BY id LIMIT 1);

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, creator, updater)
SELECT seed.name, seed.permission, 3, seed.sort,
       COALESCE((SELECT id FROM system_menu WHERE component = 'channel/dashboard/index' AND deleted = b'0' ORDER BY id LIMIT 1),
                @channel_root_menu_id_batcha, 0),
       '', '', '', 0, 'system', 'system'
FROM (
  SELECT '发起开票与查账指令' name, 'channel:finance:instruction:create' permission, 91 sort UNION ALL
  SELECT '财务处理开票与查账指令', 'channel:finance:instruction:handle', 92 UNION ALL
  SELECT '随手丢收件箱查看', 'channel:inbox:query', 93 UNION ALL
  SELECT '随手丢投递', 'channel:inbox:create', 94 UNION ALL
  SELECT '随手丢采纳入库', 'channel:inbox:adopt', 95 UNION ALL
  SELECT '收件箱忽略', 'channel:inbox:ignore', 96
) seed
WHERE NOT EXISTS (SELECT 1 FROM system_menu m WHERE m.permission = seed.permission AND m.deleted = b'0');

-- 授权：开票/查账指令给总控、商务、PM、财务；收件箱给总控+商务+PM+研发+财务（全员可用）
-- 授权按岗位拆开：
--   发起指令 create：总控 / 商务 / PM（财务也可以自己发）
--   处理指令 handle：仅总控 / 财务（商务不能确认自己的到账与开票）
--   收件箱：全员可用
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT r.id, m.id, 'system', 'system', r.tenant_id
FROM system_role r
JOIN system_menu m ON m.deleted = b'0' AND m.permission IN (
  'channel:finance:instruction:create', 'channel:finance:instruction:handle',
  'channel:inbox:query', 'channel:inbox:create', 'channel:inbox:adopt', 'channel:inbox:ignore')
WHERE r.deleted = b'0' AND (
    (m.permission = 'channel:finance:instruction:handle'
      AND r.code IN ('channel_boss', 'channel_finance'))
    OR (m.permission = 'channel:finance:instruction:create'
      AND r.code IN ('channel_boss', 'channel_sales', 'channel_pm', 'channel_finance'))
    OR (m.permission IN ('channel:inbox:query', 'channel:inbox:create', 'channel:inbox:adopt', 'channel:inbox:ignore')
      AND r.code IN ('channel_boss', 'channel_sales', 'channel_pm', 'channel_dev', 'channel_finance'))
  )
  AND NOT EXISTS (SELECT 1 FROM system_role_menu rm
                  WHERE rm.role_id = r.id AND rm.menu_id = m.id AND rm.deleted = b'0');

-- 清理历史上误授的 handle（脚本可重跑）
DELETE rm FROM system_role_menu rm
JOIN system_role r ON r.id = rm.role_id AND r.deleted = b'0'
JOIN system_menu m ON m.id = rm.menu_id AND m.deleted = b'0'
WHERE m.permission = 'channel:finance:instruction:handle'
  AND r.code IN ('channel_sales', 'channel_pm', 'channel_dev');

-- 「待确认收件箱」页面菜单（挂在 /channel 根下）
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, component_name,
                         status, visible, creator, updater)
SELECT '待确认收件箱', '', 2, 3, @channel_root_menu_id_batcha, 'inbox', 'ep:tray-in', 'channel/inbox/index',
       'ChannelInboxList', 0, b'1', 'system', 'system'
WHERE @channel_root_menu_id_batcha IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM system_menu m
                  WHERE m.parent_id = @channel_root_menu_id_batcha AND m.path = 'inbox' AND m.deleted = b'0');

INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT r.id, m.id, 'system', 'system', r.tenant_id
FROM system_role r
JOIN system_menu m ON m.deleted = b'0' AND m.component = 'channel/inbox/index'
WHERE r.deleted = b'0' AND r.code IN ('channel_boss', 'channel_sales', 'channel_pm', 'channel_dev', 'channel_finance')
  AND NOT EXISTS (SELECT 1 FROM system_role_menu rm
                  WHERE rm.role_id = r.id AND rm.menu_id = m.id AND rm.deleted = b'0');

-- ============================================================
-- 5) 丢单主因字典
-- ============================================================
INSERT INTO system_dict_type(name, type, status, remark, creator, updater, deleted)
SELECT '渠道丢单主因', 'channel_lost_reason', 0, '商机丢单时必选的主因分类', 'system', 'system', b'0'
WHERE NOT EXISTS (SELECT 1 FROM system_dict_type WHERE type = 'channel_lost_reason' AND deleted = b'0');

INSERT INTO system_dict_data(sort, label, value, dict_type, status, color_type, creator, updater, deleted)
SELECT seed.sort, seed.label, seed.value, 'channel_lost_reason', 0, seed.color, 'system', 'system', b'0'
FROM (
  SELECT 1 sort, '价格偏高' label, 'price' value, 'danger' color UNION ALL
  SELECT 2, '客情与渠道关系', 'relationship', 'warning' UNION ALL
  SELECT 3, '客户预算或立项取消', 'budget', 'info' UNION ALL
  SELECT 4, '产品功能差距', 'feature', 'warning' UNION ALL
  SELECT 5, '交付周期不满足', 'schedule', 'info' UNION ALL
  SELECT 6, '其他', 'other', 'info'
) seed
WHERE NOT EXISTS (SELECT 1 FROM system_dict_data d
                  WHERE d.dict_type = 'channel_lost_reason' AND d.value = seed.value AND d.deleted = b'0');

-- ============================================================
-- 5) 卡点标签字典（可多选，也允许自定义短语）
-- ============================================================
INSERT INTO system_dict_type(name, type, status, remark, creator, updater, deleted)
SELECT '商机卡点标签', 'channel_blocker_tag', 0, '商机当前卡点，多选预设 + 自定义', 'system', 'system', b'0'
WHERE NOT EXISTS (SELECT 1 FROM system_dict_type WHERE type = 'channel_blocker_tag' AND deleted = b'0');

INSERT INTO system_dict_data(sort, label, value, dict_type, status, color_type, creator, updater, deleted)
SELECT seed.sort, seed.label, seed.value, 'channel_blocker_tag', 0, 'info', 'system', 'system', b'0'
FROM (
  SELECT 1 sort, '预算未批' label, 'budget_not_approved' value UNION ALL
  SELECT 2, '关键人未见', 'decision_maker_not_met' UNION ALL
  SELECT 3, '渠道比价压价', 'channel_price_pressure' UNION ALL
  SELECT 4, '竞品控标', 'competitor_bid_control' UNION ALL
  SELECT 5, '等上会', 'waiting_committee' UNION ALL
  SELECT 6, '合同法务审', 'contract_legal_review'
) seed
WHERE NOT EXISTS (SELECT 1 FROM system_dict_data d
                  WHERE d.dict_type = 'channel_blocker_tag' AND d.value = seed.value AND d.deleted = b'0');
