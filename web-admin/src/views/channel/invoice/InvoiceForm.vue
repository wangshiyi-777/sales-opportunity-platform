<template>
  <Drawer
    :title="formType === 'create' ? '登记待开票' : '修改待开票'"
    v-model="dialogVisible"
    width="600"
  >
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="formLoading"
      class="inf-form"
    >
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="file-text" :size="13" />
          <span>开哪张票</span>
          <span class="ap-form-group__hint">
            <ChBadge v-if="amountWan" tone="cobalt" icon="coin">{{ amountWan }}</ChBadge>
          </span>
        </div>
        <div class="ap-form-grid-2">
          <div v-if="!fixedPlan" class="af-cell">
            <div class="af-cell__head"><ChIcon name="file-text" :size="13" />本方合同</div>
            <el-form-item required>
              <ContractSelect v-model="formData.contractId" :disabled="formType === 'update'" />
            </el-form-item>
          </div>
          <div v-if="fixedPlan" class="af-cell">
            <div class="af-cell__head"><ChIcon name="layers" :size="13" />应收计划</div>
            <el-form-item>
              <ReceivablePlanSelect
                v-model="formData.receivablePlanId"
                disabled
                :contract-id="formData.contractId"
              />
            </el-form-item>
          </div>
          <div v-else class="af-cell">
            <div class="af-cell__head"><ChIcon name="layers" :size="13" />分摊方式</div>
            <div class="af-cell__body">
              <el-form-item>
                <el-radio-group v-model="allocationMode">
                  <el-radio value="auto">按期次顺位</el-radio>
                  <el-radio value="manual">手动分摊</el-radio>
                </el-radio-group>
              </el-form-item>
            </div>
          </div>
        </div>
        <div v-if="!fixedPlan && allocationMode === 'manual'" class="inf-allocate">
          <div class="inf-allocate__head">
            <span class="af-cell__head"><ChIcon name="layers" :size="13" />分摊到哪几期</span>
            <button
              type="button"
              class="inf-allocate__add"
              @click="allocations.push({ amount: '' })"
            >
              <ChIcon name="plus" :size="12" />
              添加分摊期次
            </button>
          </div>
          <div v-for="(allocation, index) in allocations" :key="index" class="inf-allocate__row">
            <span class="inf-allocate__no">{{ index + 1 }}</span>
            <ReceivablePlanSelect
              v-model="allocation.receivablePlanId"
              :contract-id="formData.contractId"
              class="inf-allocate__plan"
            />
            <el-input v-model="allocation.amount" placeholder="金额" class="inf-allocate__amount">
              <template #append>元</template>
            </el-input>
            <button
              type="button"
              class="inf-allocate__remove"
              title="移除这一期"
              @click="allocations.splice(index, 1)"
            >
              <ChIcon name="close" :size="13" />
            </button>
          </div>
          <div v-if="!allocations.length" class="inf-allocate__empty">
            还没分期，点右上「添加分摊期次」，或切回「按期次顺位」自动摊
          </div>
        </div>
      </section>

      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="coin" :size="13" />
          <span>票面信息</span>
          <span class="ap-form-group__hint">金额按价税合计填</span>
        </div>
        <div class="ap-form-grid-3">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="file-text" :size="13" />发票类型</div>
            <div class="af-cell__body">
              <el-form-item prop="invoiceType">
                <el-radio-group v-model="formData.invoiceType">
                  <el-radio
                    v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_INVOICE_TYPE)"
                    :key="dict.value"
                    :value="dict.value"
                  >
                    {{ dict.label }}
                  </el-radio>
                </el-radio-group>
              </el-form-item>
            </div>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="coin" :size="13" />开票金额</div>
            <el-form-item prop="amount">
              <el-input v-model="formData.amount" placeholder="价税合计，最多两位小数">
                <template #append>元</template>
              </el-input>
              <div v-if="amountWan" class="inf-form__hint">= {{ amountWan }}</div>
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="sliders" :size="13" />税率</div>
            <el-form-item prop="taxRate">
              <el-input v-model="formData.taxRate" placeholder="如 6，可不填">
                <template #append>%</template>
              </el-input>
            </el-form-item>
          </div>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="building" :size="13" />购方主体</div>
            <el-form-item prop="buyerPartyId">
              <PartySelect v-model="formData.buyerPartyId" placeholder="默认取应收计划的付款方" />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="user" :size="13" />开票负责人</div>
            <el-form-item prop="ownerUserId">
              <UserSelect v-model="formData.ownerUserId" />
            </el-form-item>
          </div>
        </div>
        <el-form-item prop="remark" class="inf-form__item--block">
          <el-input
            v-model="formData.remark"
            type="textarea"
            :rows="2"
            maxlength="500"
            show-word-limit
            placeholder="开票内容、抬头说明等"
          />
        </el-form-item>
      </section>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="formLoading" @click="submitForm">
        {{ formType === 'update' ? '保存修改' : '登记待开票' }}
      </el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { DICT_TYPE, getStrDictOptions } from '@/utils/dict'
