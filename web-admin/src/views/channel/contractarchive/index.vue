<template>
  <ContentWrap>
    <el-alert
      type="info"
      :closable="false"
      show-icon
      class="mb-8px"
      title="当前未接入合同识别（OCR）模型：上传盖章合同后请手工填写合同金额，系统会与合同额比对并给出是否一致。"
    />
    <div class="mb-8px flex items-center justify-between">
      <span class="text-13px text-[var(--el-text-color-secondary)]"
        >上传盖章合同 + 填写金额 → 查看是否与系统合同额一致。</span
      >
      <el-button type="primary" plain v-hasPermi="['channel:contract:update']" @click="openForm">
        <Icon icon="ep:upload-filled" class="mr-5px" /> 上传合同归档
      </el-button>
    </div>

    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table v-else v-loading="loading" :data="list" :stripe="true">
      <el-table-column label="合同" min-width="180">
        <template #default="{ row }">{{ row.contractName || '-' }}</template>
      </el-table-column>
      <el-table-column label="系统合同额" width="140" align="right">
        <template #default="{ row }">{{ formatAmount(row.contractAmount, '') }}</template>
      </el-table-column>
      <el-table-column label="填写金额" width="140" align="right">
        <template #default="{ row }">{{ formatAmount(row.recognizedAmount, '') }}</template>
      </el-table-column>
      <el-table-column label="核对结果" width="120" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.matched === true" size="small" type="success">一致</el-tag>
          <el-tag v-else-if="row.matched === false" size="small" type="danger">不一致</el-tag>
          <span v-else class="text-gray-400">-</span>
        </template>
      </el-table-column>
      <el-table-column label="差额" width="140" align="right">
        <template #default="{ row }">{{
          row.diff != null ? formatAmount(row.diff, '') : '-'
        }}</template>
      </el-table-column>
      <el-table-column label="盖章合同" min-width="150">
        <template #default="{ row }">
          <ChannelAttachment :value="'[' + row.fileId + ']'" />
        </template>
      </el-table-column>
      <el-table-column label="备注" prop="remark" min-width="140" show-overflow-tooltip />
      <el-table-column label="归档人" prop="creator" width="100" />
      <template #empty>
        <el-empty description="还没有合同归档记录" :image-size="80" />
      </template>
    </el-table>
  </ContentWrap>

  <Dialog v-model="visible" title="上传合同归档" width="480px">
    <el-form :model="form" label-width="90px">
      <el-form-item label="本方合同">
        <ContractSelect v-model="form.contractId" kind="own" placeholder="选择本方合同，可留空" />
      </el-form-item>
      <el-form-item label="盖章合同" required>
        <ChannelUploadFile v-model="form.fileIds" :limit="1" />
      </el-form-item>
      <el-form-item label="合同金额">
        <el-input v-model="form.amount" placeholder="手工填写，与系统合同额比对">
          <template #append>元</template>
        </el-input>
      </el-form-item>
      <el-form-item label="备注">
        <el-input v-model="form.remark" maxlength="500" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">归档并核对</el-button>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import { ContractArchive, ContractArchiveApi } from '@/api/channel/contractarchive'
import { parseFileIds } from '../components/useChannelFiles'
import { formatAmount } from '../components/useChannelFormat'
import ChannelUploadFile from '../components/ChannelUploadFile.vue'
import ChannelAttachment from '../components/ChannelAttachment.vue'
import ContractSelect from '../components/ContractSelect.vue'

defineOptions({ name: 'ChannelContractArchive' })

const message = useMessage()
const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const saving = ref(false)
const list = ref<ContractArchive[]>([])
const visible = ref(false)
const form = reactive<{
  contractId?: number | null
  fileIds: string
  amount: string
  remark: string
}>({ contractId: null, fileIds: '', amount: '', remark: '' })

const getList = async () => {
  loading.value = true
  try {
    list.value = await ContractArchiveApi.list()
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

const openForm = () => {
  Object.assign(form, { contractId: null, fileIds: '', amount: '', remark: '' })
  visible.value = true
}

const submit = async () => {
  const fileId = parseFileIds(form.fileIds)[0]
  if (!fileId) {
    message.warning('请上传盖章合同文件')
    return
  }
  let amount: number | undefined
  if (form.amount !== '') {
    amount = Number(String(form.amount).replace(/,/g, ''))
    if (Number.isNaN(amount) || amount < 0) {
      message.warning('请填写正确的合同金额')
      return
    }
  }
  saving.value = true
  try {
    const result = await ContractArchiveApi.create({
      contractId: form.contractId || null,
      fileId,
      amount,
      remark: form.remark || undefined
    })
    if (result.matched === true) {
      message.success('归档成功，金额与合同额一致')
    } else if (result.matched === false) {
      message.warning('归档成功，但金额与合同额不一致：差额 ' + result.diff)
    } else {
      message.success('归档成功')
    }
    visible.value = false
    await getList()
  } finally {
    saving.value = false
  }
}

onMounted(getList)
</script>
