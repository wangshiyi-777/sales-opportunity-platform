<template>
  <Drawer :title="dialogTitle" v-model="dialogVisible" width="620">
    <div class="cfg-banner">
      <span class="cfg-banner__icon">
        <ChIcon name="file-text" :size="14" />
      </span>
      <div class="cfg-banner__body">
        <div class="cfg-banner__title">
          {{ formData.kind === 'upstream' ? '上游合同（渠道 → 我方）' : '本方合同（我方 → 渠道）' }}
          <ChBadge :tone="formData.kind === 'upstream' ? 'amber' : 'cobalt'" icon="dot">
            {{ formType === 'update' ? '编辑中' : '新草稿' }}
          </ChBadge>
        </div>
        <div class="cfg-banner__hint">合同金额可先留空，签了再补；留空的金额不计入统计</div>
      </div>
    </div>
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="formLoading"
      class="cfg-form"
    >
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="folder" :size="13" />
          <span>合同基本信息</span>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="folder" :size="13" />所属商机</div>
            <el-form-item prop="opportunityId">
              <OpportunitySelect
                v-model="formData.opportunityId"
                :disabled="formType === 'update'"
                placeholder="搜索并选择商机"
              />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="layers" :size="13" />合同类型</div>
            <el-form-item prop="kind">
              <el-select v-model="formData.kind" :disabled="formType === 'update'" class="!w-full">
                <el-option
                  v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_CONTRACT_KIND)"
                  :key="dict.value"
                  :label="dict.label"
                  :value="dict.value"
                />
              </el-select>
            </el-form-item>
          </div>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="file-text" :size="13" />内部合同编码</div>
            <el-form-item prop="code">
              <el-input v-model="formData.code" aria-label="内部合同编码" placeholder="请输入内部合同编码" />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="file-text" :size="13" />对方合同编号</div>
            <el-form-item prop="externalNo">
              <el-input v-model="formData.externalNo" aria-label="对方合同编号" placeholder="请输入对方合同编号" />
            </el-form-item>
          </div>
        </div>
        <el-form-item prop="name" class="cfg-form__item--block">
          <template #label>合同名称</template>
          <el-input v-model="formData.name" aria-label="合同名称" placeholder="例如：XX 客户 闸口预约系统 采购合同" />
        </el-form-item>
      </section>

      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="users" :size="13" />
          <span>归属与对接</span>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="layers" :size="13" />对应报价版本</div>
            <el-form-item prop="quoteVersionId">
              <QuoteVersionSelect
                v-model="formData.quoteVersionId"
                :opportunity-id="formData.opportunityId"
              />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="building" :size="13" />金额归属渠道</div>
            <el-form-item prop="settlementChannelPartyId">
              <ChannelPartySelect
                v-model="formData.settlementChannelPartyId"
                :opportunity-id="formData.opportunityId"
                role="channel"
                placeholder="直客可留空"
              />
            </el-form-item>
          </div>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="user" :size="13" />合同负责人</div>
            <el-form-item prop="ownerUserId">
              <UserSelect v-model="formData.ownerUserId" />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="alert-circle" :size="13" />合同金额</div>
            <el-form-item prop="amount">
              <el-input v-model="formData.amount" aria-label="合同金额" placeholder="未知可留空，最多两位小数">
                <template #append>元</template>
              </el-input>
              <div v-if="amountWan" class="cfg-form__hint">= {{ amountWan }}</div>
            </el-form-item>
          </div>
        </div>
      </section>

      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="calendar" :size="13" />
          <span>签署与期限</span>
          <span class="ap-form-group__hint">不填日期就不催，填了才进催签提醒</span>
        </div>
        <div class="ap-form-grid-3">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="calendar" :size="13" />预期签署截止</div>
            <el-form-item prop="signDueDate">
              <el-date-picker
                v-model="formData.signDueDate"
                value-format="YYYY-MM-DD"
                type="date"
                placeholder="哪天前要签完"
                class="!w-full cfg-form__date"
              />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="calendar" :size="13" />生效日期</div>
            <el-form-item prop="effectiveDate">
              <el-date-picker
                v-model="formData.effectiveDate"
                value-format="YYYY-MM-DD"
                type="date"
                class="!w-full"
              />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="clock" :size="13" />约定到期日期</div>
            <el-form-item prop="endDate">
              <el-date-picker
                v-model="formData.endDate"
                value-format="YYYY-MM-DD"
                type="date"
                class="!w-full"
              />
            </el-form-item>
          </div>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="clock" :size="13" />按年合同</div>
            <div class="af-cell__body">
              <el-form-item prop="annual">
                <el-checkbox v-model="formData.annual"
                  >年费/续签合同，到期前提醒续签和开票</el-checkbox
                >
              </el-form-item>
            </div>
          </div>
          <div v-if="formData.annual" class="af-cell">
            <div class="af-cell__head"><ChIcon name="coin" :size="13" />年费金额</div>
            <el-form-item prop="annualAmount">
              <el-input v-model="formData.annualAmount" placeholder="每年的费用">
                <template #append>元</template>
              </el-input>
            </el-form-item>
          </div>
        </div>
      </section>

      <!-- E-08：本方合同 + 还没有应收计划时，可按付款比例一键排分期（新建时保存合同后一起落库） -->
      <section
        v-if="formData.kind === 'own' && checkPermi(['channel:receivable-plan:create'])"
        class="ap-form-group"
      >
        <div class="ap-form-group__title">
          <ChIcon name="coin" :size="13" />
          <span>回款分期</span>
          <span class="ap-form-group__hint">合同生效后按模板自动排应收</span>
        </div>
        <ContractInstallmentPlanner
          :contract-amount="formData.amount"
          :has-existing="existingPlanCount > 0"
          @change="onInstallmentsChange"
        />
      </section>

      <section v-if="canCostAccounting && formData.kind === 'own'" class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="coin" :size="13" />
          <span>合同财务要素</span>
          <span class="ap-form-group__hint">默认值会带入开票与应收</span>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="coin" :size="13" />默认税率</div>
            <el-form-item>
              <el-input-number
                v-model="formData.defaultTaxRate"
                :min="0"
                :max="100"
                :precision="2"
              />
              <span class="cfg-form__unit">%</span>
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="file-text" :size="13" />默认票种</div>
            <div class="af-cell__body">
              <el-form-item>
                <el-radio-group v-model="formData.defaultInvoiceType">
                  <el-radio value="special">专票</el-radio>
                  <el-radio value="normal">普票</el-radio>
                </el-radio-group>
              </el-form-item>
            </div>
          </div>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="clock" :size="13" />质保金比例</div>
            <el-form-item>
              <el-input-number
                v-model="formData.warrantyRatio"
                :min="0"
                :max="100"
                :precision="2"
              />
              <span class="cfg-form__unit">%</span>
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="clock" :size="13" />质保期</div>
            <el-form-item>
              <el-input-number v-model="formData.warrantyMonths" :min="0" :precision="0" />
              <span class="cfg-form__unit">月</span>
            </el-form-item>
          </div>
        </div>
      </section>

      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="file-text" :size="13" />
          <span>备注与附件</span>
        </div>
        <el-form-item prop="remark" class="cfg-form__item--block">
          <el-input
            v-model="formData.remark"
            type="textarea"
            :rows="3"
            maxlength="1000"
            show-word-limit
            placeholder="付款节点、特殊条款、谁跟这个合同"
          />
        </el-form-item>
        <div class="cfg-form__files">
          <div class="af-cell__head"><ChIcon name="inbox" :size="13" />合同附件</div>
          <ChannelUploadFile v-model="formData.attachmentFileIds" :limit="10" />
        </div>
      </section>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="formLoading" @click="submitForm">
        {{ formType === 'update' ? '保存修改' : '新增合同' }}
      </el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { useChannelPerm } from '../components/useChannelPerm'
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { ContractApi, Contract } from '@/api/channel/contract'
import OpportunitySelect from '../components/OpportunitySelect.vue'
import ChannelPartySelect from '../components/ChannelPartySelect.vue'
import UserSelect from '../components/UserSelect.vue'
import QuoteVersionSelect from '../components/QuoteVersionSelect.vue'
import ChannelUploadFile from '../components/ChannelUploadFile.vue'
import { formatWan } from '../components/useChannelFormat'
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'
import ContractInstallmentPlanner from './ContractInstallmentPlanner.vue'
import { ContractApplyApi, type InstallmentDraft } from './contractApply'
import { ReceivablePlanApi } from '@/api/channel/receivableplan'
import { checkPermi } from '@/utils/permission'
import { useChannelNames } from '../components/useChannelNames'