import { InvoiceApi, Invoice, type InvoiceAllocation } from '@/api/channel/invoice'
import { ReceivablePlanApi } from '@/api/channel/receivableplan'
import { ContractApi } from '@/api/channel/contract'
import ContractSelect from '../components/ContractSelect.vue'
import { useUserStore } from '@/store/modules/user'
import ReceivablePlanSelect from '../components/ReceivablePlanSelect.vue'
import PartySelect from '../components/PartySelect.vue'
import UserSelect from '../components/UserSelect.vue'
import { formatWan } from '../components/useChannelFormat'
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'
import { generateUUID } from '@/utils'

defineOptions({ name: 'ChannelInvoiceForm' })

const message = useMessage()
const dialogVisible = ref(false)
const formLoading = ref(false)
const formType = ref<'create' | 'update'>('create')
const fixedPlan = ref(false)
const formRef = ref()
const allocationMode = ref<'auto' | 'manual'>('auto')
const allocations = ref<{ receivablePlanId?: number; amount: number | string }[]>([])
const formData = ref<Invoice>({ invoiceType: 'normal' })
/** 金额实时换算成「万」，避免用户数位数（25 的表单规范）；口径与全站一致走 formatWan */
const amountWan = computed(() => {
  const raw = formData.value.amount
  const num = Number(raw)
  if (!raw || Number.isNaN(num)) return ''
  return formatWan(num)
})
const MONEY = /^\d{1,16}(\.\d{1,2})?$/
const formRules = {
  invoiceType: [{ required: true, message: '请选择发票类型', trigger: 'change' }],
  amount: [
    { required: true, message: '请输入开票金额', trigger: 'blur' },
    { pattern: MONEY, message: '金额须为正数，最多两位小数', trigger: 'blur' }
  ],
  taxRate: [{ pattern: /^\d{1,3}(\.\d{1,2})?$/, message: '税率格式不正确', trigger: 'blur' }],
  ownerUserId: [{ required: true, message: '请选择开票负责人', trigger: 'change' }]
}

watch(
  () => formData.value.contractId,
  async (id) => {
    if (!id || formType.value !== 'create') return
    allocations.value = []
    const contract = await ContractApi.getContract(id)
    if (formData.value.contractId === id && contract) {
      formData.value.invoiceType = contract.defaultInvoiceType ?? 'special'
      formData.value.taxRate = contract.defaultTaxRate ?? 6
    }
  }
)

/** 本次填写的幂等键：按次生成，避免每次提交现生成导致重复草稿 */
let invoiceKey = 'invoice-' + generateUUID()

const open = async (type: 'create' | 'update', id?: number, defaults?: Partial<Invoice>) => {
  // 新开一次 = 一张新票；换新键，避免沿用上一次
  invoiceKey = 'invoice-' + generateUUID()
  dialogVisible.value = true
  formType.value = type
  fixedPlan.value = !!defaults?.receivablePlanId
  allocationMode.value = 'auto'
  allocations.value = []
  formData.value = {
    invoiceType: 'special',
    taxRate: 6,
    ownerUserId: useUserStore().getUser.id,
    // 打开表单时生成、提交时复用：连点或超时重试只建一张发票草稿
    requestKey: invoiceKey,
    ...(defaults ?? {})
  }
  nextTick(() => formRef.value?.clearValidate())
  if (fixedPlan.value && defaults?.receivablePlanId && !defaults.contractId) {
    const plan = await ReceivablePlanApi.getReceivablePlan(defaults.receivablePlanId)
    formData.value.contractId = plan?.contractId
    formData.value.buyerPartyId = plan?.payerPartyId ?? undefined
  }
  if (type === 'update' && id) {
    formLoading.value = true
    try {
      formData.value = await InvoiceApi.getInvoice(id)
      allocations.value = await InvoiceApi.allocations(id)
      allocationMode.value = allocations.value.length ? 'manual' : 'auto'
    } finally {
      formLoading.value = false
    }
  }
}

