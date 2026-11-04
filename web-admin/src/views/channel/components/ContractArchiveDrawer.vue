<template>
  <Drawer v-model="visible" :title="drawerTitle" width="480px">
    <el-form :model="form" label-width="90px">
      <el-form-item label="本方合同">
        <!-- 从项目详情进来：只列当前项目的本方合同，选不到别的项目；只有一个时自动带上 -->
        <ContractSelect
          v-model="form.contractId"
          kind="own"
          :opportunity-id="fixedOpportunityId"
          :placeholder="fixedOpportunityId ? '本项目本方合同' : '选择本方合同，可留空'"
        />
        <div
          v-if="fixedOpportunityId"
          class="mt-2px text-12px text-[var(--el-text-color-secondary)]"
        >
          已限定为本项目「{{ opportunityName || '当前项目' }}」的本方合同
        </div>
      </el-form-item>
      <el-form-item label="盖章合同" required>
        <ChannelUploadFile v-model="form.fileIds" :limit="1" />
        <div
          v-if="recognizing"
          class="mt-2px text-12px text-[var(--el-text-color-secondary)]"
        >
          识别中…
        </div>
      </el-form-item>
      <div
        v-if="!recognizing && (recognizeInfo.contractName || recognizeInfo.signedDate || recognizeInfo.partyA || recognizeInfo.partyB)"
        class="mb-12px rounded bg-[var(--el-fill-color-light)] p-8px text-12px text-[var(--el-text-color-secondary)]"
      >
        <div v-if="recognizeInfo.contractName">合同名称：{{ recognizeInfo.contractName }}</div>
        <div v-if="recognizeInfo.signedDate">签署日期：{{ recognizeInfo.signedDate }}</div>
        <div v-if="recognizeInfo.partyA">甲方：{{ recognizeInfo.partyA }}</div>
        <div v-if="recognizeInfo.partyB">乙方：{{ recognizeInfo.partyB }}</div>
      </div>
      <div
        v-else-if="!recognizing && recognizeMessage"
        class="mb-12px text-12px text-[var(--el-text-color-warning)]"
      >
        {{ recognizeMessage }}
      </div>
      <el-form-item label="合同金额">
        <el-input v-model="form.amount" placeholder="识别后自动填写，可修改">
          <template #append>元</template>
        </el-input>
      </el-form-item>
      <el-form-item label="备注">
        <el-input v-model="form.remark" maxlength="500" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" :disabled="recognizing" @click="submit">
        归档并核对
      </el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { ContractArchiveApi } from '@/api/channel/contractarchive'
import { ContractApi } from '@/api/channel/contract'
import { OpportunityApi } from '@/api/channel/opportunity'
import { parseFileIds } from './useChannelFiles'
import ChannelUploadFile from './ChannelUploadFile.vue'
import ContractSelect from './ContractSelect.vue'

/**
 * 上传盖章合同（合同归档核对）。
 *
 * 原来嵌在「设置 › 上传与识别」里，也可以挂到项目详情的「签」里：
 * 从项目进来时传 opportunityId，本方合同限定为当前项目的，不再让人跨项目乱选。
 *
 * 上传盖章合同后，若配了支持看图的模型会立刻识别金额（预填，可改）与合同名/日期/双方（只读展示）。
 */
defineOptions({ name: 'ChannelContractArchiveDrawer' })

const message = useMessage()
const emit = defineEmits<{ success: [] }>()

const visible = ref(false)
const saving = ref(false)
const recognizing = ref(false)
const recognizeMessage = ref('')
const recognizeInfo = reactive<{
  contractName?: string
  signedDate?: string
  partyA?: string
  partyB?: string
}>({})
/** 已识别过的文件编号，避免同一文件重复识别 */
let recognizedFileId: number | undefined
/** 从项目详情打开时固定的商机；为空表示从设置页进来，合同可选可留空 */
const fixedOpportunityId = ref<number>()
const opportunityName = ref('')
const form = reactive<{
  contractId?: number | null
  fileIds: string
  amount: string
  remark: string
}>({ contractId: null, fileIds: '', amount: '', remark: '' })

const drawerTitle = computed(() =>
  opportunityName.value ? `上传合同归档 · ${opportunityName.value}` : '上传合同归档'
)

/** 打开上传抽屉；传 opportunityId 时（从项目详情发起）本方合同限定为该项目 */
const open = async (opportunityId?: number, name?: string) => {
  fixedOpportunityId.value = opportunityId
  opportunityName.value = name || ''
  Object.assign(form, { contractId: null, fileIds: '', amount: '', remark: '' })
  recognizing.value = false
  recognizeMessage.value = ''
  Object.assign(recognizeInfo, { contractName: '', signedDate: '', partyA: '', partyB: '' })
  recognizedFileId = undefined
  visible.value = true
  if (opportunityId) {
    if (!opportunityName.value) {
      try {
        const data = await OpportunityApi.getOpportunity(opportunityId)
        opportunityName.value = data.name || ''
      } catch {
        opportunityName.value = ''
      }
    }
    // 本项目本方合同只有一个时自动带上，省一次选择
    try {
      const page = await ContractApi.getContractPage({
        pageNo: 1,
        pageSize: 100,
        opportunityId,
        kind: 'own'
      })
      const own = page.list ?? []
      if (own.length === 1) form.contractId = own[0].id ?? null
    } catch {
      // 拉不到就保持手选
    }
  }
}

/** 上传盖章合同后自动看图识别；没有可用看图模型时给提示，不影响手工填写 */
const runRecognize = async (fileId: number) => {
  recognizing.value = true
  recognizeMessage.value = ''
  Object.assign(recognizeInfo, { contractName: '', signedDate: '', partyA: '', partyB: '' })
  try {
    const result = await ContractArchiveApi.recognize(fileId)
    if (result.recognized) {
      if (result.amount != null && form.amount === '') form.amount = String(result.amount)
      Object.assign(recognizeInfo, {
        contractName: result.contractName || '',
        signedDate: result.signedDate || '',
        partyA: result.partyA || '',
        partyB: result.partyB || ''
      })
      message.success('已识别合同字段，请核对金额后归档')
    } else {
      recognizeMessage.value = result.message || '识别失败，请手工填写金额'
      message.warning(recognizeMessage.value)
    }
  } catch {
    recognizeMessage.value = '识别失败，请手工填写金额'
  } finally {
    recognizing.value = false
  }
}

// 盖章合同上传后自动识别一次（换文件会重新识别）
watch(
  () => form.fileIds,
  (value) => {
    const fileId = parseFileIds(value)[0]
    if (fileId && fileId !== recognizedFileId) {
      recognizedFileId = fileId
      runRecognize(fileId)
    }
  }
)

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
    emit('success')
  } finally {
    saving.value = false
  }
}

defineExpose({ open })
</script>
