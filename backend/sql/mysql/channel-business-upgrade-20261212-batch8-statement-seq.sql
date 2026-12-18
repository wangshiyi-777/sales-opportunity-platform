-- ===================================================================================================
-- 第 8 批（数据 / 并发 / 导入导出）· R5-05：对账单号改为数据库序列表原子自增
--
-- 现状：ChannelStatementService 用 `SELECT COUNT(*)+1` 生成当日流水号，同日并发两次预览都会拿到同一
--   序号，撞 uk_statement_no 报错，甚至让整批导出失败。
--
-- 方案：建一张 channel_statement_seq(scope_key, seq) 序列表，用
--   INSERT ... ON DUPLICATE KEY UPDATE seq = LAST_INSERT_ID(seq + 1) 在单个原子语句里取下一个号，
--   再与 uk_statement_no 撞键重试兜底。scope_key 形如 'DZ-20261212-'（租户+日期前缀已在服务端拼好）。
--   该表只增加，不修改任何业务数据；幂等可重跑。
-- ===================================================================================================
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS channel_statement_seq (
  scope_key varchar(120) NOT NULL COMMENT '取号作用域：对账单前缀（如 DZ-20261212-）带租户，作主键',
  seq int NOT NULL DEFAULT 0 COMMENT '已分配到的最大流水号',
  update_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (scope_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='对账单号流水序列（并发安全取号）';
-- 说明：刻意不加 AUTO_INCREMENT id。带自增列时，INSERT 会把会话 LAST_INSERT_ID 重置成自增 id，
--   与 ON DUPLICATE 分支里的 LAST_INSERT_ID(seq+1) 冲突，取号会错乱；无自增列时以 scope_key 为主键，
--   `INSERT ... ON DUPLICATE KEY UPDATE seq=LAST_INSERT_ID(seq+1)` 在插入/更新两条路径都稳定返回流水号。

-- 清理旧版本曾写入的错误作用域行（当时前缀拼错，把整串 statement_no 当成前缀，如 t0:DZ-20261212-01-）：
--   正确的 scope_key 形如 t0:DZ-20261212-，尾段一定是「-」结尾且不含流水号本身。这里删掉能匹配到历史单号
--   的垃圾行（幂等）。正确前缀以 '-' 结尾；错误前缀以 '-' 结尾，但中间多了一段「YYYYMMDD-NN」。
DELETE s FROM channel_statement_seq s
WHERE s.scope_key NOT LIKE '%:%'
   OR s.scope_key <> CONCAT(SUBSTRING_INDEX(s.scope_key, ':', 1), ':',
        CONCAT(SUBSTRING_INDEX(SUBSTRING_INDEX(s.scope_key, ':', -1), '-', 2), '-'));

-- 老数据兜底：把每个「租户 + 日期」前缀的序列补到已有最大流水号之上，避免重号。
--   前缀 = DZ-YYYYMMDD-（statement_no 的前两段 '-' 再接一个 '-'），不是前三段。
INSERT INTO channel_statement_seq(scope_key, seq)
SELECT CONCAT('t', threshold.tenant_id, ':', threshold.prefix) AS scope_key,
       MAX(threshold.tail + 0) AS seq
FROM (
  SELECT tenant_id,
         CONCAT(SUBSTRING_INDEX(statement_no, '-', 2), '-') AS prefix,
         SUBSTRING_INDEX(statement_no, '-', -1) AS tail
  FROM channel_debt_statement
  -- 不用 deleted 过滤：软删的历史单号仍占过 uk_statement_no，重号照样撞；
  -- 尾号必须是纯数字（历史脏数据排除，避免 +0 归零干扰 MAX）
  WHERE statement_no LIKE 'DZ-%'
    AND SUBSTRING_INDEX(statement_no, '-', -1) REGEXP '^[0-9]+$'
) threshold
GROUP BY threshold.tenant_id, threshold.prefix
ON DUPLICATE KEY UPDATE seq = GREATEST(channel_statement_seq.seq, VALUES(seq));
