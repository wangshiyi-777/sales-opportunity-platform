-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-10-26，备注线索接入核心模块）
--
-- 适用：已执行过 channel-business-upgrade-20261025-ai-provider.sql 的环境。可重复执行。
-- 执行：mysql --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261026.sql
--
-- 内容：新增 channel_import_clue（Excel 备注识别出的待确认线索：扣点/年费/付款条款/欠款说法/还款说法）。
-- ============================================================================
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS channel_import_clue (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  opportunity_id bigint NOT NULL COMMENT '商机编号',
  clue_type varchar(32) NOT NULL COMMENT 'fee_points 扣点、annual_fee 年费、payment_terms 付款条款、debt_hint 欠款说法、debt_promise 还款说法',
  clue_text varchar(500) NOT NULL COMMENT '备注原文',
  text_hash char(32) NOT NULL COMMENT 'md5(类型|原文)，同一句不重复生成',
  clue_date date NULL COMMENT '这句话所在的备注日期',
  clue_value decimal(18,4) NULL COMMENT '扣点时为点数',
  status varchar(16) NOT NULL DEFAULT 'pending' COMMENT 'pending 待确认、adopted 已采纳、ignored 已忽略',
  result varchar(500) NULL COMMENT '采纳结果说明',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_import_clue (tenant_id, opportunity_id, text_hash),
  KEY idx_import_clue_status (tenant_id, deleted, status, opportunity_id),
  CONSTRAINT ck_import_clue_status CHECK (status IN ('pending', 'adopted', 'ignored'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Excel 备注识别出的待确认线索';
