-- ===================================================================================================
-- 【人工执行 · 不在自动部署中运行】清理线上「应付可付款 · 幂等测试 1.00 元」测试残留（R2-24 / R3-11）
--
-- 背景：线上库 channel_payable 只有 1 条应付，就是当年幂等自测留下的「幂等测试 1.00 元 可付款」，
--   一直挂在商机 #1「天众印刷-访客」上、状态 open，导致应付台账里永远有一笔 1 元的假待付款。
--
-- 本脚本只软删这一条应付，不动商机 / 项目 / 合同 / 到账——它们都是真实业务数据（商机 #1 同时挂着
--   XLS-U-1 / XLS-O-1 两份合同和 14000 元到账，是正常项目，绝不能删）。
--
-- 线上只读核查结果（2026-12-12，sales_platform）：
--   channel_payable 全表仅 1 行： id=1, opportunity_id=1, payee=幂等测试, amount=1.00, status=open,
--                                 request_key=verify-payable-1, deleted=0
--   关联 opportunity id=1 code=XLS-5EECE04BA407 name=天众印刷-访客 stage=won（真实项目，保留）
--
-- 执行时机：人工在低峰期执行一次即可；脚本带精确 id + request_key 双重条件，重复执行无副作用（幂等）。
-- ===================================================================================================
SET NAMES utf8mb4;

-- 软删前先确认目标唯一：只有 exact 条件命中且 deleted=0 时才改，命中 0 行即说明已处理或数据不符。
-- 用 deleted=1 软删保底，保留 request_key / amount 原文，审计仍看得到；不物理删除。
UPDATE channel_payable
SET deleted = b'1',
    updater = 'cleanup-20261212',
    update_time = CURRENT_TIMESTAMP
WHERE id = 1
  AND request_key = 'verify-payable-1'
  AND payee = '幂等测试'
  AND amount = 1.00
  AND status = 'open'
  AND tenant_id = 0
  AND deleted = b'0';
