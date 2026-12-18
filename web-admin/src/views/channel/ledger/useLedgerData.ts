import { onMounted, ref } from 'vue'
import { DebtApi, type DebtOverview } from '@/api/channel/debt'
import { DebtPromiseApi, type DebtPromise } from '@/api/channel/debtpromise'
import { StatementApi, type Statement } from '@/api/channel/statement'
import { PartyApi, type Party } from '@/api/channel/party'
import { PartyContactApi, type PartyContact } from '@/api/channel/partycontact'
import { PartyRuleApi, type PartyRule } from '@/api/channel/partyrule'
import { PartyHealthApi, type PartyHealth } from '@/api/channel/partyhealth'

/**
 * 渠道账取数（从 ledger/index.vue 机械抽出）：一次 overview 取回欠款明细 / 还款 / 通道费 / 催款 /
 * 账龄 / 健康度，对账单 / 联系人 / 合作底线另取。请求序号保证快速切渠道时不被旧响应覆盖。
 */
export const useLedgerData = (selectedId: { value?: number }) => {
  const firstLoading = ref(true)
  const overview = ref<DebtOverview>()
  const parties = ref<Party[]>([])
  const healthList = ref<PartyHealth[]>([])
  const promises = ref<DebtPromise[]>([])
  const statements = ref<Statement[]>([])
  const contacts = ref<PartyContact[]>([])
  const rules = ref<PartyRule[]>([])
  const retained = ref<any>()

  /**
   * 四期（W-5）：请求序号。
   *
   * <p>快速切渠道时，先发的请求可能后返回，把新渠道的账目覆盖成旧渠道的——
   * 侧栏高亮是 B，右边却是 A 的账。每次 load 递增序号，返回时不是最新一次就直接丢弃。
   */
  let loadSeq = 0

  const load = async () => {
    const seq = ++loadSeq
    const channelPartyId = selectedId.value
    const [detail, promiseList, statementList, contactPage, ruleList, retainedLedger] =
      await Promise.all([
        DebtApi.overview(channelPartyId),
        DebtPromiseApi.list({ channelPartyId }).catch(() => []),
        channelPartyId
          ? StatementApi.list(channelPartyId).catch(() => [])
          : Promise.resolve([] as Statement[]),
        channelPartyId
          ? PartyContactApi.getPartyContactPage({
              pageNo: 1,
              pageSize: 50,
              partyId: channelPartyId
            }).catch(() => ({ list: [] }))
          : Promise.resolve({ list: [] }),
        channelPartyId ? PartyRuleApi.list(channelPartyId).catch(() => []) : Promise.resolve([]),
        channelPartyId
          ? DebtApi.retained(channelPartyId).catch(() => undefined)
          : Promise.resolve(undefined)
      ])
    // 不是最后一次请求的结果就丢掉（切渠道 / 刷新时都会走到这里）
    if (seq !== loadSeq) return
    overview.value = detail
    promises.value = promiseList ?? []
    statements.value = statementList ?? []
    contacts.value = contactPage?.list ?? []
    rules.value = ruleList ?? []
    retained.value = retainedLedger
  }

  const reload = async () => {
    await load()
  }

  const loadStatic = async () => {
    const [partyPage, health] = await Promise.all([
      PartyApi.getPartyPage({ pageNo: 1, pageSize: 200 }).catch(() => ({ list: [] })),
      PartyHealthApi.list().catch(() => [])
    ])
    parties.value = partyPage?.list ?? []
    healthList.value = health ?? []
  }

  onMounted(async () => {
    try {
      await loadStatic()
      const detail = await DebtApi.overview()
      overview.value = detail
      const first = detail?.channels?.[0]?.channelPartyId
      if (first != null) {
        selectedId.value = first
        await load()
      }
    } finally {
      firstLoading.value = false
    }
  })

  return {
    firstLoading,
    overview,
    parties,
    healthList,
    promises,
    statements,
    contacts,
    rules,
    retained,
    load,
    reload
  }
}
