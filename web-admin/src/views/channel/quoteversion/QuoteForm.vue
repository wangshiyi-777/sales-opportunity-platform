<template>
  <Drawer :title="dialogTitle" v-model="dialogVisible" width="640">
    <el-divider content-position="left">基本信息</el-divider>
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="formLoading"
    >
      <el-form-item label="所属商机" prop="opportunityId">
        <OpportunitySelect
          v-model="formData.opportunityId"
          :disabled="formType === 'update'"
          placeholder="搜索商机名称"
        />
      </el-form-item>
      <el-form-item label="对应方案版本" prop="solutionVersionId">
        <SolutionVersionSelect
          v-model="formData.solutionVersionId"
          :opportunity-id="formData.opportunityId"
          :disabled="formType === 'update'"
          placeholder="搜索已确认方案版本"
        />
      </el-form-item>
      <el-form-item label="面向渠道主体" prop="channelPartyId">
        <ChannelPartySelect
          v-model="formData.channelPartyId"
          :opportunity-id="formData.opportunityId"
          role="channel"
          placeholder="直客可留空"
        />
      </el-form-item>
      <el-form-item label="报价有效期" prop="validUntil">
        <el-date-picker
          v-model="formData.validUntil"
          value-format="YYYY-MM-DD"
          type="date"
          class="!w-full"
        />
      </el-form-item>
      <el-form-item label="报价口径说明" prop="remark">
        <el-input v-model="formData.remark" type="textarea" :rows="2" />
      </el-form-item>
      <el-form-item label="报价附件" prop="attachmentFileIds">
        <ChannelUploadFile v-model="formData.attachmentFileIds" :limit="10" />
      </el-form-item>
    </el-form>

    <el-divider content-position="left">报价明细</el-divider>
    <div class="mb-10px flex items-center gap-8px">
      <el-button type="primary" plain size="small" @click="addItem">
        <Icon icon="ep:plus" class="mr-5px" /> 新增报价项
      </el-button>
      <el-button
        plain
        size="small"
        :disabled="!formData.solutionVersionId"
        :loading="importing"
        @click="importFromSolution"
      >
        <Icon icon="ep:download" class="mr-5px" /> 从方案功能清单带出
      </el-button>
      <span class="text-12px text-[var(--el-text-color-secondary)]">
        金额未知可留空；任一明细为空时该层合计显示为“未知”
      </span>
    </div>
    <el-table :data="items" border size="small">
      <el-table-column label="报价项名称" min-width="150">
        <template #default="{ row }">
          <el-input v-model="row.name" placeholder="名称" size="small" />
        </template>
      </el-table-column>
      <el-table-column label="说明" min-width="160">
        <template #default="{ row }">
          <el-input v-model="row.description" size="small" />
        </template>
      </el-table-column>
      <el-table-column label="我方成本" width="150">
        <template #default="{ row }">
          <el-input v-model="row.ourCostAmount" size="small" placeholder="0.00" />
        </template>
      </el-table-column>
      <el-table-column label="结算报价" width="150">
        <template #default="{ row }">
          <el-input v-model="row.channelSettlementAmount" size="small" placeholder="0.00" />
        </template>
      </el-table-column>
      <el-table-column label="对外报价" width="150">
        <template #default="{ row }">
          <el-input v-model="row.channelExternalAmount" size="small" placeholder="0.00" />
        </template>
      </el-table-column>
      <el-table-column label="操作" width="70" align="center">
        <template #default="{ $index }">
          <el-button link type="danger" @click="items.splice($index, 1)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
    <div v-if="items.length" class="quote-totals">
      <div>
        <span class="quote-totals__label">我方成本</span>
        <b>{{ formatMoneyExact(totals.cost) }}</b>
      </div>
      <div>
        <span class="quote-totals__label">结算报价</span>
        <b>{{ formatMoneyExact(totals.settlement) }}</b>
      </div>
      <div>
        <span class="quote-totals__label">对外报价</span>
        <b>{{ formatMoneyExact(totals.external) }}</b>
      </div>
      <div>
        <span class="quote-totals__label">我方毛利</span>
        <b :class="{ 'is-negative': (totals.ourMargin ?? 0) < 0 }">
          {{ formatMoneyExact(totals.ourMargin) }}
        </b>
        <span v-if="totals.ourMarginRate !== null" class="quote-totals__rate">
          {{ totals.ourMarginRate }}%
        </span>
      </div>
      <div>
        <span class="quote-totals__label">渠道加价</span>
        <b>{{ formatMoneyExact(totals.channelMargin) }}</b>
      </div>
    </div>

    <template #footer>
      <el-button type="primary" :loading="formLoading" @click="submitForm">
        {{ formType === 'update' ? '保存修改' : '新增报价' }}
      </el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { QuoteVersionApi, QuoteVersion, QuoteItemRequest } from '@/api/channel/quoteversion'
