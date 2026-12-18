import { getSimpleUserList, UserVO } from '@/api/system/user'
import { PartyApi, Party } from '@/api/channel/party'
import { OpportunityApi, Opportunity } from '@/api/channel/opportunity'
import { ContractApi, Contract } from '@/api/channel/contract'
import { ProjectApi, Project } from '@/api/channel/project'
import { SolutionVersionApi, SolutionVersion } from '@/api/channel/solutionversion'
import { QuoteVersionApi, QuoteVersion } from '@/api/channel/quoteversion'
import { AcceptanceApi, Acceptance } from '@/api/channel/acceptance'
import { ChangeApi, Change } from '@/api/channel/change'
import { ReceiptApi, Receipt } from '@/api/channel/receipt'
import { ReceivablePlanApi, ReceivablePlan } from '@/api/channel/receivableplan'
import { ChannelCommonApi, ChannelNameType } from '@/api/channel/common'

/**
 * 渠道业务外键名称解析：把列表中的外键 ID 解析为业务名称展示。
 *
 * 名称按需批量向后端解析（/channel/common/names，受数据权限约束），全局缓存、多页面共享：
 * 模板里调用 partyName(id) 时若缓存未命中，会合并同一时刻的所有编号一次请求，返回后自动刷新显示。
 * 不再依赖「预拉前 100 条」——数据超过 100 条时名称也不会退化成数字编号。
 * loadXxx() 仍保留：用于需要下拉候选数组的页面，并顺带预热缓存。
 */
const NAME_TYPES: ChannelNameType[] = [
  'party',
  'opportunity',
  'contract',
  'project',
  'solution',
  'quote',
  'acceptance',
  'change',
  'receipt',
  'receivable-plan'
]
const BATCH_SIZE = 200

const caches = Object.fromEntries(
  NAME_TYPES.map((type) => [type, reactive(new Map<number, string>())])
) as Record<ChannelNameType, Map<number, string>>
const pending = Object.fromEntries(NAME_TYPES.map((type) => [type, new Set<number>()])) as Record<
  ChannelNameType,
  Set<number>
>
const inflight = Object.fromEntries(NAME_TYPES.map((type) => [type, new Set<number>()])) as Record<
  ChannelNameType,
  Set<number>
>
let flushTimer: ReturnType<typeof setTimeout> | undefined

const flush = async () => {
  flushTimer = undefined
  for (const type of NAME_TYPES) {
    const ids = Array.from(pending[type])
    pending[type].clear()
    for (let start = 0; start < ids.length; start += BATCH_SIZE) {
      const chunk = ids.slice(start, start + BATCH_SIZE)
      chunk.forEach((id) => inflight[type].add(id))
      try {
        const names = (await ChannelCommonApi.getNames(type, chunk)) || {}
        chunk.forEach((id) => {
          // 无权查看或已删除的记录后端不返回，记为编号本身，避免反复请求
          caches[type].set(id, names[id] ?? names[String(id)] ?? `#${id}`)
        })
      } catch {
        chunk.forEach((id) => caches[type].set(id, String(id)))
      } finally {
        chunk.forEach((id) => inflight[type].delete(id))
      }
    }
  }
}

const resolveName = (type: ChannelNameType, id?: number | null): string => {
  if (id === undefined || id === null || (id as any) === '') {
    return ''
  }
  const key = Number(id)
  const cached = caches[type].get(key)
  if (cached !== undefined) {
    return cached
  }
  if (!inflight[type].has(key) && !pending[type].has(key)) {
    pending[type].add(key)
    if (!flushTimer) {
      flushTimer = setTimeout(flush, 20)
    }
  }
  return String(key)
}

const seed = (type: ChannelNameType, rows: { id?: number }[], label: (row: any) => string) => {
  rows.forEach((row) => {
    if (row.id !== undefined && row.id !== null) {
      caches[type].set(row.id, label(row))
    }
  })
}

/** 编辑后名称可能变化：清掉某类缓存，下次显示时重新解析 */
export const invalidateChannelNames = (type?: ChannelNameType) => {
  ;(type ? [type] : NAME_TYPES).forEach((key) => caches[key].clear())
}

// 报价标签按全站统一的万元格式展示结算价，不要直接拼原始数字（W-21）。
// F-01：后端只在「对相关商机是商务关系且持底账能力」时才在标签里拼结算价；
// 无底账权限时标签只有「v版本号」，这里不再用本地预热的 quote 全额覆盖（否则会绕过脱敏）。
const solutionLabel = (item: SolutionVersion) => `v${item.versionNo} · ${item.title ?? ''}`

/**
 * 四期（W-12）：清空名称缓存。
 *
 * <p>这些 Map 是模块级的，退出登录不会消失——下一个人登录后会看到上一个人的
 * 主体/商机名称（甚至总控才看得到的金额）。退出登录时调用一次。
 */