defineOptions({ name: 'ChannelContractForm' })
const { t } = useI18n()
const message = useMessage()
const { canCostAccounting } = useChannelPerm()
/** 商机名走全站统一的名字缓存，抽屉抬头「新建合同 · XX」不用再额外请求 */
const { opportunityName: opportunityNameById } = useChannelNames()

const dialogVisible = ref(false)
const formLoading = ref(false)
const formType = ref<'create' | 'update'>('create')
const formRef = ref()
const moneyRule = {
  pattern: /^-?\d{1,16}(\.\d{1,2})?$/,
  message: '请输入金额，最多两位小数',
  trigger: 'blur'
}
type FormModel = Omit<Contract, 'quoteVersionId' | 'settlementChannelPartyId'> & {
  quoteVersionId?: number
  settlementChannelPartyId?: number
}
const formData = ref<FormModel>({ kind: 'own', status: 'draft', currency: 'CNY' })
/** 金额实时换算成「万」，避免用户数位数（25 的表单规范）；口径与全站一致走 formatWan */
const amountWan = computed(() => {
  const raw = formData.value.amount
  const num = Number(raw)
  if (!raw || Number.isNaN(num)) return ''
  return formatWan(num)
})
const formRules = {
  opportunityId: [{ required: true, message: '所属商机不能为空', trigger: 'change' }],
  code: [{ required: true, message: '内部合同编码不能为空', trigger: 'blur' }],
  name: [{ required: true, message: '合同名称不能为空', trigger: 'blur' }],
  kind: [{ required: true, message: '合同类型不能为空', trigger: 'change' }],
  ownerUserId: [{ required: true, message: '合同负责人不能为空', trigger: 'change' }],
  amount: [moneyRule]
}