import { QuoteItemApi } from '@/api/channel/quoteitem'
import OpportunitySelect from '../components/OpportunitySelect.vue'
import ChannelPartySelect from '../components/ChannelPartySelect.vue'
import SolutionVersionSelect from '../components/SolutionVersionSelect.vue'

import ChannelUploadFile from '../components/ChannelUploadFile.vue'
import { SolutionItemApi } from '@/api/channel/solutionitem'
import { formatMoneyExact } from '../components/useChannelFormat'
defineOptions({ name: 'ChannelQuoteForm' })
const message = useMessage()
const dialogVisible = ref(false)
const dialogTitle = ref('')
const formLoading = ref(false)
const formType = ref<'create' | 'update'>('create')
const formRef = ref()
const items = ref<QuoteItemRequest[]>([])
type FormModel = Omit<QuoteVersion, 'solutionVersionId' | 'channelPartyId'> & {
  solutionVersionId?: number
  channelPartyId?: number
}
const formData = ref<FormModel>({})
const formRules = {
  opportunityId: [{ required: true, message: '所属商机不能为空', trigger: 'change' }],
  solutionVersionId: [{ required: true, message: '对应方案版本不能为空', trigger: 'change' }]
}
const addItem = () => items.value.push({ name: '' })

const MONEY = /^\d{1,16}(\.\d{1,2})?$/
const isBlank = (value: unknown) =>
  value === undefined || value === null || String(value).trim() === ''
/** 按分计算合计，避免浮点误差；任一明细为空则该层未知 */
const layerTotal = (key: 'ourCostAmount' | 'channelSettlementAmount' | 'channelExternalAmount') => {
  if (!items.value.length || items.value.some((item) => isBlank(item[key]))) return null
  if (items.value.some((item) => !MONEY.test(String(item[key]).trim()))) return null
  return items.value.reduce((sum, item) => sum + Math.round(Number(item[key]) * 100), 0) / 100
}
const totals = computed(() => {
  const cost = layerTotal('ourCostAmount')
  const settlement = layerTotal('channelSettlementAmount')
  const external = layerTotal('channelExternalAmount')
  const ourMargin =
    cost === null || settlement === null ? null : Math.round((settlement - cost) * 100) / 100
  return {
    cost,
    settlement,
    external,
    ourMargin,
    ourMarginRate:
      ourMargin === null || !settlement ? null : Math.round((ourMargin / settlement) * 1000) / 10,
    channelMargin:
      settlement === null || external === null
        ? null
        : Math.round((external - settlement) * 100) / 100
  }
})

