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

/**
 * 渠道业务外键名称解析：把列表中的外键 ID 解析为业务名称展示。
 * 各页面按需调用 loadXxx() 预加载，避免一次性拉取全部数据。
 */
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

  const loadUsers = async () => {
    users.value = await getSimpleUserList()
  }
  const loadParties = async () => {
    parties.value = (await PartyApi.getPartyPage({ pageNo: 1, pageSize: 100 })).list
  }
  const loadOpportunities = async () => {
    opportunities.value = (
      await OpportunityApi.getOpportunityPage({ pageNo: 1, pageSize: 100 })
    ).list
  }
  const loadContracts = async () => {
    contracts.value = (await ContractApi.getContractPage({ pageNo: 1, pageSize: 100 })).list
  }
  const loadProjects = async () => {
    projects.value = (await ProjectApi.getProjectPage({ pageNo: 1, pageSize: 100 })).list
  }
  const loadSolutions = async () => {
    solutions.value = (
      await SolutionVersionApi.getSolutionVersionPage({ pageNo: 1, pageSize: 100 })
    ).list
  }
  const loadQuotes = async () => {
    quotes.value = (await QuoteVersionApi.getQuoteVersionPage({ pageNo: 1, pageSize: 100 })).list
  }
  const loadAcceptances = async () => {
    acceptances.value = (await AcceptanceApi.getAcceptancePage({ pageNo: 1, pageSize: 100 })).list
  }
  const loadChanges = async () => {
    changes.value = (await ChangeApi.getChangePage({ pageNo: 1, pageSize: 100 })).list
  }
  const loadReceipts = async () => {
    receipts.value = (await ReceiptApi.getReceiptPage({ pageNo: 1, pageSize: 100 })).list
  }
  const loadReceivablePlans = async () => {
    receivablePlans.value = (
      await ReceivablePlanApi.getReceivablePlanPage({ pageNo: 1, pageSize: 100 })
    ).list
  }

  const userName = (id?: number | null) =>
    users.value.find((item) => item.id === id)?.nickname ?? (id ? String(id) : '')
  const partyName = (id?: number | null) =>
    parties.value.find((item) => item.id === id)?.name ?? (id ? String(id) : '')
  const opportunityName = (id?: number | null) =>
    opportunities.value.find((item) => item.id === id)?.name ?? (id ? String(id) : '')
  const contractName = (id?: number | null) =>
    contracts.value.find((item) => item.id === id)?.name ?? (id ? String(id) : '')
  const projectName = (id?: number | null) =>
    projects.value.find((item) => item.id === id)?.name ?? (id ? String(id) : '')
  const solutionVersionLabel = (id?: number | null) => {
    const item = solutions.value.find((version) => version.id === id)
    return item ? `v${item.versionNo} · ${item.title ?? ''}` : id ? String(id) : ''
  }
  const quoteVersionLabel = (id?: number | null) => {
    const item = quotes.value.find((version) => version.id === id)
    return item
      ? `v${item.versionNo} · 结算${item.channelSettlementAmount ?? '-'}`
      : id
        ? String(id)
        : ''
  }
  const acceptanceName = (id?: number | null) =>
    acceptances.value.find((item) => item.id === id)?.name ?? (id ? String(id) : '')
  const changeTitle = (id?: number | null) =>
    changes.value.find((item) => item.id === id)?.title ?? (id ? String(id) : '')
  const receiptCode = (id?: number | null) =>
    receipts.value.find((item) => item.id === id)?.code ?? (id ? String(id) : '')
  const receivablePlanName = (id?: number | null) =>
    receivablePlans.value.find((item) => item.id === id)?.name ?? (id ? String(id) : '')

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
