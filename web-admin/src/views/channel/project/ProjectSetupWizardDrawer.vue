<template>
  <FormDrawer
    v-model="visible"
    title="立项派单"
    width="600"
    :loading="saving"
    footer-hint="立项会按已确认方案带入交付范围，并把默认里程碑排好"
    confirm-text="确认派单"
    @confirm="submit"
    @closed="onClosed"
  >
    <el-form v-loading="loading" label-position="top" class="setup-form">
      <!-- ① 合同与负责人：左合同右 PM 双列，短字段一屏并排 -->
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="file-text" :size="13" />
          <span>派单依据</span>
          <span v-if="contracts.length" class="ap-form-group__hint">
            <ChBadge tone="emerald" icon="check">已签本方合同 {{ contracts.length }}</ChBadge>
          </span>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="file-text" :size="13" />已签本方合同</div>
            <el-form-item required>
              <el-select v-model="form.ownContractId" aria-label="已签本方合同" placeholder="请选择已签合同" class="!w-full">
                <el-option
                  v-for="contract in contracts"
                  :key="contract.id"
                  :label="contract.name"
                  :value="contract.id!"
                />
              </el-select>
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="user" :size="13" />项目经理</div>
            <el-form-item required>
              <UserSelect v-model="form.ownerUserId" />
            </el-form-item>
          </div>
        </div>
        <div v-if="!contracts.length" class="af-foot-note">
          这一单还没有已签的本方合同，先在「财务 · 合同」把本方合同签了再来派单。
        </div>
      </section>

      <!-- ② 投入与计划：预算人天 / 计划基准日 / 研发投入 三格并排 -->
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="calendar" :size="13" />
          <span>投入与计划</span>
          <span class="ap-form-group__hint">人天按 8 小时折算</span>
        </div>
        <div class="ap-form-grid-3">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="clock" :size="13" />预算人天</div>
            <el-form-item required>
              <el-input-number
                v-model="form.budgetManDays"
                aria-label="预算人天"
                :min="0"
                :precision="2"
                controls-position="right"
                class="!w-full"
              />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="calendar" :size="13" />计划基准日</div>
            <el-form-item>
              <el-date-picker
                v-model="form.baseDate"
                value-format="YYYY-MM-DD"
                placeholder="默认合同签署日"
                class="!w-full"
              />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="sparkles" :size="13" />研发投入</div>
            <div class="af-cell__body">
              <el-form-item>
                <el-checkbox v-model="form.needDev">需要定制研发</el-checkbox>
              </el-form-item>
            </div>
          </div>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="layers" :size="13" />里程碑模板</div>
            <el-form-item>
              <el-select
                v-model="form.milestoneTemplateId"
                clearable
                class="!w-full"
                placeholder="使用默认模板"
              >
                <el-option
                  v-for="template in templates"
                  :key="template.id"
                  :label="template.name"
                  :value="template.id!"
                />
              </el-select>
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="check" :size="13" />交付范围</div>
            <div class="af-cell__body">
              <div class="af-static">
                <ChBadge v-if="scopePreview > 0" tone="cobalt" icon="ring" :progress="75">
                  按方案带入 {{ scopePreview }} 条
                </ChBadge>
                <span v-else class="setup-form__muted">暂无已确认方案，可后补</span>
              </div>
            </div>
          </div>
        </div>
      </section>

      <!-- ③ 交接说明：交接什么、谁来付、留一句给 PM -->
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="coin" :size="13" />
          <span>付款条款交接说明</span>
          <span class="ap-form-group__hint">必填，PM 与财务都看这一句</span>
        </div>
        <el-form-item required class="setup-form__remark">
          <el-input
            v-model="form.paymentHandoverNote"
            aria-label="付款条款交接说明"
            type="textarea"
            :rows="3"
            maxlength="1000"
            show-word-limit
            placeholder="例如：首款 30% 到账后开工，初验款 40% 需初验单 + 验收报告，尾款留 10% 质保"
          />
        </el-form-item>
      </section>

      <!-- 预检：会带入哪份方案几条、默认里程碑几步、是否已立过项 -->
      <section class="setup-form__preview">
        <ProjectSetupPreview :preview="preview" :loading="previewLoading" />
      </section>
    </el-form>
  </FormDrawer>
</template>

<script setup lang="ts">
import request from '@/config/axios'
import { ContractApi, type Contract } from '@/api/channel/contract'
import { MilestoneTemplateApi, type MilestoneTemplate } from '@/api/channel/milestonetemplate'
import UserSelect from '../components/UserSelect.vue'
import ProjectSetupPreview from './ProjectSetupPreview.vue'
import FormDrawer from '../components/FormDrawer.vue'
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'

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

/** 关掉抽屉顺手清掉上一次的预检，避免下次打开先闪一眼旧单的事实 */
const onClosed = () => {
  preview.value = null
  scopePreview.value = 0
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
.setup-form__muted {
  font-size: 12px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
}

.setup-form__remark {
  margin-bottom: 10px;
}

.setup-form__preview {
  margin-top: 2px;
}
</style>
