/**
 * 全站改版重组菜单后，旧网址的跳转表。
 *
 * 分组从「26 个平铺」收成「9 个」，页面也跟着合并（比如「回款与欠款」是 7 合 1）。
 * 这里把旧路径映射到新位置，收藏夹/聊天记录里的老链接还能用。
 *
 * 加一条的规矩：
 *   * 分组变了、页面被合进合并页，都要加一条；
 *   * 页面自己的 path 变了（只是改名）直接改引用，不用加。
 * 值里可以带 `?tab=xxx`，合并页会用它直接落到对应的页签（见 MergedTabsPage）。
 */
export const LEGACY_CHANNEL_ROUTES: Record<string, string> = {
  // 工作台
  '/channel/dashboard': '/channel/workbench/dashboard',
  '/channel/todo': '/channel/workbench/todo',

  // 商机
  '/channel/opportunity/opportunity': '/channel/deal/opportunity',
  '/channel/opportunity/follow-up': '/channel/deal/follow-up',
  '/channel/opportunity/requirement': '/channel/deal/requirement',
  '/channel/proposal/solution-version': '/channel/deal/solution-version',
  '/channel/proposal/quote-version': '/channel/deal/quote-version',

  // 合同与交付
  '/channel/contract/contract': '/channel/contract-delivery/contract',
  '/channel/contract/contract-adjustment': '/channel/contract-delivery/contract-adjustment',
  '/channel/delivery/project': '/channel/contract-delivery/project',
  '/channel/delivery/change': '/channel/contract-delivery/change',
  '/channel/delivery/acceptance': '/channel/contract-delivery/acceptance',

  // 钱：合并成一页「回款与欠款」，旧网址落到对应页签
  '/channel/receivable-ledger': '/channel/money?tab=receivable-ledger',
  '/channel/money/receivable-ledger': '/channel/money?tab=receivable-ledger',
  '/channel/debt': '/channel/money?tab=debt',
  '/channel/money/debt': '/channel/money?tab=debt',
  '/channel/finance/receivable-plan': '/channel/money?tab=receivable-plan',
  '/channel/finance/receipt': '/channel/money?tab=receipt',
  '/channel/finance/receipt-allocation': '/channel/money?tab=receipt-allocation',
  '/channel/debt-promise': '/channel/money?tab=debt-promise',
  '/channel/money/debt-promise': '/channel/money?tab=debt-promise',

  // 关系：合并成一页「渠道与客户」
  '/channel/party-overview': '/channel/relation?tab=party-overview',
  '/channel/relation/party-overview': '/channel/relation?tab=party-overview',
  '/channel/party/party': '/channel/relation?tab=party',
  '/channel/party/party-contact': '/channel/relation?tab=party-contact',
  '/channel/party-health': '/channel/relation?tab=party-health',
  '/channel/review/party-hierarchy': '/channel/relation?tab=party-hierarchy',
  '/channel/party/partyrule': '/channel/relation?tab=party-rule',

  // 研发
  '/channel/dev/dev-repository': '/channel/dev-center/dev-repository',
  '/channel/dev/dev-setting': '/channel/dev-center/dev-setting',
  '/channel/dev/dev-run-log': '/channel/dev-center/dev-run-log',

  // 设置与其他
  '/channel/notification-draft': '/channel/settings/notification-draft',
  '/channel/ai-provider': '/channel/settings/ai-provider',
  '/channel/ai-provider/model': '/channel/settings/ai-provider/model'
}

/** 命中旧路径就返回新位置（可能带 tab），否则返回 null */
export const resolveLegacyChannelRoute = (
  path: string
): { path: string; query?: Record<string, string> } | null => {
  const target = LEGACY_CHANNEL_ROUTES[path]
  if (!target) {
    return null
  }
  const [routePath, search] = target.split('?')
  if (!search) {
    return { path: routePath }
  }
  const query: Record<string, string> = {}
  for (const pair of search.split('&')) {
    const [key, value] = pair.split('=')
    if (key) {
      query[key] = decodeURIComponent(value ?? '')
    }
  }
  return { path: routePath, query }
}
