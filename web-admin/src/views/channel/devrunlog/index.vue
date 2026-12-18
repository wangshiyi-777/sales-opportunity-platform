<template>
  <ContentWrap>
    <!-- 当天汇总：R3-08 口径与列表一致——同步默认是例行任务、列表默认折叠，这里括号写清楚 -->
    <div class="dev-log__summary">
      <span
        >同步 <b>{{ today.catalog_sync?.total ?? 0 }}</b> 次<template
          v-if="Number(today.catalog_sync?.failed ?? 0)"
          >（失败 {{ today.catalog_sync.failed }}）</template
        ><i class="dev-log__muted"> · 例行任务</i></span
      >
      <span
        >分析 成功 <b>{{ today.analysis?.success ?? 0 }}</b> / 失败
        <b class="dev-log__bad">{{ today.analysis?.failed ?? 0 }}</b></span
      >
      <span
        >推荐 <b>{{ today.suggest?.total ?? 0 }}</b></span
      >
      <span
        >审查 <b>{{ today.review?.total ?? 0 }}</b></span
      >
      <span
        >今日用量 <b>{{ (statusBar?.tokensUsed ?? 0).toLocaleString('zh-CN') }}</b> /
        {{ (statusBar?.tokensBudget ?? 0).toLocaleString('zh-CN') }}</span
      >
    </div>

    <!-- 快捷切换 -->
    <el-radio-group v-model="quick" class="mb-12px" @change="handleQuery">
      <el-radio-button value="">全部</el-radio-button>
      <el-radio-button value="operation">人工操作</el-radio-button>
      <el-radio-button value="task">系统任务</el-radio-button>
      <el-radio-button value="ai">AI 调用</el-radio-button>
      <el-radio-button value="failed">只看失败</el-radio-button>
    </el-radio-group>

    <div class="dev-log__filter">
      <el-select
        v-model="queryParams.action"
        placeholder="动作"
        clearable
        class="!w-160px"
        @change="handleQuery"
      >
        <el-option v-for="(label, key) in ACTION_LABEL" :key="key" :label="label" :value="key" />
      </el-select>
      <el-select
        v-model="queryParams.triggerType"
        placeholder="触发方式"
        clearable
        class="!w-120px"
        @change="handleQuery"
      >
        <el-option
          v-for="(label, key) in RUN_TRIGGER_LABEL"
          :key="key"
          :label="label"
          :value="key"
        />
      </el-select>
      <el-select
        v-model="queryParams.operator"
        placeholder="操作人"
        clearable
        filterable
        class="!w-150px"
        @change="handleQuery"
      >
        <el-option
          v-for="user in operators"
          :key="user.id"
          :label="user.nickname"
          :value="user.id"
        />
      </el-select>
      <el-input
        v-model="queryParams.targetKeyword"
        placeholder="搜仓库 / 项目 / 合并请求"
        clearable
        class="!w-220px"
        @keyup.enter="handleQuery"
        @clear="handleQuery"
      />
      <el-date-picker
        v-model="timeRange"
        type="datetimerange"
        range-separator="~"
        start-placeholder="开始时间"
        end-placeholder="结束时间"
        value-format="YYYY-MM-DD HH:mm:ss"
        class="!w-360px"
        @change="handleQuery"
      />
      <el-checkbox v-model="showRoutine" class="mr-8px" @change="handleQuery"
        >显示例行任务</el-checkbox
      >
      <el-button @click="handleQuery">刷新</el-button>
    </div>

    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table
      v-else
      v-loading="loading"
      :data="list"
      row-key="id"
      lazy
      :load="loadTreeChildren"
      :tree-props="{ children: 'children', hasChildren: 'hasChildren' }"
      :row-class-name="rowClass"
    >
      <el-table-column label="时间" width="150">
        <template #default="{ row }">
          <el-tooltip :content="fullTime(row.startedTime)" placement="top">
            <span>{{ clock(row.startedTime) }}</span>
          </el-tooltip>
        </template>
      </el-table-column>
      <el-table-column label="谁" width="130">
        <template #default="{ row }">
          {{ operatorText(row) }} · {{ runTriggerLabel(row.triggerType) }}
        </template>
      </el-table-column>
      <el-table-column label="动作" width="140">
        <template #default="{ row }">
          <el-tag size="small" :type="row.category === 'operation' ? 'warning' : 'info'">{{
            actionLabel(row.action || row.type)
          }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="对象 · 内容" min-width="300">
        <template #default="{ row }">
          <div class="dev-log__line1">{{ targetsText(row) }}</div>
          <div class="dev-log__line2">{{ contentText(row) }}</div>
        </template>
      </el-table-column>
      <el-table-column label="结果" min-width="260">
        <template #default="{ row }">
          <div class="dev-log__line1">
            <el-tag size="small" :type="runStatusTag(row.status)">{{
              runStatusLabel(row.status)
            }}</el-tag>
            {{ row.summary || '—' }}
            <el-progress
              v-if="row.status === 'running' && row.progressTotal"
              :percentage="Math.round(((row.progressDone ?? 0) / row.progressTotal) * 100)"
              :stroke-width="4"
            />
          </div>
          <!-- P1：列表第二行失败时只显示 errorHint（怎么办），原始 error 不进列表，只在明细「技术详情」折叠里看 -->
          <div v-if="row.errorHint || changesText(row)" class="dev-log__line2">
            <span v-if="row.errorHint">{{ row.errorHint }}</span>
            <span v-else>{{ changesText(row) }}</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="80" align="center">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDetail(row)">明细</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      v-model:current-page="queryParams.pageNo"
      v-model:page-size="queryParams.pageSize"
      :total="total"
      layout="total, prev, pager, next, sizes"
      class="mt-12px justify-end"
      @current-change="getList"
      @size-change="handleQuery"
    />

    <!-- 右侧详情：动作 / 内容 / 结果 / 失败原因和怎么办 / 关联 -->
    <el-drawer v-model="detailVisible" title="日志详情" size="640px">
      <template v-if="detail">
        <div class="dev-log__block">
          <div class="dev-log__block-title">动作</div>
          <el-tag size="small">{{ actionLabel(detail.log?.action || detail.log?.type) }}</el-tag>
          <span class="ml-8px"
            >{{ operatorText(detail.log) }} · {{ runTriggerLabel(detail.log?.triggerType) }}</span
          >
          <span class="dev-log__muted ml-8px">{{ fullTime(detail.log?.startedTime) }}</span>
        </div>
        <div v-if="targets(detail.log).length" class="dev-log__block">
          <div class="dev-log__block-title">对象</div>
          <div v-for="(item, index) in targets(detail.log)" :key="index"
            >{{ targetTypeLabel(item.type) }}：{{ item.name || item.id }}</div
          >
        </div>
        <div v-if="contents(detail.log).length" class="dev-log__block">
          <div class="dev-log__block-title">内容</div>
          <div v-for="(item, index) in contents(detail.log)" :key="index"
            >{{ item.label }}：{{ item.value }}</div
          >
        </div>
        <div class="dev-log__block">
          <div class="dev-log__block-title">结果</div>
          <el-tag size="small" :type="runStatusTag(detail.log?.status)">{{
            runStatusLabel(detail.log?.status)
          }}</el-tag>
          <span class="ml-8px">{{ detail.log?.summary || '—' }}</span>
          <div v-for="(item, index) in changes(detail.log)" :key="index" class="dev-log__muted">
            {{ item.target }} 的{{ item.field }}：{{ item.before }} → {{ item.after }}
          </div>
        </div>
        <div v-if="detail.log?.error" class="dev-log__block">
          <div class="dev-log__block-title">失败原因和怎么办</div>
          <!-- F-17：概览直接用后端落库的中文 summary / errorHint，前端不再手抄一份 errorReason 去猜 -->
          <div class="dev-log__bad">{{
            detail.log?.summary || operatorFriendlySummary(detail.log)
          }}</div>
          <div>怎么办：{{ detail.log.errorHint || '把原始错误发给管理员' }}</div>
          <el-collapse class="mt-8px">
            <el-collapse-item title="技术详情（原始错误）">
              <pre class="dev-log__output">{{ detail.log.error }}</pre>
            </el-collapse-item>
          </el-collapse>
        </div>
        <div v-if="detail.children?.length" class="dev-log__block">
          <div class="dev-log__block-title">子记录（失败排前面）</div>
          <el-table :data="sortedChildren" size="small">
            <el-table-column label="对象" min-width="140">
              <template #default="{ row }">{{ row.repositoryName || '全部仓库' }}</template>
            </el-table-column>
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag size="small" :type="runStatusTag(row.status)">{{
                  runStatusLabel(row.status)
                }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="结果" min-width="240" prop="summary" show-overflow-tooltip />
            <el-table-column label="怎么办" min-width="200" show-overflow-tooltip>
              <template #default="{ row }">
                <!-- 这一列展示的是 errorHint（怎么办），不是原始错误；原始错误只在明细「技术详情」折叠里 -->
                {{ row.errorHint || '—' }}
              </template>
            </el-table-column>
          </el-table>
        </div>
        <div v-if="detail.aiRuns?.length" class="dev-log__block">
          <div class="dev-log__block-title">AI 调用</div>
          <el-collapse>
            <el-collapse-item
              v-for="run in detail.aiRuns"
              :key="run.id"
              :title="`${agentLabel(run.agent_code)} · ${run.status} · 用量 ${(run.input_tokens ?? 0) + (run.output_tokens ?? 0)}`"
            >
              <div class="dev-log__muted"
                >模型 {{ run.model_id }} · 耗时 {{ run.duration_ms }}ms</div
              >
              <div
                v-for="(line, index) in renderAiOutput(run.output_content)"
                :key="index"
                class="dev-log__muted"
                >· {{ line }}</div
              >
              <el-collapse class="mt-5px">
                <el-collapse-item title="原始输出">
                  <pre class="dev-log__output">{{ sanitizeText(run.output_content) }}</pre>
                </el-collapse-item>
              </el-collapse>
            </el-collapse-item>
          </el-collapse>
        </div>
        <div v-if="detail.log?.triggerRunId" class="dev-log__block">
          <div class="dev-log__block-title">关联</div>
          <el-link type="primary" @click="openDetail({ id: detail.log.triggerRunId } as DevRunLog)"
            >由记录 #{{ detail.log.triggerRunId }} 触发</el-link
          >
        </div>
      </template>
    </el-drawer>
  </ContentWrap>
</template>

<script setup lang="ts">
import { DevRunLogApi, type DevRunLog, type DevStatusBar } from '@/api/channel/devrunlog'
import {
  ACTION_LABEL,
  actionLabel,
  agentLabel,
  fullTime,
  runStatusLabel,
  runStatusTag,
  runTriggerLabel,
  targetTypeLabel,
  RUN_TRIGGER_LABEL
} from '../dev/devLabels'
import { usePoll } from '../dev/usePoll'
import { formatDateTime } from '../components/useChannelFormat'
import { getSimpleUserList, type UserVO } from '@/api/system/user'

defineOptions({ name: 'ChannelDevRunLog' })

const route = useRoute()
const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<DevRunLog[]>([])
const total = ref(0)
const statusBar = ref<DevStatusBar>()
const quick = ref('')
const timeRange = ref<[string, string]>()
const detailVisible = ref(false)
const detail = ref<any>()
/** 例行任务：定时同步 / 拉取代码的成功记录（如「定时拉取成功」），默认不显示，由后端 excludeRoutine 在数据库层过滤 */
const showRoutine = ref(false)
/** 打码占位符不给人看 */
const sanitizeText = (text?: string | null) =>
  String(text ?? '').replace(/\[FILE_PATH_REDACTED\]/g, '（路径已打码）')
const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  action: '',
  triggerType: '',
  operator: undefined as number | undefined,
  targetKeyword: '',
  repositoryId: route.query.repositoryId ? Number(route.query.repositoryId) : undefined,
  parentOnly: true
})

