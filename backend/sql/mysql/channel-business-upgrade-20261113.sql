-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-11-13）
--   复盘页「你的复盘」（做得好的 / 问题 / 下个月要做的）原来存在浏览器 localStorage，
--   换台电脑或清缓存就没了。这里落库：按「人 + 周期」一条。
--
--   幂等：可重复执行。
-- ============================================================================
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS `channel_review_note`
(
    `id`            bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `period_type`   varchar(16)  NOT NULL COMMENT '周期类型：week 周 / month 月 / year 年',
    `period_key`    varchar(32)  NOT NULL COMMENT '周期键：2026-W45 / 2026-11 / 2026',
    `good`          varchar(2000) NULL COMMENT '做得好的',
    `bad`           varchar(2000) NULL COMMENT '问题',
    `next`          varchar(2000) NULL COMMENT '下个月要做的',
    `owner_user_id` bigint       NOT NULL COMMENT '归属人（谁的复盘）',
    `creator`       varchar(64)  DEFAULT '' COMMENT '创建者',
    `create_time`   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater`       varchar(64)  DEFAULT '' COMMENT '更新者',
    `update_time`   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`       bit(1)       NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `tenant_id`     bigint       NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_review_note_owner_period` (`tenant_id`, `owner_user_id`, `period_type`, `period_key`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='复盘笔记';
