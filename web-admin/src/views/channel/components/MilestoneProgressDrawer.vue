<template>
  <Drawer :title="dialogTitle" v-model="dialogVisible" width="460">
    <div v-loading="loading">
      <el-form label-position="top" @submit.prevent>
        <el-form-item v-if="milestones.length > 1" label="里程碑">
          <el-select v-model="selectedId" class="!w-full" @change="onMilestoneChange">
            <el-option
              v-for="item in milestones"
              :key="item.id"
              :label="milestoneLabel(item)"
              :value="item.id!"
            />
          </el-select>
        </el-form-item>
        <el-form-item v-else label="里程碑">
          <div class="mp-current">
            <b>{{ current?.name ?? '—' }}</b>
            <span class="mp-current__hint">
              {{ statusHint(current) }}
            </span>
          </div>
        </el-form-item>

        <el-form-item label="做什么">
          <el-radio-group v-model="action">
            <el-radio-button value="complete">完成了</el-radio-button>
            <el-radio-button value="reschedule">改计划日期</el-radio-button>
            <el-radio-button value="reason">记一句原因</el-radio-button>
          </el-radio-group>
        </el-form-item>

        <!-- 完成了 -->
        <template v-if="action === 'complete'">
          <el-form-item label="完成日期">
            <el-date-picker
              v-model="completeForm.completedDate"
              value-format="YYYY-MM-DD"
              type="date"
              placeholder="默认今天"
              class="!w-full"
            />
          </el-form-item>
          <el-form-item label="验收单 / 截图说明">
            <el-input
              v-model="completeForm.result"
              type="textarea"
              :rows="3"
              maxlength="1000"
              show-word-limit
              placeholder="客户怎么确认的，一句话说清楚"
            />
          </el-form-item>
          <el-form-item label="附件（验收单 / 截图）">
            <ChannelUploadFile v-model="completeForm.attachmentFileIds" :limit="5" />
          </el-form-item>
        </template>

        <!-- 改计划日期 -->
        <template v-else-if="action === 'reschedule'">
          <el-form-item label="计划日期">
            <el-date-picker
              v-model="plannedDate"
              value-format="YYYY-MM-DD"
              type="date"
              placeholder="选择新的计划完成日期"
              class="!w-full"
            />
          </el-form-item>
        </template>

        <!-- 记一句原因 -->
        <template v-else>
          <el-form-item label="原因">
            <el-input
              v-model="reason"
              type="textarea"
              :rows="3"
              maxlength="1000"
              show-word-limit
              placeholder="只记一句原因，不改状态（退回已完成的里程碑会回到进行中）"
            />
          </el-form-item>
        </template>
      </el-form>
    </div>
    <template #footer>
      <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { AcceptanceApi, Acceptance } from '@/api/channel/acceptance'
import { ProjectApi } from '@/api/channel/project'
import ChannelUploadFile from './ChannelUploadFile.vue'

/**
 * 更新进度（里程碑）。
 *
 * 两种入口：
 *  - 首页 / 待办的风险点：open({ acceptanceId }) —— 先 getAcceptance 拉详情，再补项目名。
 *  - 项目列表：open({ projectId }) —— listByProject 取当前里程碑，多个时可下拉切换。
 *
 * 三个动作：完成了 / 改计划日期 / 记一句原因（只记录，不改状态，走 reopen 记 reason）。
 */
defineOptions({ name: 'ChannelMilestoneProgressDrawer' })

const message = useMessage()
const dialogVisible = ref(false)
const dialogTitle = ref('更新进度')
const loading = ref(false)
const saving = ref(false)

const milestones = ref<Acceptance[]>([])
const selectedId = ref<number>()
const projectName = ref('')
const action = ref<'complete' | 'reschedule' | 'reason'>('complete')

const completeForm = reactive<{
  completedDate: string | null
  result: string
  attachmentFileIds: string
}>({ completedDate: null, result: '', attachmentFileIds: '' })
const plannedDate = ref<string | null>(null)
const reason = ref('')

const current = computed(() => milestones.value.find((item) => item.id === selectedId.value))

const today = () => {
  const d = new Date()
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}

const STATUS_LABELS: Record<string, string> = {
  not_started: '未开始',
  in_progress: '进行中',
  passed: '已完成',
  failed: '未通过'
}

const milestoneLabel = (item: Acceptance) => {
  const status = STATUS_LABELS[item.status ?? ''] ?? ''
  const plan = item.plannedDate ? ` · 计划 ${item.plannedDate.slice(5)}` : ''
  return `${item.name ?? '里程碑'}${status ? `（${status}）` : ''}${plan}`
}