const resetForm = () => {
  formData.value = { kind: 'own', status: 'draft', currency: 'CNY' }
  formRef.value?.resetFields()
}

/** 分期模板产出的各期（只在本页暂存，保存合同时一起提交） */
const installments = ref<InstallmentDraft[]>([])
const onInstallmentsChange = (rows: InstallmentDraft[]) => {
  installments.value = rows.map((row) => ({ ...row }))
}

/** 这份合同是否已经有应收计划：有就不给再排，避免同一份钱排两遍 */
const existingPlanCount = ref(0)
const loadExistingPlans = async (contractId?: number) => {
  existingPlanCount.value = 0
  if (!contractId) return
  try {
    const page = await ReceivablePlanApi.getReceivablePlanPage({
      pageNo: 1,
      pageSize: 1,
      contractId
    })
    existingPlanCount.value = page?.total ?? (page?.list?.length ? 1 : 0)
  } catch {
    // 查不到就当没有：真正重复时后端还会拦一道
  }
}

/** 标题写「动作 · 对象」：从项目详情发起时直接带上商机名，抽屉抬头看得出挂在哪一单 */
const opportunityName = ref('')
const dialogTitle = computed(() => {
  const action = formType.value === 'create' ? '新建合同' : '编辑合同'
  return opportunityName.value ? `${action} · ${opportunityName.value}` : action
})

