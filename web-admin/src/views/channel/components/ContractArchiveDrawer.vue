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
 */
defineOptions({ name: 'ChannelContractArchiveDrawer' })

const message = useMessage()
const emit = defineEmits<{ success: [] }>()

const visible = ref(false)
const saving = ref(false)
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