const today = ref<Record<string, { total: number; success: number; failed: number }>>({})
const AI_ACTIONS = ['analysis', 'deep_analysis', 'suggest', 'review', 'scope_check']

/** F-34：操作人筛选改成下拉，不再让用户输操作人编号；「谁」列也显示姓名 */
const operators = ref<UserVO[]>([])
const operatorNameMap = computed(() => {
  const map: Record<number, string> = {}
  for (const user of operators.value)
    map[user.id] = user.nickname || user.username || `用户 ${user.id}`
  return map
})
const operatorText = (row?: { operator?: number | null; operatorName?: string | null } | null) => {
  // 后端 fillNames 已回填昵称（F-34），没有时再退回本地字典 / 编号兜底
  if (row?.operatorName) return row.operatorName
  const id = row?.operator
  if (!id || id === 0) return '系统'
  return operatorNameMap.value[id] ?? `用户 ${id}`
}
/** 详情里没有 summary 时也尽量给一句人话，避免只甩原始错误 */
const operatorFriendlySummary = (
  row?: { summary?: string | null; errorHint?: string | null } | null
) => row?.summary || row?.errorHint || '这次运行失败了'

/** R3-13：时间统一走 useChannelFormat.formatDateTime（今年内 MM-DD HH:mm / 跨年带年 / 今天 HH:mm） */
const clock = (value?: string | null) => (value ? formatDateTime(value) : '—')
const sortedChildren = computed(() =>
  [...(detail.value?.children ?? [])].sort((a: any, b: any) =>
    a.status === 'failed' && b.status !== 'failed'
      ? -1
      : b.status === 'failed' && a.status !== 'failed'
        ? 1
        : 0
  )
)
const rowClass = ({ row }: any) => (row.status === 'failed' ? 'dev-log__row-failed' : '')

