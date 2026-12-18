<template>
  <section v-if="loaded" class="deliv ch-panel">
    <div class="deliv__head ch-group-title">
      <span>修改与任务池</span>
      <span class="ch-text-muted">客户提的 Bug / 微调 / 新增都记这里，超范围的先拍板再开工</span>
      <el-button
        v-if="canCreate"
        class="deliv__btn"
        link
        type="primary"
        size="small"
        @click="openCreate"
      >
        登记一条
      </el-button>
      <el-button class="deliv__btn" link type="primary" size="small" @click="openReply">
        生成客户回复
      </el-button>
      <el-button class="deliv__btn" link type="primary" size="small" @click="exportExcel">
        导出核对表
      </el-button>
      <!-- E-11：列表 / 按状态分组 一键切换 -->
      <div class="deliv__views">
        <button
          v-for="view in VIEWS"
          :key="view.key"
          type="button"
          class="deliv__view"
          :class="{ 'is-active': viewMode === view.key }"
          @click="viewMode = view.key"
        >
          {{ view.label }}
          <span v-if="view.countKey && groupCounts[view.countKey]" class="deliv__view-count">{{
            groupCounts[view.countKey]
          }}</span>
        </button>
      </div>
    </div>

    <!-- 交期风险 -->
    <div v-for="risk in risks" :key="risk.milestone_id" class="deliv__risk">
      交期风险：「{{ risk.milestone_name }}」计划 {{ risk.planned_date }}，尚有
      <b class="ch-num">{{ risk.open_count }}</b> 项待改未清
    </div>

    <div v-if="!items.length" class="deliv__empty"
      >还没有事项。客户测试期提的意见都可以记在这里。</div
    >

    <!-- E-11：分组视图按「待办 / 处理中 / 待验证 / 超范围待拍板」各一段；列表视图平铺 -->
    <!-- E-75：按人看板——谁手上压着几条、几条超期，人天只给 PM / 总控 -->
    <DeliveryItemByPerson
      v-if="viewMode === 'person'"
      :items="items"
      :show-man-days="showManDays"
      :overdue-of="overdueDays"
    />
    <template v-else-if="viewMode === 'list'">
      <DeliveryItemRow
        v-for="item in items"
        :key="item.id"
        :item="item"
        :can-gate="canGate"
        :can-assign="canCreate"
        :can-advance="canAdvance(item)"
        :next-label="nextLabel(item.status)"
        :overdue-days="overdueDays(item)"
        @advance="advance"
        @decide="decide"
        @saved="onRowSaved"
      />
    </template>
    <template v-else>
      <div v-for="group in groupedItems" :key="group.key" class="deliv__group">
        <div class="deliv__group-head" :class="{ 'is-overdue': group.key === 'overdue' }">
          {{ group.label }} {{ group.rows.length }}
          <span v-if="group.key === 'gate'" class="ch-text-muted">未拍板前研发不排期</span>
          <span v-if="group.key === 'overdue'" class="ch-text-muted"
            >超过期望完成日还没关的，先排期或顺延</span
          >
          <button
            v-if="group.key === 'overdue' && canCreate && group.rows.length"
            type="button"
            class="deliv__batch-later"
            :disabled="batchLaterBusy"
            title="把这组超期的期望完成日整体往后推 7 天，逐条留痕"
            @click="batchPostpone(group.rows)"
          >
            {{ batchLaterBusy ? '处理中…' : '全部顺延一周' }}
          </button>
        </div>
        <DeliveryItemRow
          v-for="item in group.rows"
          :key="item.id"
          :item="item"
          :can-gate="canGate"
          :can-assign="canCreate"
          :can-advance="canAdvance(item)"
          :next-label="nextLabel(item.status)"
          :overdue-days="overdueDays(item)"
          @advance="advance"
          @decide="decide"
          @saved="onRowSaved"
        />
      </div>
    </template>
    <ProjectDeliveryDialogs
      v-model="dialogs"
      :milestones="milestones"
      :saving="saving"
      :changes="changes"
      :reply-text="replyText"
      @add-draft="addDraft"
      @submit-create="submitCreate"
      @submit-change-gate="submitChangeGate"
      @copy-reply="copyReply"
    />
  </section>
