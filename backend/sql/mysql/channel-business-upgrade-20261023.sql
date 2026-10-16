-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-10-23，优化路线图阶段五：更省事）
--
-- 适用：已执行过 channel-business-upgrade-20261022.sql 的环境。可重复执行。
-- 执行：mysql --default-character-set=utf8mb4 sales_platform < channel-business-upgrade-20261023.sql
--
-- 内容（见 docs/product/优化路线图.md 第 6 节阶段五）：
--   4  老板周报（channel_kpi_snapshot 周快照）
--   23 问答留痕（channel_qa_log）—— 依赖 4，一并建表
--   40 导入后助手主动追问（前端 + 助手，无需改表）
--   6  手机一句话记账（前端 + 助手，无需改表）
--   43 转发即录入（复用 infra_file 上传，无需改表）
-- ============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 4. 老板周报 / KPI 周快照
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_kpi_snapshot (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  stat_week date NOT NULL COMMENT '周起始日（周一）',
  contract_amount decimal(18,2) NOT NULL DEFAULT 0 COMMENT '合同总额',
  received_amount decimal(18,2) NOT NULL DEFAULT 0 COMMENT '已收',
  unreceived_amount decimal(18,2) NOT NULL DEFAULT 0 COMMENT '未收',
  outstanding_amount decimal(18,2) NOT NULL DEFAULT 0 COMMENT '电信欠我们',
  unsigned_count int NOT NULL DEFAULT 0 COMMENT '电信签了但未跟我们签（赢单未签）',
  signed_not_received_count int NOT NULL DEFAULT 0 COMMENT '签了还没收款',
  week_receipt_amount decimal(18,2) NOT NULL DEFAULT 0 COMMENT '本周回款',
  week_repayment_amount decimal(18,2) NOT NULL DEFAULT 0 COMMENT '本周电信还款',
  week_new_contract_count int NOT NULL DEFAULT 0 COMMENT '本周新签本方合同数',
  risk_summary varchar(1000) NULL COMMENT '风险前三',
  report_text text NULL COMMENT '周报正文',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  UNIQUE KEY uk_kpi_week (tenant_id, stat_week)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='老板周报/KPI 周快照';

-- ---------------------------------------------------------------------------
-- 23. 问答留痕（老板问过的问题、答案、当时的数）
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS channel_qa_log (
  id bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  question varchar(1000) NOT NULL COMMENT '问题',
  answer text NULL COMMENT '回答',
  snapshot json NULL COMMENT '回答时的关键数字',
  asker varchar(64) NULL DEFAULT '' COMMENT '提问人',
  asked_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '提问时间',
  creator varchar(64) NULL DEFAULT '' COMMENT '创建者',
  create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updater varchar(64) NULL DEFAULT '' COMMENT '更新者',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  deleted bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  tenant_id bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (id),
  KEY idx_qa_time (tenant_id, deleted, asked_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='问答留痕';