/** 从所选方案版本的功能清单带出报价项（保留已填写的同名项金额） */
const importing = ref(false)
const importFromSolution = async () => {
  if (!formData.value.solutionVersionId) return
  importing.value = true
  try {
    const solutionItems = (
      await SolutionItemApi.getSolutionItemPage({
        pageNo: 1,
        pageSize: 200,
        solutionVersionId: formData.value.solutionVersionId
      })
    ).list
    const existing = new Map<number | string, QuoteItemRequest>(
      items.value.map(
        (item) => [item.solutionItemId ?? item.name, item] as [number | string, QuoteItemRequest]
      )
    )
    items.value = solutionItems.map((item) => {
      const kept = existing.get(item.id) ?? existing.get(item.name ?? '')
      return {
        solutionItemId: item.id,
        name: item.name ?? '',
        description: item.description,
        ourCostAmount: kept?.ourCostAmount,
        channelSettlementAmount: kept?.channelSettlementAmount,
        channelExternalAmount: kept?.channelExternalAmount
      }
    })
    message.success(`已带出 ${solutionItems.length} 项功能`)
  } finally {
    importing.value = false
  }
}
const resetForm = () => {
  formData.value = {}
  items.value = []
  formRef.value?.resetFields()
}
const open = async (type: 'create' | 'update', id?: number, defaults?: Record<string, any>) => {
  dialogVisible.value = true
  dialogTitle.value = type === 'create' ? '新增报价草稿' : '编辑报价草稿'
  formType.value = type
  resetForm()
  // 从商机详情等上下文发起新增时，预填所属商机/合同等字段
  if (type === 'create' && defaults) Object.assign(formData.value, defaults)
  if (type === 'update' && id) {
    formLoading.value = true
    try {
      const version = await QuoteVersionApi.getQuoteVersion(id)
      formData.value = {
        ...version,
        solutionVersionId: version.solutionVersionId ?? undefined,
        channelPartyId: version.channelPartyId ?? undefined
      }
      items.value = (
        await QuoteItemApi.getQuoteItemPage({ pageNo: 1, pageSize: 100, quoteVersionId: id })
      ).list.map((item) => ({
        solutionItemId: item.solutionItemId,
        name: item.name ?? '',
        description: item.description,
        ourCostAmount: item.ourCostAmount,
        channelSettlementAmount: item.channelSettlementAmount,
        channelExternalAmount: item.channelExternalAmount
      }))
    } finally {
      formLoading.value = false
    }
  }
}
const emit = defineEmits<{ success: [] }>()
const submitForm = async () => {
  await formRef.value.validate()
  if (items.value.length === 0) {
    message.warning('请至少添加一条报价明细')
    return
  }
  if (items.value.some((item) => !item.name?.trim())) {
    message.warning('请完善报价项名称')
    return
  }
  const invalid = items.value.some((item) =>
    (['ourCostAmount', 'channelSettlementAmount', 'channelExternalAmount'] as const).some(
      (key) => !isBlank(item[key]) && !MONEY.test(String(item[key]).trim())
    )
  )
  if (invalid) {
    message.warning('金额须为非负数，最多两位小数')
    return
  }
  formLoading.value = true
  try {
    await QuoteVersionApi.saveQuoteDraft({
      id: formData.value.id,
      lockVersion: formData.value.lockVersion,
      opportunityId: formData.value.opportunityId!,
      solutionVersionId: formData.value.solutionVersionId!,
      channelPartyId: formData.value.channelPartyId,
      validUntil: formData.value.validUntil,
      attachmentFileIds: formData.value.attachmentFileIds,
      remark: formData.value.remark,
      items: items.value.map((item) => ({
        ...item,
        ourCostAmount: isBlank(item.ourCostAmount) ? undefined : item.ourCostAmount,
        channelSettlementAmount: isBlank(item.channelSettlementAmount)
          ? undefined
          : item.channelSettlementAmount,
        channelExternalAmount: isBlank(item.channelExternalAmount)
          ? undefined
          : item.channelExternalAmount
      }))
    })
    message.success('保存成功')
    dialogVisible.value = false
    emit('success')
  } finally {
    formLoading.value = false
  }
}
defineExpose({ open })
</script>

<style scoped>
.quote-totals {
  display: flex;
  flex-wrap: wrap;
  gap: 20px;
  margin-top: 10px;
  padding: 10px 12px;
  font-size: 13px;
  background: var(--el-fill-color-light);
  border-radius: 6px;
  font-variant-numeric: tabular-nums;
}

.quote-totals__label {
  margin-right: 6px;
  color: var(--el-text-color-secondary);
}

.quote-totals__rate {
  margin-left: 4px;
  color: var(--el-text-color-secondary);
}

.is-negative {
  color: var(--el-color-danger);
}
</style>
