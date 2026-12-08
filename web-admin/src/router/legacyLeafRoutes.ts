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
  // 财务中心下的三本平铺台账：回款台账 / 开票台账 / 应付台账
  '/channel/finance-receivables': '/channel/finance',
  '/channel/finance-invoices': '/channel/finance',
  '/channel/finance-payables': '/channel/finance',
  // 合同归档已挪到项目「签」段发起的抽屉
  '/channel/finance-archive': '/channel/project'
}

/** 命中补登记的老叶子路径就返回新位置（可能带 tab），否则返回 null */
export const resolveLegacyLeafRoute = (path: string): string | null =>
  LEGACY_LEAF_ROUTES[path] ?? null
