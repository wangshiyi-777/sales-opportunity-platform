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
  // 工作台 → 首页（老板四问 + 今天要做的）
  '/channel/workbench/dashboard': '/channel/workbench',
  '/channel/workbench/todo': '/channel/workbench',
  '/channel/dashboard': '/channel/workbench',
  '/channel/todo': '/channel/workbench',

  // 商机 / 合同与交付 / 钱 → 全部收进「项目」（一个商机就是一个项目）
  // 商机
  '/channel/deal': '/channel/project',
  '/channel/deal/opportunity': '/channel/project',
  '/channel/deal/follow-up': '/channel/project',
  '/channel/deal/requirement': '/channel/project',
  '/channel/deal/solution-version': '/channel/project',
  '/channel/deal/quote-version': '/channel/project',
  '/channel/opportunity/opportunity': '/channel/project',
  '/channel/opportunity/follow-up': '/channel/project',
  '/channel/opportunity/requirement': '/channel/project',
  '/channel/proposal/solution-version': '/channel/project',
  '/channel/proposal/quote-version': '/channel/project',
  // 合同与交付
  '/channel/contract-delivery': '/channel/project',
  '/channel/contract-delivery/contract': '/channel/project',
  '/channel/contract-delivery/contract-adjustment': '/channel/project',
  '/channel/contract-delivery/project': '/channel/project',
  '/channel/contract-delivery/change': '/channel/project',
  '/channel/contract-delivery/acceptance': '/channel/project',
  '/channel/contract/contract': '/channel/project',
  '/channel/contract/contract-adjustment': '/channel/project',
  '/channel/delivery/project': '/channel/project',
  '/channel/delivery/change': '/channel/project',
  '/channel/delivery/acceptance': '/channel/project',
  // 钱
  '/channel/money': '/channel/project',
  '/channel/money/receivable': '/channel/project',
  '/channel/money/invoice': '/channel/project',
  '/channel/money/payable-cost': '/channel/project',
  '/channel/receivable-ledger': '/channel/project',
  '/channel/money/receivable-ledger': '/channel/project',
  '/channel/debt': '/channel/project',
  '/channel/money/debt': '/channel/project',
  '/channel/debt-promise': '/channel/project',
  '/channel/money/debt-promise': '/channel/project',
  '/channel/finance/receivable-plan': '/channel/project',
  '/channel/finance/receipt': '/channel/project',
  '/channel/finance/receipt-allocation': '/channel/project',
  '/channel/finance/invoice': '/channel/project',
  '/channel/insight/payable': '/channel/project',
  '/channel/review/payable': '/channel/project',

  // 关系 → 渠道账（每个渠道一本账；渠道与客户 / 主体 / 联系人 / 健康度 / 规则 都在里面）
  '/channel/relation': '/channel/ledger',
  '/channel/party-overview': '/channel/ledger',
  '/channel/relation/party-overview': '/channel/ledger',
  '/channel/party/party': '/channel/ledger',
  '/channel/party/party-contact': '/channel/ledger',
  '/channel/party-health': '/channel/ledger',
  '/channel/party/partyrule': '/channel/ledger',

  // 复盘（现名「目标与复盘」）
  '/channel/insight/performance': '/channel/review-detail?tab=performance',
  '/channel/insight/annual-target': '/channel/review-detail?tab=annual-target',
  '/channel/insight/time-entry': '/channel/project',
  '/channel/review/monthly-review': '/channel/review-detail?tab=monthly-review',
  '/channel/review/year-snapshot': '/channel/review-detail?tab=year-snapshot',
  '/channel/review/annual-review': '/channel/review-detail?tab=annual-review',
  '/channel/review/year-summary': '/channel/review-detail?tab=year-summary',

  // 研发 → 独立空间（/dev-space）
  '/channel/dev-center': '/dev-space/dev-repository',
  '/channel/dev-center/dev-repository': '/dev-space/dev-repository',
  '/channel/dev-center/dev-setting': '/dev-space/dev-setting',
  '/channel/dev-center/dev-run-log': '/dev-space/dev-run-log',
  '/channel/dev/dev-repository': '/dev-space/dev-repository',
  '/channel/dev/dev-setting': '/dev-space/dev-setting',
  '/channel/dev/dev-run-log': '/dev-space/dev-run-log',
  '/channel/assistant/ai-run': '/channel/settings?tab=ai-setting',

  // 设置：工具箱 + 设置与其他 收成一页，子页面都变成页签
  '/channel/toolbox': '/channel/settings?tab=export',
  '/channel/tools/contract-archive': '/channel/settings?tab=contract-archive',
  '/channel/assistant/ai-tool-call': '/channel/settings?tab=ai-setting',
  '/channel/ai-provider': '/channel/settings?tab=ai-setting',
  '/channel/settings/ai-provider': '/channel/settings?tab=ai-setting',
  '/channel/settings/ai-provider/model': '/channel/settings?tab=ai-setting',
  '/channel/ai-provider/model': '/channel/settings?tab=ai-setting',
  '/channel/settings/ai-setting': '/channel/settings?tab=ai-setting',
  '/channel/notification-draft': '/channel/settings?tab=reminder',
  '/channel/settings/notification-draft': '/channel/settings?tab=reminder',
  '/channel/reminder/notification-draft': '/channel/settings?tab=reminder',
  '/channel/reminder/reminder-rule': '/channel/settings?tab=reminder',
  '/channel/settings/reminder': '/channel/settings?tab=reminder',
  '/channel/opportunity/event': '/channel/settings?tab=system-log',
  '/channel/settings/system-log': '/channel/settings?tab=system-log',
  '/channel/party/tax': '/channel/settings?tab=tax-rate',
  '/channel/settings/tax-rate': '/channel/settings?tab=tax-rate',
  '/channel/tools/data-check': '/channel/settings?tab=data-check',
  '/channel/settings/data-check': '/channel/settings?tab=data-check',
  '/channel/share-link': '/channel/settings?tab=share-link',
  '/channel/settings/share-link': '/channel/settings?tab=share-link',
  '/channel/settings/import-backup': '/channel/settings?tab=import-backup'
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
