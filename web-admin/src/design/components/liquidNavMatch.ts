/**
 * 液态玻璃左栏「路径 → 主入口」纯匹配表（e2e-full v4 P1-25）。
 *
 * 为什么单独一份：
 *   左栏高亮原先只看 6 条主入口前缀，系统管理（/channel/sys/**）与十几处独立工具页
 *   （复盘明细 / 问数据 / 交接包 / 报价建议 / 债务承诺 …）一条都不命中，左栏全灰。
 *   匹配规则抽成不依赖 vue-router / pinia 的纯函数，单测可以直接跑。
 *
 * 口径与 AppleShellSidebar 同源，只做「补命中」，不改已有归属：
 *   - /channel/ledger 与 /channel/ledger-detail 必须按完整段区分，否则台账明细全错亮「渠道」；
 *   - /channel/project-risk 归「复盘」，不能回退到「项目」。
 */

export type CoreNavKey = 'workbench' | 'project' | 'channel' | 'finance' | 'review' | 'settings'

const RULES: { key: CoreNavKey; match: (p: string) => boolean }[] = [
  {
    key: 'workbench',
    match: (p) =>
      p.startsWith('/channel/workbench') ||
      p.startsWith('/channel/assistant') ||
      p.startsWith('/channel/inbox') ||
      p.startsWith('/channel/qa-log') ||
      // 老板只读视图：全局一张总账，归工作台
      p.startsWith('/channel/readonly')
  },
  {
    key: 'project',
    match: (p) =>
      (p.startsWith('/channel/project') && !p.startsWith('/channel/project-risk')) ||
      p.startsWith('/channel/ledger-detail/deal') ||
      p.startsWith('/channel/ledger-detail/opportunity') ||
      p.startsWith('/channel/ledger-detail/contract') ||
      p.startsWith('/channel/ledger-detail/delivery') ||
      p.startsWith('/channel/proposal')
  },
  {
    key: 'channel',
    match: (p) =>
      p === '/channel/ledger' ||
      p.startsWith('/channel/ledger/') ||
      p.startsWith('/channel/ledger-detail/debt') ||
      p.startsWith('/channel/ledger-detail/party') ||
      p.startsWith('/channel/party') ||
      p.startsWith('/channel/accounts') ||
      p.startsWith('/channel/tools/handover') ||
      p.startsWith('/channel/debt-promise') ||
      // e2e-full v5 P1-25：约定价确认函 / 凭证存证都是谈价凭证，归渠道
      p.startsWith('/channel/price-confirm') ||
      p.startsWith('/channel/evidence-proof')
  },
  {
    key: 'finance',
    match: (p) =>
      p.startsWith('/channel/finance') ||
      p.startsWith('/channel/receivableledger') ||
      p.startsWith('/channel/ledger-detail/finance') ||
      p.startsWith('/channel/ledger-detail/money') ||
      p.startsWith('/channel/ledger-detail/receivable-ledger')
  },
  {
    key: 'review',
    match: (p) =>
      p.startsWith('/channel/review') ||
      p.startsWith('/channel/project-risk') ||
      p.startsWith('/channel/ledger-detail/project-risk') ||
      p.startsWith('/channel/deal-insight') ||
      p.startsWith('/channel/insight') ||
      p.startsWith('/channel/smart')
  },
  {
    key: 'settings',
    match: (p) =>
      p.startsWith('/channel/settings') ||
      p.startsWith('/channel/sys') ||
      // e2e-full v5 P1-25：内部人力成本是员工日成本配置，归设置
      p.startsWith('/channel/member-cost')
  }
]

/** 路径 → 主入口 key；一条都不命中返回空串（左栏不高亮，交由研发空间分组判定） */
export const matchCoreNavKey = (path: string): CoreNavKey | '' => {
  if (!path) return ''
  return RULES.find((rule) => rule.match(path))?.key ?? ''
}
