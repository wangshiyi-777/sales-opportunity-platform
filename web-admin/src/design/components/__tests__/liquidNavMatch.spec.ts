import { describe, expect, it } from 'vitest'
import { matchCoreNavKey } from '../liquidNavMatch'

describe('matchCoreNavKey（左栏主入口路径归属）', () => {
  it('6 大主入口的直属路径', () => {
    expect(matchCoreNavKey('/channel/workbench')).toBe('workbench')
    expect(matchCoreNavKey('/channel/project')).toBe('project')
    expect(matchCoreNavKey('/channel/project/detail')).toBe('project')
    expect(matchCoreNavKey('/channel/ledger')).toBe('channel')
    expect(matchCoreNavKey('/channel/finance')).toBe('finance')
    expect(matchCoreNavKey('/channel/review-board')).toBe('review')
    expect(matchCoreNavKey('/channel/settings')).toBe('settings')
  })

  it('系统管理归设置', () => {
    expect(matchCoreNavKey('/channel/sys/system/user')).toBe('settings')
    expect(matchCoreNavKey('/channel/sys/system/menu')).toBe('settings')
  })

  it('复盘类明细页归复盘', () => {
    expect(matchCoreNavKey('/channel/deal-insight/project-risk')).toBe('review')
    expect(matchCoreNavKey('/channel/insight/time-entry')).toBe('review')
    expect(matchCoreNavKey('/channel/smart/quote')).toBe('review')
    expect(matchCoreNavKey('/channel/project-risk')).toBe('review')
  })

  it('助手与收件归工作台', () => {
    expect(matchCoreNavKey('/channel/assistant')).toBe('workbench')
    expect(matchCoreNavKey('/channel/inbox')).toBe('workbench')
    expect(matchCoreNavKey('/channel/qa-log')).toBe('workbench')
  })

  it('渠道侧工具归渠道', () => {
    expect(matchCoreNavKey('/channel/tools/handover')).toBe('channel')
    expect(matchCoreNavKey('/channel/debt-promise')).toBe('channel')
    expect(matchCoreNavKey('/channel/party/rule')).toBe('channel')
    expect(matchCoreNavKey('/channel/ledger-detail/debt')).toBe('channel')
  })

  it('项目侧工具归项目', () => {
    expect(matchCoreNavKey('/channel/proposal/quote')).toBe('project')
    expect(matchCoreNavKey('/channel/ledger-detail/deal/1')).toBe('project')
    expect(matchCoreNavKey('/channel/ledger-detail/contract/delivery')).toBe('project')
  })

  it('ledger 与 ledger-detail 按完整段区分，不互相误判', () => {
    expect(matchCoreNavKey('/channel/ledger')).toBe('channel')
    expect(matchCoreNavKey('/channel/ledger-detail/finance')).toBe('finance')
    expect(matchCoreNavKey('/channel/ledger-detail/deal')).toBe('project')
  })

  it('project-risk 归复盘，不回退到项目', () => {
    expect(matchCoreNavKey('/channel/project-risk')).toBe('review')
    expect(matchCoreNavKey('/channel/project/something')).toBe('project')
  })

  it('v5 P1-25 四页补高亮：老板只读/约定价确认函/凭证存证/内部人力成本', () => {
    expect(matchCoreNavKey('/channel/readonly')).toBe('workbench')
    expect(matchCoreNavKey('/channel/price-confirm')).toBe('channel')
    expect(matchCoreNavKey('/channel/evidence-proof')).toBe('channel')
    expect(matchCoreNavKey('/channel/member-cost')).toBe('settings')
  })

  it('空路径与未知路径返回空串', () => {
    expect(matchCoreNavKey('')).toBe('')
    expect(matchCoreNavKey('/channel/unknown-page')).toBe('')
  })
})
