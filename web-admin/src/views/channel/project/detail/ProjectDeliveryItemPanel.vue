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
          <span v-if="view.countKey && groupCounts[view.countKey]" class="deliv__view-count">{{ groupCounts[view.countKey] }}</span>
        </button>
      </div>
    </div>

    <!-- 交期风险 -->
    <div v-for="risk in risks" :key="risk.milestone_id" class="deliv__risk">
      交期风险：「{{ risk.milestone_name }}」计划 {{ risk.planned_date }}，尚有
      <b class="ch-num">{{ risk.open_count }}</b> 项待改未清
    </div>

    <div v-if="!items.length" class="deliv__empty">还没有事项。客户测试期提的意见都可以记在这里。</div>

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
          <span v-if="group.key === 'overdue'" class="ch-text-muted">超过期望完成日还没关的，先排期或顺延</span>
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

    <!-- 登记 -->
    <el-dialog v-model="createVisible" title="登记交付事项" width="640px" append-to-body>
      <el-form label-position="top">
        <div class="deliv__common">
          <el-form-item label="派给谁" class="deliv__common-item">
            <UserSelect v-model="assigneeId" placeholder="研发或实施" />
          </el-form-item>
          <el-form-item label="挂哪个里程碑" class="deliv__common-item">
            <el-select v-model="milestoneId" clearable placeholder="不挂则不参与交期预警">
              <el-option v-for="m in milestones" :key="m.id" :label="m.name" :value="m.id!" />
            </el-select>
          </el-form-item>
          <el-form-item label="期望完成日" class="deliv__common-item">
            <el-date-picker v-model="dueDate" type="date" value-format="YYYY-MM-DD" class="!w-full" />
          </el-form-item>
        </div>
        <el-form-item v-for="(row, index) in draft" :key="index" :label="`第 ${index + 1} 条`">
          <div class="deliv__draft">
            <el-select v-model="row.kind" class="deliv__draft-kind">
              <el-option v-for="(label, key) in DELIVERY_KIND_LABELS" :key="key" :label="label" :value="key" />
            </el-select>
            <el-input v-model="row.title" placeholder="一句话说清要改什么" />
            <el-input-number v-model="row.estimatedManDays" :min="0" :step="0.5" :precision="2" :controls="false" class="deliv__draft-days" />
            <el-button link type="danger" :disabled="draft.length === 1" @click="draft.splice(index, 1)">删</el-button>
          </div>
        </el-form-item>
        <el-button link type="primary" @click="addDraft">+ 再加一条</el-button>
        <div class="deliv__hint">
          「新增功能」和累计超预算 15% 的「沟通微调」会自动锁为待拍板，研发不能直接开工。
        </div>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitCreate">登记</el-button>
      </template>
    </el-dialog>

    <!-- 出口 A：选已有的正式变更单 -->
    <el-dialog v-model="changeVisible" title="算正式变更（加钱）" width="480px" append-to-body>
      <el-form label-position="top">
        <el-form-item label="挂到哪个变更单">
          <el-select v-model="pickedChangeId" filterable placeholder="选一张变更单" class="!w-full">
            <el-option
              v-for="c in changes"
              :key="c.id"
              :label="`${c.title}（${changeStatusText(c.status)}）`"
              :value="c.id!"
            />
          </el-select>
          <div class="deliv__hint">
            变更单在项目「交付 → 变更」里建。没有合适的，先去建一张再回来。
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="changeVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitChangeGate">确定</el-button>
      </template>
    </el-dialog>

    <!-- 客户回复 -->
    <el-dialog v-model="replyVisible" title="客户同步清单（已脱敏）" width="560px" append-to-body>
      <div class="deliv__hint">已去掉内部人天、成本、赠送标记和谁写的 Bug，可直接复制发微信群。</div>
      <el-input v-model="replyText" type="textarea" :rows="12" readonly />
      <template #footer>
        <el-button @click="replyVisible = false">关闭</el-button>
        <el-button type="primary" @click="copyReply">复制</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<script setup lang="ts">
import {
  DeliveryItemApi,
  DeliveryItem,
  DeliveryItemKind,
  DELIVERY_KIND_LABELS
} from '@/api/channel/deliveryitem'
import { checkPermi } from '@/utils/permission'
import { useUserStore } from '@/store/modules/user'
import { ChangeApi } from '@/api/channel/change'
import { AcceptanceApi } from '@/api/channel/acceptance'
import type { Acceptance } from '@/api/channel/acceptance'
import UserSelect from '../../components/UserSelect.vue'
import DeliveryItemRow from './DeliveryItemRow.vue'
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
const risks = ref<{ milestone_id: number; milestone_name: string; planned_date: string; open_count: number }[]>([])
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
    .map((key) => ({ key, label: labels[key], rows: items.value.filter((item) => groupOf(item) === key) }))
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
const onRowSaved = (payload: { id: number; assigneeUserId?: number | null; dueDate?: string | null }) => {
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
  ({ todo: '开始处理', doing: '提测', to_verify: '验证通过' } as Record<string, string>)[status] ?? ''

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
    pickedChangeId.value = undefined
    await loadChanges()
    changeVisible.value = true
    return
  }
  await DeliveryItemApi.decideGate({ id: item.id, outcome })
  message.success('已批准免费赠送，并计入项目赠送人天')
  await load()
}