const statusHint = (item?: Acceptance) => {
  if (!item) return ''
  if (item.status === 'passed') {
    return `已完成 · ${item.completedTime ? item.completedTime.slice(5, 10) : '—'}`
  }
  const status = STATUS_LABELS[item.status ?? ''] ?? ''
  return `${status}${item.plannedDate ? ` · 计划 ${item.plannedDate.slice(5)}` : ''}`
}

/** 当前里程碑：优先进行中，其次第一个未开始，最后第一个 */
const pickCurrent = (list: Acceptance[]) => {
  return (
    list.find((item) => item.status === 'in_progress') ??
    list.find((item) => item.status === 'not_started') ??
    list[0]
  )
}

const resetFields = () => {
  const item = current.value
  completeForm.completedDate = today()
  completeForm.result = ''
  completeForm.attachmentFileIds = ''
  plannedDate.value = item?.plannedDate ?? null
  reason.value = ''
  // 已完成的不再重复「完成」，默认落到改计划日期
  action.value = item?.status === 'passed' ? 'reschedule' : 'complete'
}

const onMilestoneChange = () => resetFields()

/**
 * @param params.acceptanceId 从风险点进来（拉详情）
 * @param params.projectId    从项目详情进来（拉当前里程碑）
 * @param params.opportunityId 从项目列表进来（先按商机找到本项目）
 * @param params.name         项目名（列表直接带过来，省一次请求）
 * @param params.defaultAction 指定默认动作
 */
const open = async (params: {
  acceptanceId?: number
  projectId?: number
  opportunityId?: number
  name?: string
  defaultAction?: 'complete' | 'reschedule' | 'reason'
}) => {
  dialogVisible.value = true
  milestones.value = []
  selectedId.value = undefined
  projectName.value = params.name ?? ''
  loading.value = true
  try {
    if (params.acceptanceId) {
      const detail = await AcceptanceApi.getAcceptance(params.acceptanceId)
      milestones.value = detail ? [detail] : []
      selectedId.value = detail?.id
      if (detail?.projectId && !projectName.value) {
        try {
          const project = await ProjectApi.getProject(detail.projectId)
          projectName.value = project?.name ?? ''
        } catch {
          projectName.value = ''
        }
      }
    } else {
      let projectId = params.projectId
      if (!projectId && params.opportunityId) {
        const page = await ProjectApi.getProjectPage({
          pageNo: 1,
          pageSize: 1,
          opportunityId: params.opportunityId
        }).catch(() => ({ list: [] }))
        projectId = page?.list?.[0]?.id
      }
      if (!projectId) {
        message.warning('这个项目还没有交付项目，先在「交付项目」里建一个')
        dialogVisible.value = false
        return
      }
      const list = (await AcceptanceApi.listByProject(projectId)) ?? []
      milestones.value = list
      selectedId.value = pickCurrent(list)?.id
    }
    if (!milestones.value.length) {
      message.warning('这个项目还没有里程碑，先去「交付」里加一个')
      dialogVisible.value = false
      return
    }
    resetFields()
    if (params.defaultAction) action.value = params.defaultAction
    dialogTitle.value = projectName.value ? `更新进度 · ${projectName.value}` : '更新进度'
  } finally {
    loading.value = false
  }
}

const emit = defineEmits<{ success: [] }>()
const submitForm = async () => {
  const item = current.value
  if (!item?.id) {
    message.error('没有找到要更新的里程碑')
    return
  }
  if (action.value === 'reason' && !reason.value.trim()) {
    message.error('请填一句原因')
    return
  }
  if (action.value === 'reason' && item.status === 'not_started') {
    message.error('未开始的里程碑先「开始」，再记原因')
    return
  }
  saving.value = true
  try {
    if (action.value === 'complete') {
      await AcceptanceApi.complete({
        id: item.id,
        completedDate: completeForm.completedDate,
        result: completeForm.result.trim() || undefined,
        attachmentFileIds: completeForm.attachmentFileIds || undefined
      })
      message.success('已完成')
    } else if (action.value === 'reschedule') {
      await AcceptanceApi.updateMilestone({ id: item.id, plannedDate: plannedDate.value })
      message.success('已改计划日期')
    } else {
      await AcceptanceApi.reopen(item.id, reason.value.trim())
      message.success('已记录')
    }
    dialogVisible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}

defineExpose({ open })
</script>

<style scoped>
.mp-current {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.mp-current__hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