</template>

<script setup lang="ts">
import { DeliveryItemApi, DeliveryItem, type DeliveryItemKind } from '@/api/channel/deliveryitem'
import { checkPermi } from '@/utils/permission'
import { useUserStore } from '@/store/modules/user'
import { ChangeApi } from '@/api/channel/change'
import { AcceptanceApi } from '@/api/channel/acceptance'
import type { Acceptance } from '@/api/channel/acceptance'
import { copyPlainText } from '../../components/useChannelFormat'
import DeliveryItemRow from './DeliveryItemRow.vue'
import DeliveryItemByPerson from './DeliveryItemByPerson.vue'
import ProjectDeliveryDialogs from './ProjectDeliveryDialogs.vue'
import request from '@/config/axios'
import download from '@/utils/download'

/**
 * 交付修改 / 任务池（二期 §2.3），嵌在项目详情「交付」组。
 *
 * 视觉按《UI视觉升级与设计规范》：纯白细边框、浅灰标签，红只用于「超合同范围待拍板」。
 */
defineOptions({ name: 'ProjectDeliveryItemPanel' })

const props = defineProps<{ projectId?: number }>()
const message = useMessage()

const items = ref<DeliveryItem[]>([])
const risks = ref<
  { milestone_id: number; milestone_name: string; planned_date: string; open_count: number }[]
>([])
const loaded = ref(false)
const userStore = useUserStore()

const canCreate = computed(() => checkPermi(['channel:delivery-item:create']))
/** E-75：人天只给能派单的 PM / 总控看 */
const showManDays = computed(() => canCreate.value || checkPermi(['channel:finance:secret']))

/**
 * 未关闭的事项过了期望完成日几天；没写日期或在期限内、已关闭都返回 0。
 * 按天算，不按小时，免得同一天里来回跳。
 */
const overdueDays = (item: DeliveryItem): number => {
  if (!item.due_date || item.status === 'closed') return 0
  const due = new Date(`${String(item.due_date).slice(0, 10)}T00:00:00`)
  if (Number.isNaN(due.getTime())) return 0
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return Math.max(0, Math.floor((today.getTime() - due.getTime()) / 86_400_000))
}
// 流转：派单权限或流转权限任一即可（研发/实施只有后者）
const canUpdate = computed(() =>
  checkPermi(['channel:delivery-item:update', 'channel:delivery-item:update-status'])
)

/**
 * 四期（W-9）：这条能不能由当前人推进。
 *
 * <p>后端规则：派给自己的可以流转（研发/实施没有商机写权限）；
 * 不是自己派单的，需要项目交付管理权限（`project:update` / `acceptance:create`）。
 * 前端原来只看全局权限，导致没有派单权的人在别人名下的事项上也看到「开始处理」。
 */
const canManageDelivery = computed(() =>
  checkPermi(['channel:project:update', 'channel:acceptance:create'])
)
const canAdvance = (item: { assignee_user_id?: number | null }) => {
  if (!canUpdate.value) return false
  const me = Number(userStore.user?.id ?? 0)
  const mine = Number(item.assignee_user_id ?? 0) === me && me > 0
  return mine || canManageDelivery.value || checkPermi(['channel:delivery-item:update'])
}
const canGate = computed(() => checkPermi(['channel:delivery-item:gate']))

// ---------------------------------------------------------------- E-11 分组视图

type GroupKey = 'overdue' | 'gate' | 'todo' | 'doing' | 'to_verify'
const VIEWS: { key: 'list' | 'grouped' | 'person'; label: string; countKey?: GroupKey }[] = [
  { key: 'list', label: '列表' },
  { key: 'grouped', label: '按状态分组' },
  { key: 'person', label: '按人看' }
]
const viewMode = ref<'list' | 'grouped' | 'person'>('list')

/**
 * 分组口径：
 *  - 超范围待拍板单列一组（这些是卡住交付的，必须单独催拍板）；
 *  - 其余按状态：待办（todo）/ 处理中（doing）/ 待验证（to_verify），已关闭不出现。
 */