const open = async (type: 'create' | 'update', id?: number, defaults?: Record<string, any>) => {
  dialogVisible.value = true
  opportunityName.value = ''
  formType.value = type
  resetForm()
  installments.value = []
  // 从商机详情等上下文发起新增时，预填所属商机/合同等字段
  if (type === 'create' && defaults) Object.assign(formData.value, defaults)
  if (type === 'update' && id) {
    formLoading.value = true
    try {
      const data = await ContractApi.getContract(id)
      formData.value = {
        ...data,
        quoteVersionId: data.quoteVersionId ?? undefined,
        settlementChannelPartyId: data.settlementChannelPartyId ?? undefined
      }
      opportunityName.value = data.opportunityId ? opportunityNameById(data.opportunityId) : ''
      await loadExistingPlans(id)
    } finally {
      formLoading.value = false
    }
  }
}

const emit = defineEmits<{ success: [] }>()
const submitForm = async () => {
  await formRef.value.validate()
  formLoading.value = true
  try {
    const data: Contract = {
      ...formData.value,
      // 首期只支持 CNY：币种不在表单中暴露，提交时兜底固定为 CNY
      currency: formData.value.currency || 'CNY',
      status: formData.value.status || 'draft',
      amount: formData.value.amount === '' ? null : formData.value.amount
    }
    if (formType.value === 'create') {
      // 合同先建，再按选好的分期一次排应收：分期失败不会让合同白建，会明确告诉用户去补
      const result = await ContractApplyApi.createWithInstallments(
        () => ContractApi.createContract(data),
        (created) => Number(created) || undefined,
        installments.value
      )
      message.success(t('common.createSuccess'))
      if (result.error) message.warning(result.error)
      else if (result.installments > 0)
        message.success(`已按模板排好 ${result.installments} 期应收`)
    } else {
      await ContractApi.updateContract(data)
      message.success(t('common.updateSuccess'))
    }
    installments.value = []
    dialogVisible.value = false
    emit('success')
  } finally {
    formLoading.value = false
  }
}
defineExpose({ open })
</script>

<style lang="scss" scoped>
.cfg-banner {
  display: flex;
  gap: 10px;
  align-items: flex-start;
  padding: 10px 12px;
  margin-bottom: 12px;
  background: var(--ap-bg-card, var(--el-fill-color-light));
  border: 0.5px solid var(--ap-line, var(--el-border-color-lighter));
  border-radius: var(--ap-r-group, 8px);
}

.cfg-banner__icon {
  display: inline-flex;
  flex: none;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  color: var(--ap-cobalt, var(--el-color-primary));
  background: var(--ap-cobalt-bg, var(--el-color-primary-light-9));
  border-radius: 999px;
}

.cfg-banner__title {
  display: flex;
  gap: 8px;
  align-items: center;
  font-size: 13px;
  font-weight: 500;
  color: var(--ap-ink-1, var(--el-text-color-primary));
}

.cfg-banner__hint {
  margin-top: 2px;
  font-size: 12px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
}

.cfg-form__item--block {
  margin-bottom: 8px;
}

.cfg-form__hint {
  margin-top: 2px;
  font-size: 11.5px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
  font-variant-numeric: tabular-nums;
}

/* 日期选择：el-date-picker 根节点默认是内联宽，w-full 也只在部分层级生效，这里兜死 */
.cfg-form__date {
  width: 100% !important;
}

.cfg-form__date.el-date-editor {
  width: 100% !important;
}

.cfg-form__unit {
  margin-left: 6px;
  font-size: 12px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
}

.cfg-form__files {
  padding: 2px 0 12px;
}

/* 老版：横幅退回原浅灰提示条，不带走新版圆角与钴蓝图标井 */
html[data-ui-edition='classic'] .cfg-banner {
  background: var(--el-fill-color-light);
  border-color: transparent;
  border-radius: 4px;
}
</style>
