<template>
  <Drawer :title="dialogTitle" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="formLoading"
    >
      <el-divider content-position="left">基本信息</el-divider>
      <el-form-item label="所属商机" prop="opportunityId">
        <OpportunitySelect
          v-model="formData.opportunityId"
          :disabled="formType === 'update'"
          placeholder="搜索并选择商机"
        />
      </el-form-item>
      <el-form-item label="内部合同编码" prop="code">
        <el-input v-model="formData.code" placeholder="请输入内部合同编码" />
      </el-form-item>
      <el-form-item label="合同名称" prop="name">
        <el-input v-model="formData.name" placeholder="请输入合同名称" />
      </el-form-item>
      <el-form-item label="合同类型" prop="kind">
        <el-select v-model="formData.kind" :disabled="formType === 'update'" class="!w-full">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_CONTRACT_KIND)"
            :key="dict.value"
            :label="dict.label"
            :value="dict.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="对方合同编号" prop="externalNo">
        <el-input v-model="formData.externalNo" placeholder="请输入对方合同编号" />
      </el-form-item>
      <el-form-item label="对应报价版本" prop="quoteVersionId">
        <QuoteVersionSelect
          v-model="formData.quoteVersionId"
          :opportunity-id="formData.opportunityId"
        />
      </el-form-item>
      <el-form-item label="金额归属渠道" prop="settlementChannelPartyId">
        <ChannelPartySelect
          v-model="formData.settlementChannelPartyId"
          :opportunity-id="formData.opportunityId"
          role="channel"
          placeholder="直客可留空"
        />
      </el-form-item>
      <el-form-item label="合同负责人" prop="ownerUserId">
        <UserSelect v-model="formData.ownerUserId" />
      </el-form-item>
      <el-divider content-position="left">金额与期限</el-divider>
      <el-form-item label="基础合同总额" prop="amount">
        <el-input v-model="formData.amount" placeholder="未知可留空，最多两位小数">
          <template #append>元</template>
        </el-input>
        <div v-if="amountWan" class="mt-2px text-12px text-[#5C6066]">= {{ amountWan }}</div>
      </el-form-item>
      <el-form-item label="预期签署截止" prop="signDueDate">
        <el-date-picker
          v-model="formData.signDueDate"
          value-format="YYYY-MM-DD"
          type="date"
          class="!w-full"
        />
      </el-form-item>
      <el-form-item label="生效日期" prop="effectiveDate">
        <el-date-picker
          v-model="formData.effectiveDate"
          value-format="YYYY-MM-DD"
          type="date"
          class="!w-full"
        />
      </el-form-item>
      <el-form-item label="约定到期日期" prop="endDate">
        <el-date-picker
          v-model="formData.endDate"
          value-format="YYYY-MM-DD"
          type="date"
          class="!w-full"
        />
      </el-form-item>
      <el-form-item label="按年合同" prop="annual">
        <el-checkbox v-model="formData.annual">年费/续签合同，到期前提醒续签和开票</el-checkbox>
      </el-form-item>
      <el-form-item v-if="formData.annual" label="年费金额" prop="annualAmount">
        <el-input v-model="formData.annualAmount" placeholder="每年的费用"
          ><template #append>元</template></el-input
        >
      </el-form-item>
      <!-- E-08：本方合同 + 还没有应收计划时，可按付款比例一键排分期（新建时保存合同后一起落库） -->
      <ContractInstallmentPlanner
        v-if="formData.kind === 'own' && checkPermi(['channel:receivable-plan:create'])"
        :contract-amount="formData.amount"
        :has-existing="existingPlanCount > 0"
        @change="onInstallmentsChange"
      />

      <template v-if="canCostAccounting && formData.kind === 'own'">
        <el-divider content-position="left">合同财务要素</el-divider>
        <el-form-item label="默认税率（%）"><el-input-number v-model="formData.defaultTaxRate" :min="0" :max="100" :precision="2" /></el-form-item>
        <el-form-item label="默认票种">
          <el-radio-group v-model="formData.defaultInvoiceType">
            <el-radio value="special">专票</el-radio>
            <el-radio value="normal">普票</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="质保金比例（%）"><el-input-number v-model="formData.warrantyRatio" :min="0" :max="100" :precision="2" /></el-form-item>
        <el-form-item label="质保期（月）"><el-input-number v-model="formData.warrantyMonths" :min="0" :precision="0" /></el-form-item>
      </template>
      <el-divider content-position="left">备注与附件</el-divider>
      <el-form-item label="合同备注" prop="remark">
        <el-input v-model="formData.remark" type="textarea" :rows="3" />
      </el-form-item>
      <el-form-item label="合同附件" prop="attachmentFileIds">
        <ChannelUploadFile v-model="formData.attachmentFileIds" :limit="10" />
      </el-form-item>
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
import { formatAmountWan } from '../components/useChannelFormat'
import ContractInstallmentPlanner from './ContractInstallmentPlanner.vue'
import { ContractApplyApi, type InstallmentDraft } from './contractApply'
import { ReceivablePlanApi } from '@/api/channel/receivableplan'
import { checkPermi } from '@/utils/permission'

defineOptions({ name: 'ChannelContractForm' })
const { t } = useI18n()
const message = useMessage()
const { canCostAccounting } = useChannelPerm()

const dialogVisible = ref(false)
const dialogTitle = ref('')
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
/** 金额实时换算成「万」，避免用户数位数（25 的表单规范） */
const amountWan = computed(() => {
  const raw = formData.value.amount
  const num = Number(raw)
  if (!raw || Number.isNaN(num)) return ''
  return formatAmountWan(num)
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

const open = async (type: 'create' | 'update', id?: number, defaults?: Record<string, any>) => {
  dialogVisible.value = true
  dialogTitle.value = t(`action.${type}`)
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
      else if (result.installments > 0) message.success(`已按模板排好 ${result.installments} 期应收`)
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