const groupCounts = computed(() => {
  const counts: Record<GroupKey, number> = { overdue: 0, todo: 0, doing: 0, to_verify: 0, gate: 0 }
  for (const item of items.value) {
    const key = groupOf(item)
    if (key) counts[key] += 1
  }
  return counts
})

const groupOf = (item: DeliveryItem): GroupKey | null => {
  if (item.status === 'closed') return null
  // E-31：已超期的置顶——几十条里最该先处理的就是这些
  if (overdueDays(item) > 0) return 'overdue'
  if (item.scope_gate_status === 'pending_decision') return 'gate'
  if (item.status === 'doing') return 'doing'
  if (item.status === 'to_verify') return 'to_verify'
  return 'todo'
}

const groupedItems = computed(() => {
  const labels: Record<GroupKey, string> = {
    overdue: '已超期',
    gate: '超范围待拍板',
    todo: '待办',
    doing: '处理中',
    to_verify: '待验证'
  }
  return (['overdue', 'gate', 'todo', 'doing', 'to_verify'] as GroupKey[])
    .map((key) => ({
      key,
      label: labels[key],
      rows: items.value.filter((item) => groupOf(item) === key)
    }))
    .filter((group) => group.rows.length > 0)
})

/** E-31：把一组超期事项整体顺延 7 天（只改截止日，逐条留痕；单条失败不影响其它条） */
const batchLaterBusy = ref(false)
const batchPostpone = async (rows: DeliveryItem[]) => {
  if (batchLaterBusy.value || !rows.length) return
  batchLaterBusy.value = true
  let done = 0
  let failed = 0
  try {
    for (const row of rows) {
      // 以「今天 + 7 天」为新期望完成日：超过截止日很多天的也不会一次推得太远
      const base = new Date()
      base.setDate(base.getDate() + 7)
      const due = `${base.getFullYear()}-${String(base.getMonth() + 1).padStart(2, '0')}-${String(base.getDate()).padStart(2, '0')}`
      try {
        await DeliveryItemApi.assign({ id: row.id, dueDate: due })
        row.due_date = due
        done += 1
      } catch {
        failed += 1
      }
    }
    if (done) message.success(`已顺延 ${done} 条${failed ? `，${failed} 条没成功` : ''}`)
    else message.error('这批都没顺延成功，检查一下权限')
  } finally {
    batchLaterBusy.value = false
  }
}

/** 行内改完责任人 / 截止日：只补这一行，不重拉整池，避免滚动位置跳动 */
const onRowSaved = (payload: {
  id: number
  assigneeUserId?: number | null
  dueDate?: string | null
}) => {
  const row = items.value.find((item) => item.id === payload.id)
  if (!row) return
  if (payload.assigneeUserId !== undefined) row.assignee_user_id = payload.assigneeUserId
  if (payload.dueDate !== undefined) row.due_date = payload.dueDate
}

const load = async () => {
  if (!props.projectId) {
    loaded.value = false
    return
  }
  try {
    items.value = await DeliveryItemApi.list(props.projectId)
    risks.value = await DeliveryItemApi.dueRisks(props.projectId).catch(() => [])
    loaded.value = true
  } catch {
    loaded.value = false
  }
}
watch(() => props.projectId, load, { immediate: true })

const nextLabel = (status: string) =>
  (({ todo: '开始处理', doing: '提测', to_verify: '验证通过' }) as Record<string, string>)[
    status
  ] ?? ''

const NEXT: Record<string, 'doing' | 'to_verify' | 'closed'> = {
  todo: 'doing',
  doing: 'to_verify',
  to_verify: 'closed'
}

const advance = async (item: DeliveryItem) => {
  const target = NEXT[item.status]
  if (!target) return
  await DeliveryItemApi.changeStatus({ id: item.id, status: target })
  message.success('已更新')
  await load()
}

