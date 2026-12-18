-- ===================================================================================================
-- 【人工执行 · 不在自动部署中运行】清理线上「到账 1.00 元」测试残留（R2-24 / R3-11 关联项 · 第 8 批补）
--
-- 背景：线上 channel_receipt id=10（code=FIN-3-20261128，request_key=fin-ins-3，1.00 元，confirmed）
--   疑为财务指令自测时创建的到账记录；对应财务指令 #3 在库中已不存在（count=0），是孤儿到账。
--
-- 线上只读核查结果（2026-12-12，sales_platform）：
--   channel_receipt id=10：opportunity_id=1, payer_party_id=1, amount=1.00, status=confirmed,
--                          received_time=2026-11-28, request_key=fin-ins-3, deleted=0
--   其核销 channel_receipt_allocation id=10（receipt_id=10, receivable_plan_id=1, amount=1.00）
--                          已经 deleted=1（早前被软删），当前有效核销数=0。
--   应收计划 1（合同 2 XLS-O-1，14000）当前有效核销合计=14000.00，全部来自 receipt id=11（真实 14000 到账），
--                          与 receipt id=10 无关。
--   财务指令 #3：不存在。
--
-- 结论：receipt id=10 是一笔「已确认但没有任何有效核销」的 1 元孤儿到账；软删它不会改动任何计划的已核销额、
--   不会影响应收余额或回款率统计。因它没有有效核销，无需（也不应）在此改动任何核销记录。
--
-- 安全设计：精确 id + request_key + amount 多重条件，仅当「该到账当前没有任何有效核销」时才软删，
--   否则不动并靠条件命中 0 行自动跳过（避免破坏账务一致性）。幂等可重跑。
-- ===================================================================================================
SET NAMES utf8mb4;

UPDATE channel_receipt
SET deleted = b'1',
    updater = 'cleanup-20261212',
    update_time = CURRENT_TIMESTAMP
WHERE id = 10
  AND code = 'FIN-3-20261128'
  AND request_key = 'fin-ins-3'
  AND amount = 1.00
  AND status = 'confirmed'
  AND tenant_id = 0
  AND deleted = b'0'
  -- 只要它还有有效核销就不删（保护账务一致性；当前为 0，满足删除条件）
  AND NOT EXISTS (SELECT 1 FROM channel_receipt_allocation a
                  WHERE a.receipt_id = channel_receipt.id AND a.deleted = b'0' AND a.status = 'active');
