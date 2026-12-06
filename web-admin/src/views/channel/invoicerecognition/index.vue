<template>
  <ContentWrap>
    <el-alert
      type="info"
      :closable="false"
      show-icon
      class="mb-8px"
      title="上传发票照片后会自动看图识别票面字段并预填「确认识别结果」；没有可用看图模型时请手工填写，核对无误后生成正式开票记录。"
    />
    <div class="mb-8px flex items-center justify-between">
      <span class="text-13px text-[var(--el-text-color-secondary)]"
        >上传发票照片 → 自动识别 → 核对确认，生成开票。</span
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
      <el-table-column label="发票号码" min-width="160">
        <template #default="{ row }">
          <span>{{ row.recognizedNo || '-' }}</span>
          <!-- 同一张票拍了两遍：提前点出来，别等生成两张正式发票才发现 -->
          <el-tag v-if="row.duplicateNo" type="danger" size="small" class="ml-4px">号已录过</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="开票日期" width="120">
        <template #default="{ row }">{{ row.recognizedDate || '-' }}</template>
      </el-table-column>
      <el-table-column label="状态" width="110" align="center">
        <template #default="{ row }">
          <el-tag size="small" :type="statusTag(row.status)">{{ statusLabel(row.status) }}</el-tag>
          <!-- 识别出来一直没确认：发票号没进账，回款就对不上；挂满 3 天说一句 -->
          <div v-if="pendingDays(row) >= 3" class="rec-pending">等了 {{ pendingDays(row) }} 天</div>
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

  <InvoiceUploadDrawer ref="uploadRef" @success="getList" @recognized="onRecognized" />

  <Drawer v-model="confirmVisible" title="确认识别结果" width="480px">
    <el-form :model="confirmForm" label-width="90px">
      <el-form-item label="发票金额" required>
        <el-input v-model="confirmForm.amount" placeholder="识别后自动填写，可修改">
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
      <div
        v-if="confirmForm.buyerName || confirmForm.sellerName"
        class="mb-8px rounded bg-[var(--el-fill-color-light)] p-8px text-12px text-[var(--el-text-color-secondary)]"
      >
        <div v-if="confirmForm.buyerName">购买方：{{ confirmForm.buyerName }}</div>
        <div v-if="confirmForm.sellerName">销售方：{{ confirmForm.sellerName }}</div>
      </div>
      <el-alert
        v-if="confirmDuplicate"
        type="warning"
        :closable="false"
        show-icon
        class="mb-8px"
        :title="`发票号 ${confirmForm.invoiceNo.trim()} 以前录过，再确认会多出一张发票`"
        description="先核对一下是不是同一张票拍了两遍；确认是另一张（如作废重开）再继续。"
      />
      <div class="text-12px text-[var(--el-text-color-secondary)]">
        确认后将生成一张状态为「已开票」的正式开票记录，并挂上这张发票照片。
      </div>
    </el-form>
    <template #footer>
      <el-button @click="confirmVisible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submitConfirm">确认生成开票</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { InvoiceRecognition, InvoiceRecognitionApi } from '@/api/channel/invoicerecognition'
import { formatAmount } from '../components/useChannelFormat'
import ChannelAttachment from '../components/ChannelAttachment.vue'
import OpportunitySelect from '../components/OpportunitySelect.vue'
import InvoiceUploadDrawer from '../components/InvoiceUploadDrawer.vue'

defineOptions({ name: 'ChannelInvoiceRecognition' })

const message = useMessage()
const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const saving = ref(false)
const list = ref<InvoiceRecognition[]>([])
const uploadRef = ref()

const confirmVisible = ref(false)
const confirmForm = reactive<{
  id: number
  amount: string
  invoiceNo: string
  invoiceDate: string
  opportunityId?: number
  buyerName: string
  sellerName: string
}>({
  id: 0,
  amount: '',
  invoiceNo: '',
  invoiceDate: '',
  opportunityId: undefined,
  buyerName: '',
  sellerName: ''
})

const today = () => {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

/** 识别结果待确认挂了多少天；已确认 / 已拒绝或解析不出返回 0 */
const pendingDays = (row: { createTime?: string | null; status?: string | null }): number => {
  if (!row.createTime || String(row.status ?? '') !== 'pending') return 0
  const at = new Date(row.createTime)
  if (Number.isNaN(at.getTime())) return 0
  return Math.max(0, Math.floor((Date.now() - at.getTime()) / 86_400_000))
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
  uploadRef.value?.open()
}

/** 确认时按当前填写的号再查一遍：识别结果里的号已标记重复，或行本身带了重复提示 */
const confirmDuplicate = computed(() => {
  const no = confirmForm.invoiceNo.trim()
  if (!no) return false
  const row = list.value.find((item) => item.id === confirmForm.id)
  return row?.duplicateNo === no
})

const openConfirm = (row: InvoiceRecognition) => {
  Object.assign(confirmForm, {
    id: row.id,
    amount: row.recognizedAmount != null ? String(row.recognizedAmount) : '',
    invoiceNo: row.recognizedNo || '',
    invoiceDate: row.recognizedDate || today(),
    opportunityId: row.opportunityId || undefined,
    buyerName: '',
    sellerName: ''
  })
  confirmVisible.value = true
}

/** 上传登记后识别完成：预填确认表单；没有可用看图模型时提示手工填写 */
const onRecognized = (payload: {
  id: number
  opportunityId?: number
  recognized: boolean
  message?: string
  amount?: number | null
  invoiceNo?: string | null
  invoiceDate?: string | null
  buyerName?: string | null
  sellerName?: string | null
}) => {
  if (!payload?.id) return
  Object.assign(confirmForm, {
    id: payload.id,
    amount: payload.amount != null ? String(payload.amount) : '',
    invoiceNo: payload.invoiceNo || '',
    invoiceDate: payload.invoiceDate || today(),
    opportunityId: payload.opportunityId || undefined,
    buyerName: payload.buyerName || '',
    sellerName: payload.sellerName || ''
  })
  // 识别成功 / 失败 / 无模型的提示已在上传抽屉里统一给出，这里只负责把确认表单打开预填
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

<style lang="scss" scoped>
.rec-pending {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-color-warning-dark-2);
  font-variant-numeric: tabular-nums;
}
</style>
