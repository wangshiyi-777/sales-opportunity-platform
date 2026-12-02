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
      <el-form-item label="所属项目" prop="projectId">
        <ProjectSelect v-model="formData.projectId" :disabled="formType === 'update'" />
      </el-form-item>
      <el-form-item label="变更单编码" prop="code">
        <el-input v-model="formData.code" placeholder="请输入变更单编码" />
      </el-form-item>
      <el-form-item label="变更标题" prop="title">
        <el-input v-model="formData.title" placeholder="请输入变更标题" />
      </el-form-item>
      <el-form-item label="提出时间" prop="requestedTime">
        <el-date-picker
          v-model="formData.requestedTime"
          value-format="x"
          type="datetime"
          class="!w-full"
        />
      </el-form-item>
      <el-form-item label="评估负责人" prop="ownerUserId">
        <UserSelect v-model="formData.ownerUserId" placeholder="请选择评估负责人" />
      </el-form-item>
      <el-form-item label="变更需求说明" prop="description">
        <el-input v-model="formData.description" type="textarea" :rows="3" />
      </el-form-item>
      <el-form-item label="影响说明" prop="impactSummary">
        <el-input
          v-model="formData.impactSummary"
          type="textarea"
          :rows="2"
          placeholder="范围、交期与依赖影响"
        />
      </el-form-item>
      <el-form-item label="评估人天" prop="estimatedManDays">
        <el-input-number v-model="formData.estimatedManDays" :min="0" :precision="2" />
      </el-form-item>
      <el-form-item label="工期增减天数" prop="scheduleDeltaDays">
        <el-input-number v-model="formData.scheduleDeltaDays" class="!w-full" />
      </el-form-item>
      <el-form-item v-if="canSecret" label="我方成本增减" prop="ourCostDelta">
        <el-input v-model="formData.ourCostDelta" placeholder="允许负数，最多两位小数">
          <template #append>元</template>
        </el-input>
        <div v-if="amountWan" class="mt-2px text-12px text-[#5C6066]">= {{ amountWan }}</div>
      </el-form-item>
      <el-form-item v-if="canSecret" label="结算报价增减" prop="settlementQuoteDelta">
        <el-input v-model="formData.settlementQuoteDelta" placeholder="允许负数，最多两位小数">
          <template #append>元</template>
        </el-input>
      </el-form-item>
      <el-form-item v-if="canPresales" label="对外报价增减" prop="externalQuoteDelta">
        <el-input v-model="formData.externalQuoteDelta" placeholder="允许负数，最多两位小数">
          <template #append>元</template>
        </el-input>
      </el-form-item>
      <el-form-item label="变更附件" prop="attachmentFileIds">
        <ChannelUploadFile v-model="formData.attachmentFileIds" :limit="10" />
      </el-form-item>
    </el-form>

    <el-divider content-position="left">变更明细</el-divider>
    <el-button type="primary" plain size="small" class="mb-10px" @click="addItem">
      <Icon icon="ep:plus" class="mr-5px" /> 新增明细
    </el-button>
    <el-table :data="items" border size="small">
      <el-table-column label="动作" width="120">
        <template #default="{ row }">
          <el-select v-model="row.action" placeholder="动作" size="small" class="!w-full">
            <el-option
              v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_CHANGE_ITEM_ACTION)"
              :key="dict.value"
              :label="dict.label"
              :value="dict.value"
            />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="功能名称" min-width="160">
        <template #default="{ row }">
          <el-input v-model="row.name" placeholder="变更后功能名称" size="small" />
        </template>
      </el-table-column>
      <el-table-column label="变更范围描述" min-width="200">
        <template #default="{ row }">
          <el-input v-model="row.description" size="small" />
        </template>
      </el-table-column>
      <el-table-column label="验收标准" min-width="160">
        <template #default="{ row }">
          <el-input v-model="row.acceptanceCriteria" size="small" />
        </template>
      </el-table-column>
      <el-table-column label="人天增减" width="140">
        <template #default="{ row }">
          <el-input-number v-model="row.estimatedDaysDelta" size="small" class="!w-full" />
        </template>
      </el-table-column>
      <el-table-column label="操作" width="70" align="center">
        <template #default="{ $index }">
          <el-button link type="danger" @click="items.splice($index, 1)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <template #footer>
      <el-button type="primary" :loading="formLoading" @click="submitForm">
        {{ formType === 'update' ? '保存修改' : '新增变更' }}
      </el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { useChannelPerm } from '../components/useChannelPerm'
