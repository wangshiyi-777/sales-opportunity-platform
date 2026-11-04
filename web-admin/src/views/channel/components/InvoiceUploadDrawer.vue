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
      <el-button type="primary" :loading="saving" @click="submit">
        {{ recognizing ? '识别中…' : '上传并登记' }}
      </el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { InvoiceRecognitionApi, type InvoiceRecognitionResult } from '@/api/channel/invoicerecognition'
import { OpportunityApi } from '@/api/channel/opportunity'
import { parseFileIds } from './useChannelFiles'
import ChannelUploadFile from './ChannelUploadFile.vue'
import OpportunitySelect from './OpportunitySelect.vue'

/**
 * 上传发票照片（发票照片识别）。
 *
 * 原来嵌在「设置 › 上传与识别」里，也可以挂到项目详情的「收」里：
 * 从项目进来时传 opportunityId，商机固定为当前项目，不再让人选 / 留空。
 *
 * 上传登记后，若配了支持看图的模型会立刻识别票面字段，通过 recognized 事件交给父页面预填「确认识别结果」。
 */
defineOptions({ name: 'ChannelInvoiceUploadDrawer' })

/** 识别结果（含识别记录编号），父页面据此打开确认抽屉并预填 */
interface InvoiceRecognizedPayload {
  id: number
  opportunityId?: number
  recognized: boolean
  message?: string
  amount?: number | null
  invoiceNo?: string | null
  invoiceDate?: string | null
  buyerName?: string | null
  sellerName?: string | null
}

const message = useMessage()
const emit = defineEmits<{ success: []; recognized: [payload: InvoiceRecognizedPayload] }>()

const visible = ref(false)
const saving = ref(false)
const recognizing = ref(false)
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
  recognizing.value = false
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
  const opportunityId = fixedOpportunityId.value ?? form.opportunityId
  saving.value = true
  recognizing.value = false
  try {
    const id = await InvoiceRecognitionApi.create({
      fileId,
      opportunityId,
      remark: form.remark || undefined
    })
    // 登记成功后再识别：识别失败也不影响登记（后端不报错，返回 recognized=false + 提示）
    recognizing.value = true
    let result: InvoiceRecognitionResult | null = null
    try {
      result = await InvoiceRecognitionApi.recognize(fileId)
    } catch {
      result = null
    } finally {
      recognizing.value = false
    }
    visible.value = false
    emit('success')
    emit('recognized', {
      id,
      opportunityId,
      recognized: result?.recognized === true,
      message: result?.message || (result ? undefined : '识别失败，请手工填写'),
      amount: result?.amount,
      invoiceNo: result?.invoiceNo,
      invoiceDate: result?.invoiceDate,
      buyerName: result?.buyerName,
      sellerName: result?.sellerName
    })
    // 识别结果统一在这里提示：从「发票照片识别」页进来会顺带打开确认抽屉预填；从项目详情进来则提示去核对
    if (result?.recognized) {
      message.success('已识别发票字段，请核对确认')
    } else if (result?.message) {
      message.warning(result.message)
    } else {
      message.warning('识别失败，请手工填写')
    }
  } finally {
    saving.value = false
  }
}

defineExpose({ open })
</script>