const emit = defineEmits<{ success: [] }>()
const submitForm = async () => {
  await formRef.value.validate()
  if (!formData.value.contractId && !formData.value.receivablePlanId)
    return message.warning('请选择本方合同')
  if (
    !fixedPlan.value &&
    allocationMode.value === 'manual' &&
    (!allocations.value.length ||
      allocations.value.some((item) => !item.receivablePlanId || !(Number(item.amount) > 0)))
  ) {
    return message.warning('请填写分摊期次及金额')
  }
  formLoading.value = true
  try {
    await InvoiceApi.saveDraft({
      ...formData.value,
      receivablePlanId: fixedPlan.value ? formData.value.receivablePlanId : undefined,
      allocations:
        !fixedPlan.value && allocationMode.value === 'manual'
          ? (allocations.value as InvoiceAllocation[])
          : undefined,
      taxRate: formData.value.taxRate === '' ? undefined : formData.value.taxRate
    })
    message.success('已登记待开票')
    dialogVisible.value = false
    emit('success')
  } finally {
    formLoading.value = false
  }
}
defineExpose({ open })
</script>

<style lang="scss" scoped>
.inf-form__hint {
  margin-top: 2px;
  font-size: 11.5px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
  font-variant-numeric: tabular-nums;
}

.inf-form__item--block {
  margin-bottom: 8px;
}

.inf-allocate {
  padding: 4px 0 12px;

  &__head {
    display: flex;
    gap: 8px;
    align-items: center;
    padding: 2px 0 6px;
    border-top: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));
  }

  &__add {
    display: inline-flex;
    gap: 4px;
    align-items: center;
    height: 24px;
    padding: 0 10px;
    margin-left: auto;
    font-size: 12px;
    color: var(--ap-cobalt, var(--el-color-primary));
    cursor: pointer;
    background: var(--ap-cobalt-bg, var(--el-color-primary-light-9));
    border: 0.5px solid var(--ap-cobalt-bd, var(--el-color-primary-light-7));
    border-radius: 999px;
  }

  &__row {
    display: flex;
    gap: 8px;
    align-items: center;
    padding: 5px 0;
    border-top: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));
  }

  &__no {
    flex: none;
    width: 18px;
    font-size: 11.5px;
    color: var(--ap-ink-3, var(--el-text-color-secondary));
    text-align: center;
    font-variant-numeric: tabular-nums;
  }

  &__plan {
    flex: 1;
    min-width: 0;
  }

  &__amount {
    flex: none;
    width: 168px;
  }

  &__remove {
    display: inline-flex;
    flex: none;
    align-items: center;
    justify-content: center;
    width: 22px;
    height: 22px;
    color: var(--ap-ink-3, var(--el-text-color-secondary));
    cursor: pointer;
    background: transparent;
    border: 0.5px solid transparent;
    border-radius: 999px;

    &:hover {
      color: var(--ap-ruby, var(--el-color-danger));
      background: var(--ap-ruby-bg, var(--el-color-danger-light-9));
      border-color: var(--ap-ruby-bd, var(--el-color-danger-light-7));
    }
  }

  &__empty {
    padding: 8px 0;
    font-size: 12px;
    color: var(--ap-ink-3, var(--el-text-color-secondary));
  }
}

/* 老版：分摊行退回朴素排版 */
html[data-ui-edition='classic'] .inf-allocate__add {
  height: auto;
  color: var(--el-color-primary);
  background: transparent;
  border: 0;
}
</style>
