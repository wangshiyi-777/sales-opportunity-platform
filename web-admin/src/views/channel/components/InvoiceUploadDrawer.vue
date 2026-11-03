<template>
  <Drawer v-model="visible" :title="drawerTitle" width="480px">
    <el-form :model="form" label-width="90px">
      <el-form-item label="发票照片" required>
        <ChannelUploadFile v-model="form.fileIds" :limit="1" />
      </el-form-item>
      <el-form-item label="关联商机">
        <!-- 从项目详情进来：商机就是当前项目，固定不可改；从设置页进来才让人手选（可留空） -->
        <el-input v-if="fixedOpportunityId" :model-value="opportunityName || '当前项目'" disabled />
        <OpportunitySelect v-else v-model="form.opportunityId" placeholder="可留空" />
      </el-form-item>
      <el-form-item label="备注">
        <el-input v-model="form.remark" maxlength="500" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">上传并登记</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { InvoiceRecognitionApi } from '@/api/channel/invoicerecognition'
import { OpportunityApi } from '@/api/channel/opportunity'
import { parseFileIds } from './useChannelFiles'
import ChannelUploadFile from './ChannelUploadFile.vue'
import OpportunitySelect from './OpportunitySelect.vue'

/**
 * 上传发票照片（发票照片识别）。
 *
 * 原来嵌在「设置 › 上传与识别」里，也可以挂到项目详情的「收」里：
 * 从项目进来时传 opportunityId，商机固定为当前项目，不再让人选 / 留空。
 */
defineOptions({ name: 'ChannelInvoiceUploadDrawer' })

const message = useMessage()
const emit = defineEmits<{ success: [] }>()

const visible = ref(false)
const saving = ref(false)
/** 从项目详情打开时固定的商机；为空表示从设置页进来，可手选 */
const fixedOpportunityId = ref<number>()
const opportunityName = ref('')
const form = reactive<{ fileIds: string; opportunityId?: number; remark: string }>({
  fileIds: '',
  opportunityId: undefined,
  remark: ''
})

const drawerTitle = computed(() =>
  opportunityName.value ? `上传发票照片 · ${opportunityName.value}` : '上传发票照片'
)

/** 打开上传抽屉；传 opportunityId 时（从项目详情发起）商机固定为该项目 */
const open = async (opportunityId?: number, name?: string) => {
  fixedOpportunityId.value = opportunityId
  opportunityName.value = name || ''
  Object.assign(form, { fileIds: '', opportunityId: undefined, remark: '' })
  visible.value = true
  if (opportunityId && !opportunityName.value) {
    try {
      const data = await OpportunityApi.getOpportunity(opportunityId)
      opportunityName.value = data.name || ''
    } catch {
      opportunityName.value = ''
    }
  }
}

const submit = async () => {
  const fileId = parseFileIds(form.fileIds)[0]
  if (!fileId) {
    message.warning('请先上传发票照片')
    return
  }
  saving.value = true
  try {
    await InvoiceRecognitionApi.create({
      fileId,
      opportunityId: fixedOpportunityId.value ?? form.opportunityId,
      remark: form.remark || undefined
    })
    message.success('已登记，等待手工确认')
    visible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}

defineExpose({ open })
</script>
