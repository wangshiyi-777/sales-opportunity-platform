<template>
  <ContentWrap>
    <el-alert
      type="info"
      :closable="false"
      show-icon
      class="mb-8px"
      title="当前未接入发票识别（OCR）模型：上传发票照片后进入「待确认」，请手工填写金额、发票号码与开票日期，确认后生成正式开票记录。"
    />
    <div class="mb-8px flex items-center justify-between">
      <span class="text-13px text-[var(--el-text-color-secondary)]"
        >上传发票照片 → 待确认 → 手工核对确认，生成开票。</span
      >
      <el-button type="primary" plain v-hasPermi="['channel:invoice:create']" @click="openCreate">
        <Icon icon="ep:upload-filled" class="mr-5px" /> 上传发票照片
      </el-button>
    </div>

    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table v-else v-loading="loading" :data="list" :stripe="true">
      <el-table-column label="发票照片" min-width="160">
        <template #default="{ row }">
          <ChannelAttachment :value="'[' + row.fileId + ']'" />
        </template>
      </el-table-column>
      <el-table-column label="商机" min-width="160">
        <template #default="{ row }">{{ row.opportunityName || '-' }}</template>
      </el-table-column>
      <el-table-column label="金额" width="130" align="right">
        <template #default="{ row }">{{
          row.recognizedAmount ? formatAmount(row.recognizedAmount, '') : '-'
        }}</template>
      </el-table-column>
      <el-table-column label="发票号码" min-width="140">
        <template #default="{ row }">{{ row.recognizedNo || '-' }}</template>
      </el-table-column>
      <el-table-column label="开票日期" width="120">
        <template #default="{ row }">{{ row.recognizedDate || '-' }}</template>
      </el-table-column>
      <el-table-column label="状态" width="100" align="center">
        <template #default="{ row }">
          <el-tag size="small" :type="statusTag(row.status)">{{ statusLabel(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="开票记录" width="100" align="center">
        <template #default="{ row }">{{ row.confirmedInvoiceId || '-' }}</template>
      </el-table-column>
      <el-table-column label="操作" width="150" align="center" fixed="right">
        <template #default="{ row }">
          <template v-if="row.status === 'pending'">
            <el-button
              link
              type="primary"
              v-hasPermi="['channel:invoice:create']"
              @click="openConfirm(row)"
              >确认</el-button
            >
            <el-button
              link
              type="danger"
              v-hasPermi="['channel:invoice:create']"
              @click="reject(row)"
              >拒绝</el-button
            >
          </template>
          <span v-else class="text-gray-400">-</span>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty description="还没有发票照片识别记录" :image-size="80" />
      </template>
    </el-table>
  </ContentWrap>

  <Dialog v-model="createVisible" title="上传发票照片" width="480px">
    <el-form :model="createForm" label-width="90px">
      <el-form-item label="发票照片" required>
        <ChannelUploadFile v-model="createForm.fileIds" :limit="1" />
      </el-form-item>
      <el-form-item label="关联商机">
        <OpportunitySelect v-model="createForm.opportunityId" placeholder="可留空" />
      </el-form-item>
      <el-form-item label="备注">
        <el-input v-model="createForm.remark" maxlength="500" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="createVisible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submitCreate">上传并登记</el-button>
    </template>
  </Dialog>

  <Dialog v-model="confirmVisible" title="确认识别结果" width="480px">
    <el-form :model="confirmForm" label-width="90px">
      <el-form-item label="发票金额" required>
        <el-input v-model="confirmForm.amount" placeholder="手工填写">
          <template #append>元</template>
        </el-input>
      </el-form-item>
      <el-form-item label="发票号码" required>
        <el-input v-model="confirmForm.invoiceNo" maxlength="64" />
      </el-form-item>
      <el-form-item label="开票日期" required>
        <el-date-picker
          v-model="confirmForm.invoiceDate"
          type="date"
          value-format="YYYY-MM-DD"
          class="!w-full"
        />
      </el-form-item>
      <el-form-item label="关联商机" required>
        <OpportunitySelect v-model="confirmForm.opportunityId" placeholder="选择商机" />
      </el-form-item>
      <div class="text-12px text-[var(--el-text-color-secondary)]">
        确认后将生成一张状态为「已开票」的正式开票记录，并挂上这张发票照片。
      </div>
    </el-form>
    <template #footer>
      <el-button @click="confirmVisible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submitConfirm">确认生成开票</el-button>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import { InvoiceRecognition, InvoiceRecognitionApi } from '@/api/channel/invoicerecognition'
import { parseFileIds } from '../components/useChannelFiles'
import { formatAmount } from '../components/useChannelFormat'
import ChannelUploadFile from '../components/ChannelUploadFile.vue'
import ChannelAttachment from '../components/ChannelAttachment.vue'
import OpportunitySelect from '../components/OpportunitySelect.vue'

defineOptions({ name: 'ChannelInvoiceRecognition' })

const message = useMessage()
const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const saving = ref(false)
const list = ref<InvoiceRecognition[]>([])

const createVisible = ref(false)
const createForm = reactive<{ fileIds: string; opportunityId?: number; remark: string }>({
  fileIds: '',
  opportunityId: undefined,
  remark: ''
})

const confirmVisible = ref(false)
const confirmForm = reactive<{
  id: number
  amount: string
  invoiceNo: string
  invoiceDate: string
  opportunityId?: number
}>({ id: 0, amount: '', invoiceNo: '', invoiceDate: '', opportunityId: undefined })

const today = () => {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

const statusLabel = (status: string) =>
  ({ pending: '待确认', confirmed: '已确认', rejected: '已拒绝' })[status] || status
const statusTag = (status: string) =>
  (({ pending: 'warning', confirmed: 'success', rejected: 'info' })[status] || 'info') as any

const getList = async () => {
  loading.value = true
  try {
    list.value = await InvoiceRecognitionApi.list()
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

const openCreate = () => {
  Object.assign(createForm, { fileIds: '', opportunityId: undefined, remark: '' })
  createVisible.value = true
}

const submitCreate = async () => {
  const fileId = parseFileIds(createForm.fileIds)[0]
  if (!fileId) {
    message.warning('请先上传发票照片')
    return
  }
  saving.value = true
  try {
    await InvoiceRecognitionApi.create({
      fileId,
      opportunityId: createForm.opportunityId,
      remark: createForm.remark || undefined
    })
    message.success('已登记，等待手工确认')
    createVisible.value = false
    await getList()
  } finally {
    saving.value = false
  }
}

const openConfirm = (row: InvoiceRecognition) => {
  Object.assign(confirmForm, {
    id: row.id,
    amount: row.recognizedAmount != null ? String(row.recognizedAmount) : '',
    invoiceNo: row.recognizedNo || '',
    invoiceDate: row.recognizedDate || today(),
    opportunityId: row.opportunityId || undefined
  })
  confirmVisible.value = true
}

const submitConfirm = async () => {
  const amount = Number(String(confirmForm.amount).replace(/,/g, ''))
  if (!confirmForm.amount || Number.isNaN(amount) || amount <= 0) {
    message.warning('请填写大于 0 的发票金额')
    return
  }
  if (!confirmForm.invoiceNo.trim()) {
    message.warning('请填写发票号码')
    return
  }
  if (!confirmForm.invoiceDate) {
    message.warning('请选择开票日期')
    return
  }
  if (!confirmForm.opportunityId) {
    message.warning('请选择关联商机')
    return
  }
  saving.value = true
  try {
    await InvoiceRecognitionApi.confirm({
      id: confirmForm.id,
      amount,
      invoiceNo: confirmForm.invoiceNo.trim(),
      invoiceDate: confirmForm.invoiceDate,
      opportunityId: confirmForm.opportunityId
    })
    message.success('已生成开票记录')
    confirmVisible.value = false
    await getList()
  } finally {
    saving.value = false
  }
}

const reject = async (row: InvoiceRecognition) => {
  await message.dangerConfirm('拒绝后这条识别记录会标记为「已拒绝」，不能再从列表确认生成发票。', {
    title: '拒绝这条识别记录？',
    action: '拒绝'
  })
  await InvoiceRecognitionApi.reject(row.id)
  message.success('已拒绝')
  await getList()
}

onMounted(getList)
</script>
