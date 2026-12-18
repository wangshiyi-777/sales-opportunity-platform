import { reactive, ref, computed, provide, type Ref, type InjectionKey } from 'vue'
import { OpportunityApi } from '@/api/channel/opportunity'
import { formatWan } from '../components/useChannelFormat'

/**
 * 「价格与结算」分组的表单与保存逻辑（从 EvidenceDialog.vue 机械抽出，口径保持一致）。
 * 成本价 / 约定价 / 结算方式 / 回款通道 同一抽屉里维护，保存后回写原值并通知父组件刷新。
 */
export const useEvidencePrice = (opportunityId: Ref<number | undefined>, onSaved: () => void) => {
  const message = useMessage()
  const priceSaving = ref(false)
  const lockVersion = ref(0)
  const text = (value: unknown) => (value === null || value === undefined ? '' : String(value))

  const priceForm = reactive<{
    costPrice: string
    agreedPrice: string
    settlementMethod?: string | null
    collectionPartyId?: number | null
  }>({ costPrice: '', agreedPrice: '' })

  const priceOriginal = reactive<{
    costPrice: string
    agreedPrice: string
    settlementMethod?: string | null
    collectionPartyId?: number | null
  }>({ costPrice: '', agreedPrice: '' })

  /** 金额实时换算成「万」，避免用户数位数（25 的表单规范） */
  const costWan = computed(() => {
    const raw = priceForm.costPrice
    const num = Number(raw)
    if (!raw || Number.isNaN(num)) return ''
    return formatWan(num)
  })

  const parsePrice = (value: string) => {
    const raw = String(value ?? '')
      .replace(/,/g, '')
      .trim()
    if (!raw) return null
    const n = Number(raw)
    return Number.isNaN(n) || n < 0 ? undefined : n
  }

  const savePrice = async () => {
    const costPrice = parsePrice(priceForm.costPrice)
    const agreedPrice = parsePrice(priceForm.agreedPrice)
    if (costPrice === undefined || agreedPrice === undefined) {
      message.warning('价格需为不小于 0 的数字')
      return
    }
    const pricesChanged =
      parsePrice(priceOriginal.costPrice) !== costPrice ||
      parsePrice(priceOriginal.agreedPrice) !== agreedPrice
    const settlementChanged =
      (priceOriginal.settlementMethod ?? null) !== (priceForm.settlementMethod ?? null) ||
      (priceOriginal.collectionPartyId ?? null) !== (priceForm.collectionPartyId ?? null)
    priceSaving.value = true
    try {
      let version = lockVersion.value
      if (pricesChanged) {
        await OpportunityApi.updatePrices({
          id: opportunityId.value!,
          lockVersion: version,
          costPrice,
          agreedPrice
        })
        version++
      }
      if (settlementChanged) {
        await OpportunityApi.updateSettlement({
          id: opportunityId.value!,
          lockVersion: version,
          settlementMethod: priceForm.settlementMethod || null,
          collectionPartyId: priceForm.collectionPartyId || null
        })
      }
      message.success('已保存')
      priceOriginal.costPrice = text(costPrice)
      priceOriginal.agreedPrice = text(agreedPrice)
      priceOriginal.settlementMethod = priceForm.settlementMethod ?? null
      priceOriginal.collectionPartyId = priceForm.collectionPartyId ?? null
      onSaved()
    } finally {
      priceSaving.value = false
    }
  }

  /** 打开抽屉时用商机上的现值填充表单与原值（父组件调用） */
  const fillPrice = (source: {
    costPrice?: number | null
    agreedPrice?: number | null
    settlementMethod?: string | null
    collectionPartyId?: number | null
    lockVersion?: number
  }) => {
    priceForm.costPrice = text(source.costPrice)
    priceForm.agreedPrice = text(source.agreedPrice)
    priceForm.settlementMethod = source.settlementMethod ?? null
    priceForm.collectionPartyId = source.collectionPartyId ?? null
    priceOriginal.costPrice = priceForm.costPrice
    priceOriginal.agreedPrice = priceForm.agreedPrice
    priceOriginal.settlementMethod = priceForm.settlementMethod
    priceOriginal.collectionPartyId = priceForm.collectionPartyId
    lockVersion.value = source.lockVersion ?? 0
  }

  return { priceSaving, costWan, priceForm, priceOriginal, savePrice, fillPrice }
}

export type EvidencePriceContext = ReturnType<typeof useEvidencePrice>

/** 用 injection key 把价格分组的状态交给子组件 EvidencePriceSection 渲染 */
export const EVIDENCE_PRICE_KEY: InjectionKey<EvidencePriceContext> = Symbol('env-evidence-price')

/** 父组件里调用：palette 里 provide 后，子组件 inject 即可拿到同一份状态 */
export const provideEvidencePrice = (ctx: EvidencePriceContext) => {
  provide(EVIDENCE_PRICE_KEY, ctx)
}