const parseJson = (value?: string | null) => {
  if (!value) return []
  try {
    const parsed = JSON.parse(value)
    return Array.isArray(parsed) ? parsed : []
  } catch {
    return []
  }
}
const targets = (row?: DevRunLog | null) => parseJson(row?.targetsJson)
const contents = (row?: DevRunLog | null) => parseJson(row?.contentJson)
const changes = (row?: DevRunLog | null) => parseJson(row?.changesJson)
const targetsText = (row: DevRunLog) => {
  const items = targets(row)
  if (items.length) {
    return items.map((item: any) => item.name || item.id).join(' → ')
  }
  return row.repositoryName || '全部仓库'
}
const contentText = (row: DevRunLog) =>
  contents(row)
    .map((item: any) => `${item.label}：${item.value}`)
    .join(' · ') || ''
const changesText = (row: DevRunLog) =>
  changes(row)
    .map((item: any) => `${item.target} ${item.field}：${item.before} → ${item.after}`)
    .join('；')

/** AI 输出按要点渲染（不直接甩原始 JSON） */
const renderAiOutput = (raw?: string | null): string[] => {
  const content = sanitizeText(raw)
  if (!content) return []
  try {
    const parsed = JSON.parse(content)
    const lines: string[] = []
    if (parsed.oneLine) lines.push(`结论：${parsed.oneLine}`)
    if (parsed.projectType) lines.push(`类型：${parsed.projectType}`)
    if (parsed.summary) lines.push(`结论：${parsed.summary}`)
    if (parsed.positioning) lines.push(`定位：${parsed.positioning}`)
    if (Array.isArray(parsed.features)) lines.push(`功能：${parsed.features.length} 条`)
    if (Array.isArray(parsed.rules)) lines.push(`业务规则：${parsed.rules.length} 条`)
    if (Array.isArray(parsed.concerns)) lines.push(`疑点：${parsed.concerns.length} 条`)
    if (parsed.candidateName) lines.push(`选中：${parsed.candidateName}`)
    if (parsed.reason) lines.push(`理由：${parsed.reason}`)
    if (parsed.blockerCount !== undefined)
      lines.push(
        `问题：${(parsed.blockerCount ?? 0) + (parsed.majorCount ?? 0) + (parsed.minorCount ?? 0)} 个`
      )
    return lines.length ? lines : [String(content).slice(0, 200)]
  } catch {
    return [String(content).slice(0, 200)]
  }
}
const getList = async () => {
  loading.value = true
  try {
    const params: any = {
      pageNo: queryParams.pageNo,
      pageSize: queryParams.pageSize,
      action: queryParams.action || undefined,
      triggerType: queryParams.triggerType || undefined,
      operator: queryParams.operator,
      targetKeyword: queryParams.targetKeyword || undefined,
      repositoryId: queryParams.repositoryId,
      parentOnly: true,
      excludeRoutine: !showRoutine.value,
      startTime: timeRange.value?.[0],
      endTime: timeRange.value?.[1]
    }
    if (quick.value === 'operation' || quick.value === 'task') {
      params.category = quick.value
    } else if (quick.value === 'failed') {
      params.status = 'failed'
    } else if (quick.value === 'ai') {
      params.actionIn = AI_ACTIONS
    }
    const data = await DevRunLogApi.page(params)
    // R3-09：列表不再逐行请求明细。el-table lazy 模式下，只有 childCount>0 的行显示展开箭头，
    // 点击时才调 :load 拉子记录，避免每行 detail 的 N+1 与 5s 轮询放大。
    list.value = (data.list ?? []).map((row: DevRunLog) => ({
      ...row,
      hasChildren: !!row.childCount && row.childCount > 0
    }))
    total.value = data.total ?? 0
    await loadToday()
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}
const loadToday = async () => {
  statusBar.value = await DevRunLogApi.statusBar().catch(() => undefined)
  today.value = (statusBar.value as any)?.todaySummary ?? {}
}
const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}
const openDetail = async (row: DevRunLog) => {
  detail.value = await DevRunLogApi.get(row.id as number)
  detailVisible.value = true
}

