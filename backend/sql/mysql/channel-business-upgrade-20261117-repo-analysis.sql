-- ============================================================================
-- 渠道商机管理平台 增量升级脚本（2026-11-17）：代码仓库「汇总失败」历史数据修复
--
-- 起因：2026-10-28 那次模型余额不足，快速分析全部失败，旧代码把失败也标成
--   「已完成」，并把占位文字「（汇总失败）」当成一句话简介写进了 one_line。
--   于是仓库列表里 191 个仓库看起来都有描述、实际是失败占位；
--   「分析失败」页签也一直是 0（仓库的 analysis_status 全是 done），
--   既看不出哪些失败、也没法单独挑出来重跑。
--
-- 本脚本只修历史数据，不动逻辑：
--   1. 把占位文字从 one_line 清掉——失败就是失败，不要伪装成简介
--   2. 最近一次分析是失败的仓库，analysis_status 改回 failed，
--      这样「分析失败」页签能筛出来，批量分析能重新排队
--
-- 幂等：可重复执行。
-- ============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 1. 清掉失败分析里的占位简介
-- ---------------------------------------------------------------------------
UPDATE channel_dev_repo_analysis
SET one_line = NULL
WHERE deleted = b'0'
  AND one_line = '（汇总失败）';

-- ---------------------------------------------------------------------------
-- 2. 最近一次分析失败的仓库，状态改回 failed（只动现在还是 done 的，避免覆盖重跑结果）
-- ---------------------------------------------------------------------------
UPDATE channel_dev_repository r
JOIN (
  SELECT a.repository_id, a.status
  FROM channel_dev_repo_analysis a
  JOIN (
    SELECT repository_id, MAX(id) AS last_id
    FROM channel_dev_repo_analysis
    WHERE deleted = b'0'
    GROUP BY repository_id
  ) latest ON latest.last_id = a.id
) last_analysis ON last_analysis.repository_id = r.id
SET r.analysis_status = 'failed'
WHERE r.deleted = b'0'
  AND r.analysis_status = 'done'
  AND last_analysis.status = 'failed';
