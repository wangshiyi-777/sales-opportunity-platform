import { ref } from 'vue'
import { generateUUID } from '@/utils'
import { DebtApi } from '@/api/channel/debt'
import { DebtPromiseApi, type DebtPromise } from '@/api/channel/debtpromise'
import { PartyRuleApi, type PartyRule, PARTY_RULE_TYPES } from '@/api/channel/partyrule'

/**
 * 渠道账的写操作（从 ledger/index.vue 机械抽出）：还款承诺、合作底线规则、登记还款三个表单与提交。
 * 选中渠道、刷新函数由外部传入；幂等键、提示文案与校验口径保持一致。
 */
export const useLedgerActions = (deps: {
  message: ReturnType<typeof useMessage>
  selectedId: { value?: number }
  reload: () => Promise<void>
}) => {
  const { message, selectedId, reload } = deps

  // ---------------------------------------------------------------- 还款承诺 / 合作底线

  const promiseVisible = ref(false)
  const promiseSaving = ref(false)
  const promiseForm = reactive({ amount: '', promisedDate: '', contactName: '', remark: '' })

  const openPromise = () => {
    promiseForm.amount = ''
    promiseForm.promisedDate = today()
    promiseForm.contactName = ''
    promiseForm.remark = ''
    promiseVisible.value = true
  }

  const submitPromise = async () => {
    const amount = Number(String(promiseForm.amount).replace(/,/g, ''))
    if (!amount || amount <= 0) {
      message.warning('请填承诺金额')
      return
    }
    promiseSaving.value = true
    try {
      await DebtPromiseApi.create({
        channelPartyId: selectedId.value,
        amount,
        promisedDate: promiseForm.promisedDate,
        contactName: promiseForm.contactName,
        remark: promiseForm.remark
      } as DebtPromise)
      message.success('已登记承诺')
      promiseVisible.value = false
      await reload()
    } finally {
      promiseSaving.value = false
    }
  }

  const ruleVisible = ref(false)
  const ruleSaving = ref(false)
  const ruleForm = reactive({
    ruleType: 'agreed_cost_floor' as PartyRule['ruleType'],
    threshold: '',
    remark: ''
  })
  const ruleUnit = computed(
    () => PARTY_RULE_TYPES.find((item) => item.value === ruleForm.ruleType)?.unit ?? 'amount'
  )

  const openRule = () => {
    ruleForm.ruleType = 'agreed_cost_floor'
    ruleForm.threshold = ''
    ruleForm.remark = ''
    ruleVisible.value = true
  }

  const submitRule = async () => {
    const raw = Number(String(ruleForm.threshold).replace(/,/g, ''))
    if (!raw || raw < 0) {
      message.warning('请填大于等于 0 的阈值')
      return
    }
    ruleSaving.value = true
    try {
      await PartyRuleApi.create({
        channelPartyId: selectedId.value,
        ruleType: ruleForm.ruleType,
        threshold: ruleUnit.value === 'ratio' ? raw / 100 : raw,
        enabled: true,
        remark: ruleForm.remark
      })
      message.success('已保存底线规则')
      ruleVisible.value = false
      await reload()
    } finally {
      ruleSaving.value = false
    }
  }

  // ---------------------------------------------------------------- 还款

  const repayVisible = ref(false)
  const repaySaving = ref(false)
  const repayForm = reactive({
    amount: '',
    repayKind: 'cash' as 'cash' | 'offset',
    offsetOpportunityId: undefined as number | undefined,
    repaidDate: '',
    remark: '',
    // 四期（B-4）：还款登记必须带幂等键，打开表单时生成一次，重试复用
    requestKey: ''
  })

  const today = () => {
    const date = new Date()
    return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
  }

  const openRepay = () => {
    repayForm.amount = ''
    repayForm.repayKind = 'cash'
    repayForm.offsetOpportunityId = undefined
    repayForm.repaidDate = today()
    repayForm.remark = ''
    repayForm.requestKey = 'debt-' + generateUUID()
    repayVisible.value = true
  }

  const submitRepay = async () => {
    const amount = Number(String(repayForm.amount).replace(/,/g, ''))
    if (!amount || amount <= 0) {
      message.warning('请填还款金额')
      return
    }
    if (repayForm.repayKind === 'offset' && !repayForm.offsetOpportunityId) {
      message.warning('项目抵债要选抵哪个项目')
      return
    }
    repaySaving.value = true
    try {
      await DebtApi.createRepayment({
        channelPartyId: selectedId.value,
        amount,
        repaidDate: repayForm.repaidDate,
        repayKind: repayForm.repayKind,
        offsetOpportunityId:
          repayForm.repayKind === 'offset' ? repayForm.offsetOpportunityId : undefined,
        remark: repayForm.remark,
        requestKey: repayForm.requestKey
      })
      message.success('已登记还款')
      repayVisible.value = false
      await reload()
    } finally {
      repaySaving.value = false
    }
  }

  return {
    promiseVisible,
    promiseSaving,
    promiseForm,
    openPromise,
    submitPromise,
    ruleVisible,
    ruleSaving,
    ruleForm,
    ruleUnit,
    openRule,
    submitRule,
    repayVisible,
    repaySaving,
    repayForm,
    today,
    openRepay,
    submitRepay
  }
}
