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

  // 商机：商机列表 / 跟进记录 / 需求问题 / 方案版本 / 报价版本 合成一页
  '/channel/opportunity/opportunity': '/channel/deal/opportunity',
  '/channel/opportunity/follow-up': '/channel/deal/opportunity?tab=follow-up',
  '/channel/opportunity/requirement': '/channel/deal/opportunity?tab=requirement',
  '/channel/proposal/solution-version': '/channel/deal/opportunity?tab=solution-version',
  '/channel/proposal/quote-version': '/channel/deal/opportunity?tab=quote-version',
  '/channel/deal/follow-up': '/channel/deal/opportunity?tab=follow-up',
  '/channel/deal/requirement': '/channel/deal/opportunity?tab=requirement',
  '/channel/deal/solution-version': '/channel/deal/opportunity?tab=solution-version',
  '/channel/deal/quote-version': '/channel/deal/opportunity?tab=quote-version',

  // 合同与交付：合同 3 合 1、交付项目 6 合 1
  '/channel/contract/contract': '/channel/contract-delivery/contract',
  '/channel/contract/contract-adjustment': '/channel/contract-delivery/contract?tab=contract-adjustment',
  '/channel/delivery/project': '/channel/contract-delivery/project',
  '/channel/delivery/change': '/channel/contract-delivery/project?tab=change',
  '/channel/delivery/acceptance': '/channel/contract-delivery/project?tab=acceptance',
  '/channel/contract-delivery/contract-adjustment': '/channel/contract-delivery/contract?tab=contract-adjustment',
  '/channel/contract-delivery/change': '/channel/contract-delivery/project?tab=change',
  '/channel/contract-delivery/acceptance': '/channel/contract-delivery/project?tab=acceptance',
  '/channel/tools/contract-archive': '/channel/contract-delivery/contract?tab=contract-archive',

  // 钱：回款与欠款 7 合 1 + 开票 + 应付与成本
  '/channel/money': '/channel/money/receivable',
  '/channel/receivable-ledger': '/channel/money/receivable?tab=receivable-ledger',
  '/channel/money/receivable-ledger': '/channel/money/receivable?tab=receivable-ledger',
  '/channel/debt': '/channel/money/receivable?tab=debt',
  '/channel/money/debt': '/channel/money/receivable?tab=debt',
  '/channel/debt-promise': '/channel/money/receivable?tab=debt-promise',
  '/channel/money/debt-promise': '/channel/money/receivable?tab=debt-promise',
  '/channel/finance/receivable-plan': '/channel/money/receivable?tab=receivable-plan',
  '/channel/finance/receipt': '/channel/money/receivable?tab=receipt',
  '/channel/finance/receipt-allocation': '/channel/money/receivable?tab=receipt-allocation',
  '/channel/finance/invoice': '/channel/money/invoice',
  '/channel/insight/payable': '/channel/money/payable-cost?tab=payable',
  '/channel/review/payable': '/channel/money/payable-cost?tab=payable',

  // 关系：渠道与客户 6 合 1
  '/channel/party-overview': '/channel/relation?tab=party-overview',
  '/channel/relation/party-overview': '/channel/relation?tab=party-overview',
  '/channel/party/party': '/channel/relation?tab=party',
  '/channel/party/party-contact': '/channel/relation?tab=party-contact',
  '/channel/party-health': '/channel/relation?tab=party-health',
  '/channel/review/party-hierarchy': '/channel/relation?tab=party-hierarchy',
  '/channel/party/partyrule': '/channel/relation?tab=party-rule',

  // 复盘（现名「目标与复盘」）
  '/channel/insight/performance': '/channel/review-board?tab=performance',
  '/channel/insight/annual-target': '/channel/review-board?tab=annual-target',
  '/channel/insight/time-entry': '/channel/review-board?tab=time-entry',
  '/channel/insight/scenario': '/channel/review-board?tab=scenario',
  '/channel/insight/state-at': '/channel/review-board?tab=state-at',
  '/channel/review/monthly-review': '/channel/review-board?tab=monthly-review',
  '/channel/review/budget-rhythm': '/channel/review-board?tab=budget-rhythm',
  '/channel/review/year-snapshot': '/channel/review-board?tab=year-snapshot',
  '/channel/review/annual-review': '/channel/review-board?tab=annual-review',
  '/channel/review/payment-term': '/channel/review-board?tab=payment-term',
  '/channel/review/year-summary': '/channel/review-board?tab=year-summary',

  // 研发
  '/channel/dev/dev-repository': '/channel/dev-center/dev-repository',
  '/channel/dev/dev-setting': '/channel/dev-center/dev-setting',
  '/channel/dev/dev-run-log': '/channel/dev-center/dev-run-log',
  '/channel/assistant/ai-run': '/channel/dev-center/dev-run-log?tab=ai-run',
  '/channel/assistant/ai-tool-call': '/channel/dev-center/dev-run-log?tab=ai-tool-call',

  // 设置与其他
  '/channel/ai-provider': '/channel/settings/ai-setting',
  '/channel/settings/ai-provider': '/channel/settings/ai-setting',
  '/channel/settings/ai-provider/model': '/channel/settings/ai-setting?tab=model',
  '/channel/ai-provider/model': '/channel/settings/ai-setting?tab=model',
  '/channel/notification-draft': '/channel/settings/reminder?tab=draft',
  '/channel/settings/notification-draft': '/channel/settings/reminder?tab=draft',
  '/channel/reminder/notification-draft': '/channel/settings/reminder?tab=draft',
  '/channel/reminder/reminder-rule': '/channel/settings/reminder?tab=rule',
  '/channel/opportunity/event': '/channel/settings/system-log',
  '/channel/party/tax': '/channel/settings/misc?tab=tax',
  '/channel/tools/data-check': '/channel/settings/data-check'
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
