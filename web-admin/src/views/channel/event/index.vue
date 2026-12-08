<template>
  <ContentWrap>
    <div class="mb-10px flex flex-wrap items-center justify-between gap-8px">
      <div>
        <b class="text-15px">系统日志</b>
        <span class="ml-8px text-13px text-[var(--ap-ink-3,var(--el-text-color-secondary))]">
          业务数据的改动记录（原「事件」页）：谁、改了什么、从什么变成什么。研发相关的看「研发日志」。
        </span>
      </div>
      <div class="flex items-center gap-8px">
        <el-select v-model="timeScope" class="!w-120px" @change="handleScopeChange">
          <el-option label="最近 7 天" value="7" />
          <el-option label="最近 30 天" value="30" />
          <el-option label="全部" value="all" />
        </el-select>
        <el-button
          type="success"
          plain
          @click="handleExport"
          :loading="exportLoading"
          v-hasPermi="['channel:event:export']"
        >
          <Icon icon="ep:download" class="mr-5px" /> 导出
        </el-button>
      </div>
    </div>

    <!-- 快捷筛选：把「翻了什么账」按业务归类，不用自己拼条件 -->
    <div class="mb-10px flex flex-wrap items-center gap-8px">
      <el-radio-group v-model="scope" size="small" @change="handleScopeChange">
        <el-radio-button value="all">全部</el-radio-button>
        <el-radio-button value="money">改了钱</el-radio-button>
        <el-radio-button value="remove">删除 / 作废</el-radio-button>
        <el-radio-button value="system">系统自动</el-radio-button>
      </el-radio-group>
      <el-input-number
        v-model="queryParams.opportunityId"
        :controls="false"
        :min="1"
        placeholder="商机编号"
        class="!w-140px"
        @change="handleQuery"
      />
      <el-date-picker
        v-model="queryParams.createTime"
        value-format="YYYY-MM-DD HH:mm:ss"
        type="daterange"
        start-placeholder="开始日期"
        end-placeholder="结束日期"
        :default-time="[new Date(1970, 0, 1, 0, 0, 0), new Date(1970, 0, 1, 23, 59, 59)]"
        class="!w-220px"
        @change="handleQuery"
      />
      <el-button size="small" @click="handleQuery"><Icon icon="ep:search" class="mr-4px" />搜索</el-button>
      <el-button size="small" @click="resetQuery"><Icon icon="ep:refresh" class="mr-4px" />重置</el-button>
    </div>

    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table row-key="id" v-else v-loading="loading" :data="list" :stripe="true">
      <el-table-column label="时间" width="170">
        <template #default="{ row }">
          <div>{{ formatFull(row.occurredTime || row.createTime) }}</div>
          <div class="text-12px text-[var(--ap-ink-3,var(--el-text-color-secondary))] dark:text-[var(--el-text-color-secondary)]">
            {{ formatPast(row.occurredTime || row.createTime) }}
          </div>
        </template>
      </el-table-column>
      <el-table-column label="谁" width="120">
        <template #default="{ row }">
          <span v-if="!row.actorUserId">系统自动</span>
          <span v-else>{{ userName(row.actorUserId) || '—' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="动作" width="130">
        <template #default="{ row }">
          <!-- 04 的规则：状态优先「圆点 + 文字」，不用浅底标签 -->
          <span class="ev-action">
            <span class="ev-dot" :class="`is-${actionMeta(row.action).tagType}`"></span>
            {{ actionMeta(row.action).label }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="对象" width="160">
        <template #default="{ row }">
          <span>{{ targetLabel(row.targetType) || '—' }}</span>
          <span
            v-if="row.targetId"
            class="ml-4px text-12px text-[var(--ap-ink-3,var(--el-text-color-secondary))] dark:text-[var(--el-text-color-secondary)]"
            >#{{ row.targetId }}</span
          >
        </template>
      </el-table-column>
      <el-table-column label="变化" min-width="320">
        <template #default="{ row }">
          <div class="tl-summary">{{ row.summary || '—' }}</div>
          <div v-if="statePairs(row).length" class="tl-states">
            <span v-for="pair in statePairs(row)" :key="pair.label" class="tl-state">
              <span class="tl-state-label">{{ pair.label }}</span>
              <span class="tl-from">{{ pair.from }}</span>
              <Icon icon="ep:right" class="tl-arrow" />
              <span class="tl-to">{{ pair.to }}</span>
            </span>
          </div>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty :image-size="80">
          <template #description>
            <div>这段时间没有改动记录</div>
            <div
              v-if="scope !== 'all' || timeScope !== 'all' || queryParams.opportunityId"
              class="mt-4px text-13px text-[var(--ap-ink-3,var(--el-text-color-secondary))]"
            >
              当前有筛选条件：{{ scopeLabel }} · {{ timeScopeLabel }}
            </div>
          </template>
          <el-button
            v-if="scope !== 'all' || timeScope !== 'all' || queryParams.opportunityId"
            type="primary"
            plain
            @click="resetQuery"
            >清空筛选</el-button
          >
        </el-empty>
      </template>
    </el-table>
    <!-- 有人问「一共改了多少次」时，点页码不如直接看到总数：这里补一句 -->
    <div v-if="!firstLoading && total > 0" class="ev-total">
      共 <b class="ev-total__num">{{ total }}</b> 条改动记录
      <span v-if="hasFilter" class="ev-total__scope">（{{ scopeLabel }} · {{ timeScopeLabel }}）</span>
    </div>
    <Pagination
      :total="total"
      v-model:page="queryParams.pageNo"
      v-model:limit="queryParams.pageSize"
      @pagination="getList"
    />
  </ContentWrap>
</template>

<script setup lang="ts">
import download from '@/utils/download'
import { EventApi, Event } from '@/api/channel/event'
import { useChannelNames } from '../components/useChannelNames'
import {
  actionMeta,
  targetLabel,
  statePairs as eventStatePairs
} from '../components/useChannelEvent'

/**
 * 系统日志（原「事件」页）：业务数据的改动记录。
 * 动作/对象/字段变化都用中文标签，不把 task / cancel / stale_opportunity 这种英文码漏出来（样稿 04、19）。
 */
defineOptions({ name: 'ChannelEvent' })

const message = useMessage()

const loading = ref(true)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<Event[]>([])
const total = ref(0)
const exportLoading = ref(false)
/** 业务归类：全部 / 改了钱 / 删除作废 / 系统自动 */
const scope = ref<'all' | 'money' | 'remove' | 'system'>('all')
const timeScope = ref<'7' | '30' | 'all'>('7')

const { userName, partyName, contractName, loadUsers, loadParties, loadContracts } =
  useChannelNames()

const statePairs = (row: Event) => eventStatePairs(row, { partyName, contractName })

const SCOPE_LABEL: Record<string, string> = {
  all: '全部',
  money: '改了钱',
  remove: '删除 / 作废',
  system: '系统自动'
}
const TIME_LABEL: Record<string, string> = { '7': '最近 7 天', '30': '最近 30 天', all: '全部时间' }
/** 当前是否带筛选：空状态提示与总数说明都据此判断 */
const hasFilter = computed(
  () => scope.value !== 'all' || timeScope.value !== 'all' || !!queryParams.opportunityId
)

const scopeLabel = computed(() => SCOPE_LABEL[scope.value] ?? '全部')
const timeScopeLabel = computed(() => TIME_LABEL[timeScope.value] ?? '')

const queryParams = reactive<any>({
  pageNo: 1,
  pageSize: 10,
  opportunityId: undefined,
  createTime: [],
  targetTypes: undefined,
  actions: undefined,
  actorUserId: undefined
})

/** 快捷筛选落到后端条件上（改了钱 = 动过应收/到账/核销/开票） */
const applyScope = () => {
  queryParams.targetTypes = undefined
  queryParams.actions = undefined
  queryParams.actorUserId = undefined
  if (scope.value === 'money') {
    queryParams.targetTypes = ['receivable_plan', 'receipt', 'receipt_allocation', 'invoice']
  } else if (scope.value === 'remove') {
    queryParams.actions = ['delete', 'void', 'reverse']
  } else if (scope.value === 'system') {
    queryParams.actorUserId = 0
  }
  if (timeScope.value === 'all') {
    queryParams.createTime = []
  } else if (!queryParams.createTime?.length) {
    const days = Number(timeScope.value)
    const now = new Date()
    const from = new Date(now.getTime() - days * 86400000)
    const pad = (n: number) => String(n).padStart(2, '0')
    const fmt = (d: Date) =>
      `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(
        d.getMinutes()
      )}:${pad(d.getSeconds())}`
    queryParams.createTime = [fmt(from), fmt(now)]
  }
}

const getList = async () => {
  loading.value = true
  try {
    const data = await EventApi.getEventPage(queryParams)
    list.value = data.list
    total.value = data.total
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

const handleQuery = () => {
  queryParams.pageNo = 1
  if (timeScope.value !== 'all') {
    queryParams.createTime = []
  }
  applyScope()
  getList()
}

const handleScopeChange = () => {
  queryParams.pageNo = 1
  if (timeScope.value !== 'all') {
    queryParams.createTime = []
  }
  applyScope()
  getList()
}

const resetQuery = () => {
  scope.value = 'all'
  timeScope.value = '7'
  queryParams.opportunityId = undefined
  queryParams.createTime = []
  handleScopeChange()
}

/** 审计信息用完整时间 */
const formatFull = (value?: number | null) => {
  if (!value) return '—'
  const d = new Date(value)
  if (Number.isNaN(d.getTime())) return '—'
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(
    d.getHours()
  )}:${pad(d.getMinutes())}`
}

/** 扫读用「x 分钟前 / x 天前」 */
const formatPast = (value?: number | null) => {
  if (!value) return ''
  const diff = Date.now() - value
  if (diff < 60000) return '刚刚'
  if (diff < 3600000) return `${Math.floor(diff / 60000)} 分钟前`
  if (diff < 86400000) return `${Math.floor(diff / 3600000)} 小时前`
  return `${Math.floor(diff / 86400000)} 天前`
}

const handleExport = async () => {
  try {
    await message.exportConfirm()
    exportLoading.value = true
    const data = await EventApi.exportEvent(queryParams)
    download.excel(data, '系统日志.xls')
  } catch {
  } finally {
    exportLoading.value = false
  }
}

onMounted(async () => {
  applyScope()
  await Promise.all([loadUsers(), loadParties(), loadContracts()])
  getList()
})
</script>

<style scoped>
.ev-action {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
.ev-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  flex: none;
  background: var(--el-color-info);
}
.ev-dot.is-primary {
  background: var(--el-color-primary);
}
.ev-dot.is-success {
  background: var(--el-color-success);
}
.ev-dot.is-warning {
  background: var(--el-color-warning);
}
.ev-dot.is-danger {
  background: var(--el-color-danger);
}
.tl-summary {
  color: var(--el-text-color-primary);
}
.tl-states {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 14px;
  margin-top: 4px;
  font-size: 12px;
}
.tl-state {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}
.tl-state-label {
  color: #5c6066;
}
.tl-from {
  color: var(--el-text-color-secondary);
  text-decoration: line-through;
}
.tl-arrow {
  color: var(--el-text-color-placeholder);
}
.tl-to {
  color: var(--el-color-primary);
}
</style>

<style lang="scss" scoped>
.ev-total {
  margin-top: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.ev-total__num {
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-regular);
}

.ev-total__scope {
  margin-left: 4px;
}
</style>
