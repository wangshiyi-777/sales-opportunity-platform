/**
 * 全站改版重组菜单后，旧网址的跳转表。
 *
 * 分组从「26 个平铺」收成「9 个」（见 channel-business-upgrade-20261105.sql），
 * 页面的路由路径跟着分组变了。这里把旧路径映射到新路径，收藏夹/聊天记录里的老链接还能用。
 *
 * 加一条的规矩：只在「分组变了」时才加，页面自己的 path 变了不用加（那属于改名，直接改引用）。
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

  // 钱
  '/channel/receivable-ledger': '/channel/money/receivable-ledger',
  '/channel/debt': '/channel/money/debt',

  // 关系
  '/channel/party-overview': '/channel/relation/party-overview',

  // 研发
  '/channel/dev/dev-repository': '/channel/dev-center/dev-repository',
  '/channel/dev/dev-setting': '/channel/dev-center/dev-setting',
  '/channel/dev/dev-run-log': '/channel/dev-center/dev-run-log',

  // 设置与其他
  '/channel/notification-draft': '/channel/settings/notification-draft',
  '/channel/ai-provider': '/channel/settings/ai-provider',
  '/channel/ai-provider/model': '/channel/settings/ai-provider/model'
}

/** 命中旧路径就返回新路径，否则返回 null */
export const resolveLegacyChannelRoute = (path: string): string | null =>
  LEGACY_CHANNEL_ROUTES[path] ?? null