import { ChangeApi, Change, ChangeItemRequest } from '@/api/channel/change'
import { ChangeItemApi } from '@/api/channel/changeitem'
import ProjectSelect from '../components/ProjectSelect.vue'
import UserSelect from '../components/UserSelect.vue'
import { formatAmountWan } from '../components/useChannelFormat'

import ChannelUploadFile from '../components/ChannelUploadFile.vue'
defineOptions({ name: 'ChannelChangeForm' })
const message = useMessage()
const { canSecret, canPresales } = useChannelPerm()
const dialogVisible = ref(false)
const dialogTitle = ref('')
const formLoading = ref(false)
const formType = ref<'create' | 'update'>('create')
const formRef = ref()
const items = ref<ChangeItemRequest[]>([])
const moneyRule = {
  pattern: /^-?\d{1,16}(\.\d{1,2})?$/,
  message: '请输入金额，最多两位小数',
  trigger: 'blur'
}
const formData = ref<Change>({ status: 'draft' })
/** 金额实时换算成「万」，避免用户数位数（25 的表单规范） */
const amountWan = computed(() => {
  const raw = formData.value.ourCostDelta
  const num = Number(raw)
  if (!raw || Number.isNaN(num)) return ''
  return formatAmountWan(num)
})
const formRules = {
  projectId: [{ required: true, message: '所属项目不能为空', trigger: 'change' }],
  code: [{ required: true, message: '变更单编码不能为空', trigger: 'blur' }],
  title: [{ required: true, message: '变更标题不能为空', trigger: 'blur' }],
  requestedTime: [{ required: true, message: '提出时间不能为空', trigger: 'change' }],
  ownerUserId: [{ required: true, message: '评估负责人不能为空', trigger: 'change' }],
  description: [{ required: true, message: '变更需求说明不能为空', trigger: 'blur' }],
  ourCostDelta: [moneyRule],
  settlementQuoteDelta: [moneyRule],
  externalQuoteDelta: [moneyRule]
}
const addItem = () => items.value.push({ action: 'add', name: '' })
const resetForm = () => {
  formData.value = { status: 'draft' }
  items.value = []
  formRef.value?.resetFields()
}
const open = async (type: 'create' | 'update', id?: number, projectId?: number) => {
  dialogVisible.value = true
  dialogTitle.value = type === 'create' ? '新增变更草稿' : '编辑变更草稿'
  formType.value = type
  resetForm()
  if (type === 'create') formData.value.projectId = projectId
  if (type === 'update' && id) {
    formLoading.value = true
    try {
      formData.value = await ChangeApi.getChange(id)
      items.value = (
        await ChangeItemApi.getChangeItemPage({ pageNo: 1, pageSize: 100, changeId: id })
      ).list.map((item) => ({
        id: item.id,
        itemNo: item.itemNo,
        action: item.action ?? 'add',
        originalScopeId: item.originalScopeId,
        name: item.name ?? '',
        description: item.description,
        acceptanceCriteria: item.acceptanceCriteria,
        estimatedDaysDelta: item.estimatedDaysDelta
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
    message.warning('请至少添加一条变更明细')
    return
  }
  if (items.value.some((item) => !item.name?.trim() || !item.action)) {
    message.warning('请完善变更明细的动作与功能名称')
    return
  }
  formLoading.value = true
  try {
    await ChangeApi.saveChangeDraft({
      ...formData.value,
      status: 'draft',
      items: items.value.map((item, index) => ({ ...item, itemNo: index + 1 }))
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
