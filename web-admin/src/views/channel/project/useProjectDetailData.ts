import { nextTick, ref, watch, type Ref } from 'vue'
import type { RouteLocationNormalizedLoaded } from 'vue-router'
import {
  OpportunityApi,
  type Opportunity,
  type OpportunityAmountSummary,
  type OpportunityChainStatus
} from '@/api/channel/opportunity'
import { ProjectApi } from '@/api/channel/project'
import { AcceptanceApi, type Acceptance } from '@/api/channel/acceptance'
import { OpportunityPartyApi } from '@/api/channel/opportunityparty'
import { PartyApi } from '@/api/channel/party'
import { EvidenceApi } from '@/api/channel/evidence'
import { checkPermi } from '@/utils/permission'

/**
 * 项目详情取数（从 project/detail.vue 机械抽出）：详情 / 金额汇总 / 合同链路 / 项目状态 / 里程碑 /
 * 合作双方名称，以及上一下单导航、从别页跳进来时落页签与弹表单。请求序号防上/下一单快速切换被旧响应覆盖。
 */
export const useProjectDetailData = (deps: {
  id: Ref<number>
  route: RouteLocationNormalizedLoaded
  bodyRef: Ref<any>
}) => {
  const { id, route, bodyRef } = deps

  const loading = ref(false)
  const opp = ref<Opportunity>()
  /** 这一单当前用户无权查看 */
  const noAccess = ref(false)
  const amounts = ref<OpportunityAmountSummary>()
  const chain = ref<OpportunityChainStatus>()
  /** 合同链路（chain status）是否拉取失败：失败时显示「—/加载失败」，不把空数据当「0 份已签」 */
  const chainFailed = ref(false)
  const projectStatus = ref<string>()
  const projectId = ref<number>()
  const channelName = ref('')
  /** 主渠道编号：用来查「合作几单 / 几天补签 / 几天回款」 */
  const channelPartyId = ref<number>()
  const customerName = ref('')
  const evidenceCount = ref(0)
  const navList = ref<Opportunity[]>([])
  /** 本项目的里程碑（交付阶段条显示当前里程碑与超期） */
  const milestones = ref<Acceptance[]>([])

  /** R7-11：请求序号，防上/下一单快速切换时旧请求迟到覆盖当前单的数据 */
  let loadSeq = 0

  /** 渠道取主渠道，客户取「最终客户」参与方 */
  const resolveNames = async (parties: any[]) => {
    const channelId = opp.value?.primaryChannelPartyId
    const customerParty = parties.find((item) => item.role === 'end_customer')
    const ids = [channelId, customerParty?.partyId].filter(Boolean) as number[]
    const names: Record<number, string> = {}
    await Promise.all(
      ids.map(async (partyId) => {
        try {
          const party = await PartyApi.getParty(partyId)
          names[partyId] = party?.name ?? ''
        } catch {
          names[partyId] = ''
        }
      })
    )
    channelPartyId.value = channelId ?? undefined
    channelName.value = channelId ? names[channelId] || '未指定渠道' : '未指定渠道'
    customerName.value = customerParty ? names[customerParty.partyId] || '' : ''
  }

  const load = async () => {
    if (!id.value) {
      return
    }
    const seq = ++loadSeq
    loading.value = true
    chainFailed.value = false
    try {
      // 先看这一单能不能看：无权时 /get 返回空对象（不报错），旧实现照样并发打金额 / 链路等接口，
      // 每个都 403 刷红，页面还渲染一张全是「—」的空壳（e2e-full bug 清扫 A）
      const detail = await OpportunityApi.getOpportunity(id.value)
      if (seq !== loadSeq) return
      if (!detail?.id) {
        noAccess.value = true
        opp.value = undefined
        return
      }
      noAccess.value = false
      const [summary, chainList, projects, parties, evidence] = await Promise.all([
        OpportunityApi.getAmountSummary(id.value).catch(() => undefined),
        OpportunityApi.getChainStatus([id.value]).catch(() => {
          // 合同链路拉取失败：标记出来，页面上按「—/加载失败」显示，不冒充 0 份已签
          chainFailed.value = true
          return []
        }),
        ProjectApi.getProjectPage({
          pageNo: 1,
          pageSize: 1,
          opportunityId: id.value
        }).catch(() => ({
          list: []
        })),
        // 参与方 / 价格凭证各自有独立权限码，没权的人不要打这两枪（会在每个详情页刷 403）
        checkPermi(['channel:opportunity-party:query'])
          ? OpportunityPartyApi.getOpportunityPartyPage({
              pageNo: 1,
              pageSize: 50,
              opportunityId: id.value
            }).catch(() => ({ list: [] }))
          : Promise.resolve({ list: [] }),
        checkPermi(['channel:debt:query'])
          ? EvidenceApi.list(id.value).catch(() => [])
          : Promise.resolve([])
      ])
      // 已被更新的切换发起，丢弃这次迟到的结果
      if (seq !== loadSeq) return
      opp.value = detail
      amounts.value = summary
      chain.value = chainList?.[0]
      projectStatus.value = projects?.list?.[0]?.status
      evidenceCount.value = Array.isArray(evidence) ? evidence.length : 0
      projectId.value = projects?.list?.[0]?.id
      const milestoneList =
        projectId.value && checkPermi(['channel:acceptance:query'])
          ? ((await AcceptanceApi.listByProject(projectId.value).catch(() => [])) ?? [])
          : []
      if (seq !== loadSeq) return
      milestones.value = milestoneList
      await resolveNames(parties?.list ?? [])
    } finally {
      if (seq === loadSeq) loading.value = false
    }
  }

  /** 上一个 / 下一个：按项目列表的顺序走 */
  const loadNav = async () => {
    try {
      const board = await ProjectApi.getBoard({ tab: 'all', pageNo: 1, pageSize: 200 })
      navList.value = (board.rows ?? []).map((row) => ({
        id: row.opportunityId,
        name: row.name,
        stage: row.stage
      }))
    } catch {
      navList.value = []
    }
  }

  const reload = () => load()

  /**
   * 从别的页面跳进来时可能带了「直接落到某个页签 / 直接弹某个表单」：
   * 旧「商机详情」抽屉支持 open(row, tab, action)，改成整页跳转后用 query 传过来。
   */
  const applyJump = async () => {
    const tab = route.query.tab as string | undefined
    const action = route.query.action as 'followup' | 'receipt' | undefined
    if (!tab && !action) return
    await nextTick()
    bodyRef.value?.open({ id: id.value, name: opp.value?.name }, tab, action)
  }

  watch(id, async () => {
    await load()
    await applyJump()
  })

  return {
    noAccess,
    loading,
    opp,
    amounts,
    chain,
    chainFailed,
    projectStatus,
    projectId,
    channelName,
    channelPartyId,
    customerName,
    evidenceCount,
    navList,
    milestones,
    load,
    loadNav,
    reload,
    applyJump
  }
}