// 出口 A：列出本项目已有变更单供选择
const changeVisible = ref(false)
const currentGateItem = ref<DeliveryItem>()
const pickedChangeId = ref<number>()
const changes = ref<{ id?: number; title: string; status: string }[]>([])
const CHANGE_STATUS: Record<string, string> = {
  draft: '草稿', assessing: '评估中', pending_confirmation: '待确认', confirmed: '已确认', implemented: '已实施'
}
const changeStatusText = (status: string) => CHANGE_STATUS[status] ?? status

const loadChanges = async () => {
  const page = await ChangeApi.getChangePage({ pageNo: 1, pageSize: 50, projectId: props.projectId })
  changes.value = page.list
}

const submitChangeGate = async () => {
  if (!pickedChangeId.value) {
    message.warning('请选择变更单')
    return
  }
  saving.value = true
  try {
    await DeliveryItemApi.decideGate({
      id: currentGateItem.value!.id,
      outcome: 'formal_change',
      changeId: pickedChangeId.value
    })
    message.success('已转正式变更')
    changeVisible.value = false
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

const createVisible = ref(false)
const saving = ref(false)
// 提交用后端 record 的驼峰字段（之前的蛇形会导致后端拿到 null 直接 500）
const draft = ref<{ kind: DeliveryItemKind; title: string; estimatedManDays: number }[]>([])
const assigneeId = ref<number>()
const milestoneId = ref<number>()
const dueDate = ref<string>()
const milestones = ref<Acceptance[]>([])

const openCreate = () => {
  draft.value = [{ kind: 'bug', title: '', estimatedManDays: 0.5 }]
  assigneeId.value = undefined
  milestoneId.value = undefined
  dueDate.value = undefined
  loadMilestones()
  createVisible.value = true
}
const addDraft = () => draft.value.push({ kind: 'minor_tweak', title: '', estimatedManDays: 0.5 })

const submitCreate = async () => {
  const rows = draft.value.filter((row) => row.title.trim())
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
        assigneeUserId: assigneeId.value ?? null,
        milestoneId: milestoneId.value ?? null,
        dueDate: dueDate.value ?? null
      }))
    })
    message.success(`已登记 ${rows.length} 条`)
    createVisible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

const replyVisible = ref(false)
const replyText = ref('')
const openReply = async () => {
  const result = await DeliveryItemApi.customerReply(props.projectId!)
  replyText.value = result.text || '（暂无内容）'
  replyVisible.value = true
}
const copyReply = async () => {
  await navigator.clipboard.writeText(replyText.value)
  message.success('已复制')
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

<style scoped>
.deliv {
  margin-bottom: 14px;
}

.deliv__head {
  margin-bottom: 8px;
}

.deliv__btn {
  margin-left: 4px;
}

.deliv__risk {
  padding: 6px 10px;
  margin-bottom: 6px;
  font-size: 12px;
  color: var(--ch-amber);
  background: var(--ch-surface-subtle);
  border-radius: var(--ch-radius-btn);
}

.deliv__empty {
  padding: 18px 0;
  font-size: 13px;
  color: var(--ch-ink-3);
  text-align: center;
}

.deliv__views {
  display: inline-flex;
  gap: 2px;
  margin-left: auto;
  padding: 2px;
  background: var(--el-fill-color-light);
  border-radius: 6px;
}

.deliv__view {
  height: 22px;
  padding: 0 8px;
  font-size: 12px;
  color: var(--el-text-color-regular);
  background: transparent;
  border: none;
  border-radius: 4px;
  cursor: pointer;

  &.is-active {
    color: var(--el-color-primary);
    background: var(--el-bg-color);
  }
}

.deliv__view-count {
  margin-left: 3px;
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-secondary);
}

.deliv__group {
  margin-top: 8px;
}

.deliv__group-head {
  display: flex;
  gap: 8px;
  align-items: baseline;
  padding: 4px 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);

  &.is-gate {
    color: var(--el-color-danger);
  }

  &.is-overdue {
    color: var(--el-color-warning-dark-2);
  }
}

.deliv__batch-later {
  margin-left: auto;
  height: 22px;
  padding: 0 8px;
  font-size: 12px;
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  border: 1px solid var(--el-color-primary-light-5);
  border-radius: 4px;
  cursor: pointer;

  &:disabled {
    opacity: 0.5;
    cursor: default;
  }
}

.deliv__title {
  flex: 1;
  min-width: 160px;
  color: var(--ch-ink);
}

.deliv__title.is-closed {
  color: var(--ch-ink-3);
  text-decoration: line-through;
}

.deliv__gate {
  font-size: 12px;
  color: var(--ch-red);
}

.deliv__assignee,
.deliv__status,
.deliv__days {
  font-size: 12px;
}

.deliv__overdue {
  font-size: 12px;
  color: var(--el-color-danger);
  font-variant-numeric: tabular-nums;
}

.deliv__actions {
  display: flex;
  gap: 6px;
}

.deliv__draft {
  display: flex;
  gap: 6px;
  align-items: center;
  width: 100%;
}

.deliv__draft-kind {
  width: 120px;
}

.deliv__draft-days {
  width: 90px;
}

.deliv__common {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(160px, 1fr));
  gap: 8px;
}

.deliv__common-item :deep(.el-form-item__label) {
  font-size: 12px;
}

.deliv__hint {
  margin-top: 8px;
  font-size: 12px;
  color: var(--ch-ink-3);
}
</style>