const decide = async (item: DeliveryItem, outcome: 'free_gift' | 'formal_change') => {
  if (outcome === 'formal_change') {
    currentGateItem.value = item
    dialogs.value.pickedChangeId = undefined
    await loadChanges()
    dialogs.value.changeVisible = true
    return
  }
  await DeliveryItemApi.decideGate({ id: item.id, outcome })
  message.success('已批准免费赠送，并计入项目赠送人天')
  await load()
}

// 出口 A：列出本项目已有变更单供选择
const currentGateItem = ref<DeliveryItem>()
const changes = ref<{ id?: number; title: string; status: string }[]>([])
const loadChanges = async () => {
  const page = await ChangeApi.getChangePage({
    pageNo: 1,
    pageSize: 50,
    projectId: props.projectId
  })
  changes.value = page.list
}

const submitChangeGate = async () => {
  if (!dialogs.value.pickedChangeId) {
    message.warning('请选择变更单')
    return
  }
  saving.value = true
  try {
    await DeliveryItemApi.decideGate({
      id: currentGateItem.value!.id,
      outcome: 'formal_change',
      changeId: dialogs.value.pickedChangeId
    })
    message.success('已转正式变更')
    dialogs.value.changeVisible = false
    await load()
  } finally {
    saving.value = false
  }
}

// 里程碑下拉（交期预警靠它）
const loadMilestones = async () => {
  if (!props.projectId || milestones.value.length) return
  milestones.value = await AcceptanceApi.listByProject(props.projectId).catch(() => [])
}

const saving = ref(false)
// 提交用后端 record 的驼峰字段（之前的蛇形会导致后端拿到 null 直接 500）
const milestones = ref<Acceptance[]>([])
const dialogs = ref<{
  createVisible: boolean
  changeVisible: boolean
  replyVisible: boolean
  assigneeId?: number
  milestoneId?: number
  dueDate?: string
  draft: { kind: DeliveryItemKind; title: string; estimatedManDays: number }[]
  pickedChangeId?: number
}>({ createVisible: false, changeVisible: false, replyVisible: false, draft: [] })

const openCreate = () => {
  dialogs.value.draft = [{ kind: 'bug', title: '', estimatedManDays: 0.5 }]
  dialogs.value.assigneeId = undefined
  dialogs.value.milestoneId = undefined
  dialogs.value.dueDate = undefined
  loadMilestones()
  dialogs.value.createVisible = true
}
const addDraft = () =>
  dialogs.value.draft.push({ kind: 'minor_tweak', title: '', estimatedManDays: 0.5 })

const submitCreate = async () => {
  const rows = dialogs.value.draft.filter((row) => row.title.trim())
  if (!rows.length) {
    message.warning('请至少填一条')
    return
  }
  saving.value = true
  try {
    await DeliveryItemApi.create({
      projectId: props.projectId!,
      items: rows.map((row) => ({
        kind: row.kind,
        title: row.title.trim(),
        estimatedManDays: row.estimatedManDays,
        assigneeUserId: dialogs.value.assigneeId ?? null,
        milestoneId: dialogs.value.milestoneId ?? null,
        dueDate: dialogs.value.dueDate ?? null
      }))
    })
    message.success(`已登记 ${rows.length} 条`)
    dialogs.value.createVisible = false
    await load()
  } finally {
    saving.value = false
  }
}

const replyText = ref('')
const openReply = async () => {
  const result = await DeliveryItemApi.customerReply(props.projectId!)
  replyText.value = result.text || '（暂无内容）'
  dialogs.value.replyVisible = true
}
const copyReply = async () => {
  const ok = await copyPlainText(replyText.value)
  if (ok) message.success('已复制')
  else message.warning('浏览器不允许复制，请手动选择文字')
}

/** 导出脱敏客户核对表（后端列定义里就没人天/成本，天然不泄露）。
 * 走 request.download 带登录 Token，window.open 会被 @PreAuthorize 拦成 401。 */
const exportExcel = async () => {
  if (!props.projectId) return
  const data = await request.download({
    url: '/channel/delivery-item/customer-export',
    params: { projectId: props.projectId }
  })
  download.excel(data, '客户核对表.xls')
}
</script>

<style scoped src="./ProjectDeliveryItemPanel.scss"></style>
