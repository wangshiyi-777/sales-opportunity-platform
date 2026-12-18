/**
 * 探针辅助：给固定网址（如菜单）派生的旧路由补一条跳转表。
 *
 * 背景：`legacyChannelRoutes.ts` 只映射「分组重组」前的几种旧路径。
 * 数据库 `system_menu` 里还挂着不少「平铺旧菜单」（开票台账 / 应付台账 / 合同归档 / 回款台账 …），
 * 它们自己带 path，本应直接进对应页面，但合并页上线后这些叶子路径没人再接，
 * 点进旧收藏就落到 404 兜底页。
 *
 * 这里集中登记这些「老叶子 → 新位置」的映射（只补路径，不动组件，不删路由）：
 *   1) 用户从收藏夹、聊天记录、其它系统的深链进来，能直接看到新页面；
 *   2) 真机探针 `probe-live-ui.mjs` 的 `--extra` 也能直接打开对应页面截屏。
 *
 * 规矩（与 AGENTS.md「兼容路由」一致）：
 *   * 只登记路径映射，绝不物理删除旧路由组件，避免书签 404；
 *   * 值可以带 `?tab=xxx`，合并页会落到对应页签；
 *   * 只登记确实存在的老菜单路径，别把真正的 404 也吞掉。
 */
export const LEGACY_LEAF_ROUTES: Record<string, string> = {
  // 财务中心下的三本平铺台账：回款台账 / 开票台账 / 应付台账 → 合并页对应页签
  '/channel/finance-receivables': '/channel/finance?tab=receivable-ledger',
  '/channel/finance-invoices': '/channel/finance?tab=invoice',
  '/channel/finance-payables': '/channel/finance?tab=payable',
  // 合同归档已并入财务合并页的「合同归档」页签
  '/channel/finance-archive': '/channel/finance?tab=contract-archive',

  // ---- 壳层重写后写死过的旧侧栏 / 旧命令台路径（点进去全是 404，统一接回真实页面）----
  // 侧栏「渠道」曾指向 /channel/accounts，真实页面是渠道账（每个渠道一本账）
  '/channel/accounts': '/channel/ledger',
  // 欠款、回款台账、项目风险：真实页面在「台账明细」分组下
  '/channel/debt': '/channel/ledger-detail/debt',
  '/channel/receivableledger': '/channel/ledger-detail/receivable-ledger',
  '/channel/receivable-ledger': '/channel/ledger-detail/receivable-ledger',
  // 项目风险评分页在「接单谈判洞察」分组下（真正存在的老页面，不是项目看板）
  '/channel/project-risk': '/channel/deal-insight/project-risk',
  // 商机 / 合同台账、导入 Excel 的旧路径（按线上菜单真实 fullPath 对接）
  '/channel/opportunity': '/channel/ledger-detail/deal/opportunity',
  '/channel/contract': '/channel/ledger-detail/contract-delivery/contract',
  '/channel/deal': '/channel/ledger-detail/deal/opportunity',
  '/channel/deal/import': '/channel/ledger-detail/deal/import',
  // 旧版全局搜索结果与书签写的是两层路径（缺 /ledger-detail），统一补登记
  '/channel/deal/opportunity': '/channel/ledger-detail/deal/opportunity',
  '/channel/contract-delivery/contract': '/channel/ledger-detail/contract-delivery/contract',
  '/channel/contract-delivery/project': '/channel/ledger-detail/contract-delivery/project',
  // 钱的三个平铺页 → 台账明细「钱」分组下对应页
  '/channel/money/receivable': '/channel/ledger-detail/money/receivable',
  '/channel/money/invoice': '/channel/ledger-detail/money/invoice',
  '/channel/money/payable-cost': '/channel/ledger-detail/money/payable-cost',
  // 复盘看板新旧两张皮
  '/channel/reviewboard': '/channel/review-board',
  '/channel/review': '/channel/review-detail'
}

/** 命中补登记的老叶子路径就返回新位置（可能带 tab），否则返回 null */
export const resolveLegacyLeafRoute = (path: string): string | null =>
  LEGACY_LEAF_ROUTES[path] ?? null
