-- 二期第三批（Batch C）：个人贡献度与差异化人工核算 + IM 机器人 Webhook 预留。
-- 依据 docs/product/二期智能收件箱与交付效能管控方案.md §2.4、§3.1(3)(4)。
-- 可重复执行。
SET NAMES utf8mb4;

-- ============================================================
-- 1) 员工内部日成本档位（仅总控 channel:finance:secret 可见可改）
-- ============================================================
CREATE TABLE IF NOT EXISTS `channel_member_cost_profile`
(
    `id`          bigint         NOT NULL AUTO_INCREMENT COMMENT '编号',
    `user_id`     bigint         NOT NULL COMMENT '员工编号',
    `role_type`   varchar(24)    NOT NULL DEFAULT 'dev' COMMENT 'dev 研发 / pm 项目经理 / impl 实施',
    `daily_cost`  decimal(18, 2) NOT NULL COMMENT '真实日成本（元/人天）',
    `remark`      varchar(255)   NULL COMMENT '备注',
    `creator`     varchar(64)    DEFAULT '' COMMENT '创建者',
    `create_time` datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater`     varchar(64)    DEFAULT '' COMMENT '更新者',
    `update_time` datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     bit(1)         NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `tenant_id`   bigint         NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_member_cost_user` (`tenant_id`, `user_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='员工内部日成本档位（仅总控可见）';

-- ============================================================
-- 2) 项目成员贡献与人工决算
-- ============================================================
CREATE TABLE IF NOT EXISTS `channel_project_member_share`
(
    `id`                    bigint         NOT NULL AUTO_INCREMENT COMMENT '编号',
    `project_id`            bigint         NOT NULL COMMENT '项目编号',
    `user_id`               bigint         NOT NULL COMMENT '成员编号',
    `member_role`           varchar(24)    NULL COMMENT 'dev / pm / impl',
    `codeup_active_days`    int            NOT NULL DEFAULT 0 COMMENT 'Codeup 去重活跃提交天数',
    `auto_dev_man_days`     decimal(10, 2) NOT NULL DEFAULT 0.00 COMMENT 'Codeup 折算编码人天',
    `closed_item_count`     int            NOT NULL DEFAULT 0 COMMENT '关闭的交付事项数',
    `closed_bug_count`      int            NOT NULL DEFAULT 0 COMMENT '其中缺陷数',
    `impl_task_man_days`    decimal(10, 2) NOT NULL DEFAULT 0.00 COMMENT '实施/验证类事项确认人天',
    `settled_man_days`      decimal(10, 2) NULL COMMENT '核定投入人天（结项前可微调）',
    `contribution_percent`  decimal(6, 2)  NULL COMMENT '贡献占比 %',
    `daily_cost_snapshot`   decimal(18, 2) NULL COMMENT '结项时的个人日成本快照',
    `settled_labor_cost`    decimal(18, 2) NULL COMMENT '个人人工成本（元）',
    `frozen`                bit(1)         NOT NULL DEFAULT b'0' COMMENT '结项冻结',
    `creator`               varchar(64)    DEFAULT '' COMMENT '创建者',
    `create_time`           datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater`               varchar(64)    DEFAULT '' COMMENT '更新者',
    `update_time`           datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`               bit(1)         NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `tenant_id`             bigint         NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_proj_member_share` (`tenant_id`, `project_id`, `user_id`),
    KEY `idx_proj_member_share_user` (`tenant_id`, `deleted`, `user_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='项目成员贡献与人工决算';

-- ============================================================
-- 3) 权限码
-- ============================================================
SET @channel_root_menu_id_batchc = (SELECT id FROM system_menu WHERE path = '/channel' AND deleted = b'0' ORDER BY id LIMIT 1);

INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, status, creator, updater)
SELECT seed.name, seed.permission, 3, seed.sort,
       COALESCE((SELECT id FROM system_menu WHERE component = 'channel/dashboard/index' AND deleted = b'0' ORDER BY id LIMIT 1),
                @channel_root_menu_id_batchc, 0),
       '', '', '', 0, 'system', 'system'
FROM (
  SELECT '查看项目成员贡献' name, 'channel:member-share:query' permission, 101 sort UNION ALL
  SELECT '核定与结项冻结贡献', 'channel:member-share:settle', 102 UNION ALL
  SELECT '员工日成本档位', 'channel:member-cost:manage', 103
) seed
WHERE NOT EXISTS (SELECT 1 FROM system_menu m WHERE m.permission = seed.permission AND m.deleted = b'0');

-- 查看：总控 + PM；核定：总控 + PM；日成本：仅总控
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT r.id, m.id, 'system', 'system', r.tenant_id
FROM system_role r
JOIN system_menu m ON m.deleted = b'0' AND m.permission IN (
  'channel:member-share:query', 'channel:member-share:settle', 'channel:member-cost:manage')
WHERE r.deleted = b'0'
  AND (
    -- 查看：总控 / PM / 研发 / 实施（研发只看到自己那一行，服务端裁剪）
    (m.permission = 'channel:member-share:query'
      AND r.code IN ('channel_boss', 'channel_pm', 'channel_dev', 'channel_finance'))
    -- 核定：总控 / PM
    OR (m.permission = 'channel:member-share:settle'
      AND r.code IN ('channel_boss', 'channel_pm'))
    OR (m.permission = 'channel:member-cost:manage' AND r.code = 'channel_boss')
  )
  AND NOT EXISTS (SELECT 1 FROM system_role_menu rm
                  WHERE rm.role_id = r.id AND rm.menu_id = m.id AND rm.deleted = b'0');

-- ============================================================
-- 4) 「内部人力成本」设置页菜单（仅总控）
-- ============================================================
INSERT INTO system_menu (name, permission, type, sort, parent_id, path, icon, component, component_name,
                         status, visible, creator, updater)
SELECT '内部人力成本', '', 2, 9, @channel_root_menu_id_batchc, 'member-cost', 'ep:user',
       'channel/membercost/index', 'ChannelMemberCost', 0, b'0', 'system', 'system'
WHERE @channel_root_menu_id_batchc IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM system_menu m
                  WHERE m.parent_id = @channel_root_menu_id_batchc AND m.path = 'member-cost' AND m.deleted = b'0');

INSERT INTO system_role_menu (role_id, menu_id, creator, updater, tenant_id)
SELECT r.id, m.id, 'system', 'system', r.tenant_id
FROM system_role r
JOIN system_menu m ON m.deleted = b'0' AND m.component = 'channel/membercost/index'
WHERE r.deleted = b'0' AND r.code = 'channel_boss'
  AND NOT EXISTS (SELECT 1 FROM system_role_menu rm
                  WHERE rm.role_id = r.id AND rm.menu_id = m.id AND rm.deleted = b'0');
