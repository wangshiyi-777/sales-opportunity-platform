<template>
  <Drawer v-model="visible" title="立项派单" width="540">
    <el-form v-loading="loading" label-position="top">
      <el-form-item label="已签本方合同" required>
        <el-select v-model="form.ownContractId" class="!w-full">
          <el-option v-for="contract in contracts" :key="contract.id" :label="contract.name" :value="contract.id!" />
        </el-select>
      </el-form-item>
      <el-form-item label="项目经理" required>
        <UserSelect v-model="form.ownerUserId" />
      </el-form-item>
      <el-form-item label="研发投入">
        <el-checkbox v-model="form.needDev">需要定制研发</el-checkbox>
      </el-form-item>
      <el-form-item label="预算人天" required>
        <el-input-number v-model="form.budgetManDays" :min="0" :precision="2" />
      </el-form-item>
      <el-form-item label="里程碑模板">
        <el-select v-model="form.milestoneTemplateId" clearable class="!w-full" placeholder="使用默认模板">
          <el-option v-for="template in templates" :key="template.id" :label="template.name" :value="template.id!" />
        </el-select>
      </el-form-item>
      <el-form-item label="计划基准日">
        <el-date-picker v-model="form.baseDate" value-format="YYYY-MM-DD" placeholder="默认合同签署日" />
      </el-form-item>
      <el-form-item label="付款条款交接说明" required>
        <el-input v-model="form.paymentHandoverNote" type="textarea" :rows="4" maxlength="1000" show-word-limit />
      </el-form-item>
      <!-- E-14：预检——会带入哪份方案几条、默认里程碑几步、是否已立过项 -->
      <ProjectSetupPreview :preview="preview" :loading="previewLoading" class="mb-10px" />
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="saving" @click="submit">确认派单</el-button>
      <el-button @click="visible = false">取消</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import request from '@/config/axios'
import { ContractApi, type Contract } from '@/api/channel/contract'
import { MilestoneTemplateApi, type MilestoneTemplate } from '@/api/channel/milestonetemplate'
import UserSelect from '../components/UserSelect.vue'
import ProjectSetupPreview from './ProjectSetupPreview.vue'

const emit = defineEmits<{ success: [] }>()
const message = useMessage()
const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const contracts = ref<Contract[]>([])
const templates = ref<MilestoneTemplate[]>([])
const form = reactive({
  opportunityId: 0,
  ownContractId: undefined as number | undefined,
  ownerUserId: undefined as number | undefined,
  needDev: false,
  budgetManDays: 0 as number | undefined,
  milestoneTemplateId: undefined as number | undefined,
  baseDate: undefined as string | undefined,
  paymentHandoverNote: ''
})
/** 该商机确认方案可带入的交付范围条数（0 不提示） */
const scopePreview = ref(0)
/** 立项预检：方案 / 里程碑 / 是否已立过项（打开抽屉就拉，争取在用户填表前显示） */
const preview = ref<any>(null)
const previewLoading = ref(false)
const loadPreview = async (opportunityId: number, ownContractId?: number) => {
  previewLoading.value = true
  try {
    preview.value = await request.get({
      url: '/channel/project/setup/preview',
      params: { opportunityId, ownContractId }
    })
  } catch {
    preview.value = null
  } finally {
    previewLoading.value = false
  }
}

const open = async (opportunityId: number) => {
  Object.assign(form, {
    opportunityId, ownContractId: undefined, ownerUserId: undefined, needDev: false,
    budgetManDays: 0, milestoneTemplateId: undefined, baseDate: undefined, paymentHandoverNote: ''
  })
  visible.value = true
  loading.value = true
  scopePreview.value = 0
  try {
    const [page, options] = await Promise.all([
      ContractApi.getContractPage({ opportunityId, kind: 'own', status: 'signed', pageNo: 1, pageSize: 100 }),
      MilestoneTemplateApi.getList()
    ])
    contracts.value = page.list
    templates.value = options
    form.ownContractId = contracts.value[0]?.id
    form.milestoneTemplateId = options.find((item) => item.isDefault)?.id
    // 预检与取合同并行：不阻塞表单，先出下拉再补预检
    loadPreview(opportunityId, contracts.value[0]?.id)
    // 预览带入条数失败不影响立项
    scopePreview.value = await request
      .get({ url: '/channel/project/setup/scope-preview', params: { opportunityId } })
      .catch(() => 0)
  } finally {
    loading.value = false
  }
}

const submit = async () => {
  if (!form.ownContractId || !form.ownerUserId || form.budgetManDays == null || !form.paymentHandoverNote.trim()) {
    message.warning('请选择合同和负责人，并填写预算人天及付款交接说明')
    return
  }
  saving.value = true
  try {
    await request.post({ url: '/channel/project/setup', data: form })
    message.success(
      scopePreview.value > 0
        ? `项目已派单，已按方案带入 ${scopePreview.value} 条交付范围`
        : '项目已派单'
    )
    visible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}

watch(
  () => form.ownContractId,
  (id) => {
    if (visible.value && form.opportunityId) loadPreview(form.opportunityId, id)
  }
)

defineExpose({ open })
</script>

<style lang="scss" scoped>
.setup-scope-tip {
  margin: -6px 0 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  line-height: 1.6;
}
</style>
