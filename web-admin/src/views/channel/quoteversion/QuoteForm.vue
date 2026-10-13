<template>
  <Dialog :title="dialogTitle" v-model="dialogVisible" width="960">
    <el-divider content-position="left">基本信息</el-divider>
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-width="120px"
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
    <el-button type="primary" plain size="small" class="mb-10px" @click="addItem">
      <Icon icon="ep:plus" class="mr-5px" /> 新增报价项
    </el-button>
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
      <el-table-column label="我方成本" width="130">
        <template #default="{ row }">
          <el-input v-model="row.ourCostAmount" size="small" placeholder="0.00" />
        </template>
      </el-table-column>
      <el-table-column label="结算报价" width="130">
        <template #default="{ row }">
          <el-input v-model="row.channelSettlementAmount" size="small" placeholder="0.00" />
        </template>
      </el-table-column>
      <el-table-column label="对外报价" width="130">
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

    <template #footer>
      <el-button type="primary" :loading="formLoading" @click="submitForm">保存草稿</el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import { QuoteVersionApi, QuoteVersion, QuoteItemRequest } from '@/api/channel/quoteversion'
import { QuoteItemApi } from '@/api/channel/quoteitem'
import OpportunitySelect from '../components/OpportunitySelect.vue'
import ChannelPartySelect from '../components/ChannelPartySelect.vue'
import SolutionVersionSelect from '../components/SolutionVersionSelect.vue'

import ChannelUploadFile from '../components/ChannelUploadFile.vue'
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
const resetForm = () => {
  formData.value = {}
  items.value = []
  formRef.value?.resetFields()
}
const open = async (type: 'create' | 'update', id?: number) => {
  dialogVisible.value = true
  dialogTitle.value = type === 'create' ? '新增报价草稿' : '编辑报价草稿'
  formType.value = type
  resetForm()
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
      items: items.value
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