export const clearChannelNameCache = () => {
  for (const type of NAME_TYPES) {
    caches[type].clear()
    pending[type].clear()
    inflight[type].clear()
  }
  if (flushTimer) {
    clearTimeout(flushTimer)
    flushTimer = undefined
  }
}

export const useChannelNames = () => {
  const users = ref<UserVO[]>([])
  const parties = ref<Party[]>([])
  const opportunities = ref<Opportunity[]>([])
  const contracts = ref<Contract[]>([])
  const projects = ref<Project[]>([])
  const solutions = ref<SolutionVersion[]>([])
  const quotes = ref<QuoteVersion[]>([])
  const acceptances = ref<Acceptance[]>([])
  const changes = ref<Change[]>([])
  const receipts = ref<Receipt[]>([])
  const receivablePlans = ref<ReceivablePlan[]>([])

  const firstPage = { pageNo: 1, pageSize: 100 }
  const loadUsers = async () => {
    users.value = await getSimpleUserList()
  }
  const loadParties = async () => {
    parties.value = (await PartyApi.getPartyPage(firstPage)).list
    seed('party', parties.value, (row: Party) => row.name ?? '')
  }
  const loadOpportunities = async () => {
    opportunities.value = (await OpportunityApi.getOpportunityPage(firstPage)).list
    seed('opportunity', opportunities.value, (row: Opportunity) => row.name ?? '')
  }
  const loadContracts = async () => {
    contracts.value = (await ContractApi.getContractPage(firstPage)).list
    seed('contract', contracts.value, (row: Contract) => row.name ?? '')
  }
  const loadProjects = async () => {
    projects.value = (await ProjectApi.getProjectPage(firstPage)).list
    seed('project', projects.value, (row: Project) => row.name ?? '')
  }
  const loadSolutions = async () => {
    solutions.value = (await SolutionVersionApi.getSolutionVersionPage(firstPage)).list
    seed('solution', solutions.value, solutionLabel)
  }
  const loadQuotes = async () => {
    quotes.value = (await QuoteVersionApi.getQuoteVersionPage(firstPage)).list
    // F-01：报价名称只预热「v版本号」，结算价由后端在 /channel/common/names 按本单关系决定是否拼上，
    // 不能在这里用本地拿到的 settlementAmount 覆盖，避免绕过单据关系脱敏。
    seed('quote', quotes.value, (row: QuoteVersion) => `v${row.versionNo}`)
  }
  const loadAcceptances = async () => {
    acceptances.value = (await AcceptanceApi.getAcceptancePage(firstPage)).list
    seed('acceptance', acceptances.value, (row: Acceptance) => row.name ?? '')
  }
  const loadChanges = async () => {
    changes.value = (await ChangeApi.getChangePage(firstPage)).list
    seed('change', changes.value, (row: Change) => row.title ?? '')
  }
  const loadReceipts = async () => {
    receipts.value = (await ReceiptApi.getReceiptPage(firstPage)).list
    seed('receipt', receipts.value, (row: Receipt) => row.code ?? '')
  }
  const loadReceivablePlans = async () => {
    receivablePlans.value = (await ReceivablePlanApi.getReceivablePlanPage(firstPage)).list
    seed('receivable-plan', receivablePlans.value, (row: ReceivablePlan) => row.name ?? '')
  }

  const userName = (id?: number | null) =>
    users.value.find((item) => item.id === id)?.nickname ?? (id ? String(id) : '')
  const partyName = (id?: number | null) => resolveName('party', id)
  const opportunityName = (id?: number | null) => resolveName('opportunity', id)
  const contractName = (id?: number | null) => resolveName('contract', id)
  const projectName = (id?: number | null) => resolveName('project', id)
  const solutionVersionLabel = (id?: number | null) => resolveName('solution', id)
  const quoteVersionLabel = (id?: number | null) => resolveName('quote', id)
  const acceptanceName = (id?: number | null) => resolveName('acceptance', id)
  const changeTitle = (id?: number | null) => resolveName('change', id)
  const receiptCode = (id?: number | null) => resolveName('receipt', id)
  const receivablePlanName = (id?: number | null) => resolveName('receivable-plan', id)

  return {
    users,
    parties,
    opportunities,
    contracts,
    projects,
    solutions,
    quotes,
    acceptances,
    changes,
    receipts,
    receivablePlans,
    loadUsers,
    loadParties,
    loadOpportunities,
    loadContracts,
    loadProjects,
    loadSolutions,
    loadQuotes,
    loadAcceptances,
    loadChanges,
    loadReceipts,
    loadReceivablePlans,
    userName,
    partyName,
    opportunityName,
    contractName,
    projectName,
    solutionVersionLabel,
    quoteVersionLabel,
    acceptanceName,
    changeTitle,
    receiptCode,
    receivablePlanName
  }
}