// R3-09：el-table lazy 的树加载回调——展开某行时才拉它的子记录
const loadTreeChildren = async (
  row: DevRunLog,
  treeNode: any,
  resolve: (rows: DevRunLog[]) => void
) => {
  const id = row.id as number
  if (!id) {
    resolve([])
    return
  }
  try {
    const detailData = await DevRunLogApi.get(id)
    resolve(detailData.children ?? [])
  } catch {
    resolve([])
  }
  void treeNode
}

const poll = usePoll()
const loadOperators = async () => {
  try {
    operators.value = await getSimpleUserList()
  } catch {
    operators.value = []
  }
}
onMounted(async () => {
  loadOperators()
  await getList()
  // 从别处带 ?id= 跳进来：直接打开那一条的运行明细（研发日志页「查看运行记录」用）
  const focusId = route.query.id ? Number(route.query.id) : NaN
  if (Number.isFinite(focusId) && focusId > 0) {
    openDetail({ id: focusId } as DevRunLog).catch(() => undefined)
  }
  // R3-09：轮询只刷新「运行中」的行，其余行保持不动；没有运行中的行就停轮询。
  poll.start({
    interval: 5000,
    run: async () => {
      const running = list.value.filter((row) => row.status === 'running')
      if (!running.length) return false
      await Promise.all(
        running.map(async (row) => {
          try {
            const fresh = await DevRunLogApi.get(row.id as number)
            const log = fresh?.log
            if (log) {
              // 只合并运行相关的字段，绝不覆盖列表补出来的 repositoryName/operatorName/childCount（P1-10）
              for (const key of [
                'status',
                'progressDone',
                'progressTotal',
                'summary',
                'error',
                'errorHint',
                'startedTime',
                'endedTime',
                'durationMs',
                'inputTokens',
                'outputTokens'
              ] as const) {
                if (key in log && (log as any)[key] !== undefined)
                  (row as any)[key] = (log as any)[key]
              }
            }
          } catch {
            /* 忽略单行刷新失败，下一轮再试 */
          }
        })
      )
      return list.value.some((row) => row.status === 'running')
    }
  })
})
</script>

<style lang="scss" scoped>
.dev-log__summary {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  padding: 8px 12px;
  margin-bottom: 12px;
  font-size: 13px;
  background: var(--el-fill-color-light);
  border-radius: 4px;
}

.dev-log__filter {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
  flex-wrap: wrap;
}

.dev-log__bad {
  color: var(--el-color-danger);
}

.dev-log__muted {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.dev-log__line1 {
  color: var(--el-text-color-regular);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dev-log__line2 {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dev-log__block {
  padding: 10px 0;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.dev-log__block-title {
  font-weight: 600;
  margin-bottom: 6px;
}

.dev-log__output {
  background: var(--el-fill-color-light);
  padding: 8px;
  border-radius: 4px;
  font-size: 12px;
  max-height: 320px;
  overflow: auto;
  white-space: pre-wrap;
}

:deep(.dev-log__row-failed) {
  background: var(--el-color-danger-light-9);
}
</style>
