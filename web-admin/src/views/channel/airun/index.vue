<template>
  <ContentWrap class="airun">
    <!-- 熔断横幅：只要有模型处于熔断就醒目标红 -->
    <div v-if="breakers.length" class="airun__banner is-danger">
      <Icon icon="ep:warning-filled" class="airun__banner-icon" />
      <div class="airun__banner-body">
        <div class="airun__banner-title">AI 调用已熔断，以下模型已暂停调用</div>
        <div
          v-for="breaker in breakers"
          :key="breaker.modelId"
          class="airun__banner-item"
          :title="breaker.reason || ''"
        >
          {{ breakerModelLabel(breaker) }} 已熔断：{{ failKindLabel(breaker.failKind) }}，从
          {{ formatDateTime(breaker.startedTime) }} 起不再调用
          <!-- 设置页里也能直接恢复，不用再跑去研发设置（e2e-full v4 P1-15）；后端同样校验 channel:dev-setting:update -->
          <el-button
            v-hasPermi="['channel:dev-setting:update']"
            link
            type="primary"
            size="small"
            @click="resumeBreaker(breaker.modelId)"
            >恢复调用</el-button
          >
        </div>
      </div>
    </div>
    <div v-else class="airun__banner is-ok">
      <Icon icon="ep:circle-check-filled" class="airun__banner-icon" />
      <span>模型调用正常，暂无熔断</span>
    </div>

    <!-- 数字卡：全部来自真实模型调用流水 -->
    <div class="airun__stats">
      <div class="airun__stat">
        <span>今日调用</span>
        <b>{{ summary?.todayCount ?? 0 }}</b>
      </div>
      <div class="airun__stat">
        <span>今日 token</span>
        <b>{{ formatTokens(summary?.todayTokens) }}</b>
      </div>
      <div class="airun__stat" :class="{ 'is-bad': Number(summary?.todayFailed) > 0 }">
        <span>今日失败</span>
        <b>{{ summary?.todayFailed ?? 0 }}</b>
      </div>
      <div class="airun__stat">
        <span>近 7 天日均</span>
        <b>{{ formatTokens(summary?.weekAvgTokens) }}</b>
      </div>
    </div>

    <!-- 模型调用流水：每次模型调用都记，不管成败 -->
    <div class="airun__section-title">模型调用流水</div>
    <div class="airun__filter">
      <el-select v-model="callQuery.caller" placeholder="全部调用方" clearable class="!w-200px">
        <el-option
          v-for="item in CALLER_OPTIONS"
          :key="item.value"
          :label="item.label"
          :value="item.value"
        />
      </el-select>
      <el-select v-model="callQuery.status" placeholder="全部结果" clearable class="!w-160px">
        <el-option
          v-for="item in CALL_STATUS_OPTIONS"
          :key="item.value"
          :label="item.label"
          :value="item.value"
        />
      </el-select>
      <el-date-picker
        v-model="callQuery.range"
        value-format="YYYY-MM-DD HH:mm:ss"
        type="daterange"
        start-placeholder="开始时间"
        end-placeholder="结束时间"
        :default-time="[new Date(1970, 0, 1, 0, 0, 0), new Date(1970, 0, 1, 23, 59, 59)]"
        class="!w-240px"
      />
      <el-button @click="handleCallQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
      <el-button @click="resetCallQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
    </div>

    <el-table v-loading="callLoading" :data="callList" :stripe="true">
      <el-table-column label="时间" width="140">
        <template #default="{ row }">{{ formatDateTime(row.startedTime) }}</template>
      </el-table-column>
      <el-table-column label="模型" width="160" show-overflow-tooltip>
        <template #default="{ row }">{{ modelLabel(row) }}</template>
      </el-table-column>
      <el-table-column label="调用方" width="150">
        <template #default="{ row }">{{ callerLabel(row.caller) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="130">
        <template #default="{ row }">
          <el-tag size="small" :type="callStatusTag(row.status)">{{
            callStatusLabel(row.status)
          }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="耗时" width="100" align="right">
        <template #default="{ row }">{{ formatDuration(row.durationMs) }}</template>
      </el-table-column>
      <el-table-column label="token" width="120" align="right">
        <template #default="{ row }">
          {{ row.tokensEstimated ? '≈' : '' }}{{ formatTokens(tokensOf(row)) }}
        </template>
      </el-table-column>
      <el-table-column label="失败原因" min-width="200" show-overflow-tooltip>
        <template #default="{ row }">
          <span v-if="row.status === 'succeeded'" class="airun__muted">—</span>
          <span v-else class="airun__bad">
            {{ failKindLabel(row.failKind) }}
            <span v-if="row.errorMessage" class="airun__muted">
              · {{ friendlyCallError(row.errorMessage) }}</span
            >
          </span>
        </template>
      </el-table-column>
    </el-table>

    <Pagination
      :total="callTotal"
      v-model:page="callQuery.pageNo"
      v-model:limit="callQuery.pageSize"
      @pagination="getCallList"
    />

    <!-- 业务运行记录：AI 业务动作的结果（渠道商机管理平台自己的表） -->
    <div class="airun__section-title">业务运行记录</div>
    <div class="airun__filter">
      <el-select v-model="queryParams.agentCode" placeholder="全部助手" clearable class="!w-160px">
        <el-option v-for="(label, code) in AGENT_LABELS" :key="code" :label="label" :value="code" />
      </el-select>
      <el-checkbox v-model="onlyFailed" label="只看失败" />
      <el-date-picker
        v-model="queryParams.createTime"
        value-format="YYYY-MM-DD HH:mm:ss"
        type="daterange"
        start-placeholder="开始日期"
        end-placeholder="结束日期"
        :default-time="[new Date(1970, 0, 1, 0, 0, 0), new Date(1970, 0, 1, 23, 59, 59)]"
        class="!w-240px"
      />
      <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
      <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
    </div>

    <!-- 列表：只留人看得懂的列，原始 JSON 收进「明细」 -->
    <el-table v-loading="loading" :data="list" :stripe="true">
      <el-table-column label="时间" width="150">
        <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="助手" width="150">
        <template #default="{ row }">{{ agentLabel(row.agentCode) }}</template>
      </el-table-column>
      <el-table-column label="结果" width="180">
        <template #default="{ row }">
          <el-tag size="small" :type="statusTag(row.status)">{{ statusLabel(row.status) }}</el-tag>
          <span v-if="row.status === 'succeeded'" class="airun__adopt">
            {{ adoptionLabel(row.adoptionStatus) }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="token" width="120" align="right">
        <template #default="{ row }">{{ formatTokens(tokensOf(row)) }}</template>
      </el-table-column>
      <el-table-column label="耗时" width="100" align="right">
        <template #default="{ row }">{{ formatDuration(row.durationMs) }}</template>
      </el-table-column>
      <el-table-column label="摘要" min-width="200" show-overflow-tooltip>
        <template #default="{ row }">
          {{ row.status === 'failed' ? row.errorSummary || '调用失败' : '—' }}
        </template>
      </el-table-column>
      <el-table-column label="操作" width="90">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDetail(row)">明细</el-button>
        </template>
      </el-table-column>
    </el-table>

    <Pagination
      :total="total"
      v-model:page="queryParams.pageNo"
      v-model:limit="queryParams.pageSize"
      @pagination="getList"
    />

    <!-- 明细：原始输入 / 输出放这里，不占列表 -->
    <el-drawer v-model="detailVisible" title="调用明细" size="640px">
      <template v-if="detail">
        <div class="airun__block">
          <div class="airun__block-title">助手</div>
          <div>{{ agentLabel(detail.agentCode) }}</div>
        </div>
        <div class="airun__block">
          <div class="airun__block-title">时间</div>
          <div
            >{{ formatDateTime(detail.createTime) }} · 耗时
            {{ formatDuration(detail.durationMs) }}</div
          >
        </div>
        <div v-if="detail.errorSummary" class="airun__block">
          <div class="airun__block-title">错误</div>
          <div class="airun__bad">{{ detail.errorSummary }}</div>
        </div>
        <div v-if="detail.outputContent" class="airun__block">
          <div class="airun__block-title">AI 产出</div>
          <pre class="airun__pre">{{ pretty(detail.outputContent) }}</pre>
        </div>
        <div v-if="detail.inputReferences" class="airun__block">
          <div class="airun__block-title">输入引用</div>
          <pre class="airun__pre">{{ pretty(detail.inputReferences) }}</pre>
        </div>
      </template>
    </el-drawer>
  </ContentWrap>
</template>

<script setup lang="ts">
import { AiRunApi, AiRun, AiRunSummary, AiCallLog, AiCallBreaker } from '@/api/channel/airun'
import { formatDateTime } from '../components/useChannelFormat'
import { DevRepositoryApi } from '@/api/channel/devrepository'

/**
 * 调用监控。
 *
 * 分两块，标题分清楚：
 * - 「模型调用流水」读真实调用流水 channel_ai_call_log（每次模型调用都记，不管成败），
 *   顶部数字卡与熔断横幅也来自它 —— 余额耗尽、熔断在这里能看到。
 * - 「业务运行记录」是 AI 业务动作的结果表 channel_ai_run（保留）。
 */
defineOptions({ name: 'ChannelAiRun' })

/** 助手编码 → 中文（拿不到的保留原样，至少不是一列编码） */
const AGENT_LABELS: Record<string, string> = {
  repo_analysis: '仓库分析',
  repo_match_judge: '仓库归属判断',
  handle_concern: '处理疑点',
  assistant: '业务助手'
}
const agentLabel = (code?: string) => (code ? (AGENT_LABELS[code] ?? code) : '—')

/** 调用方编码 → 中文（与「开发设置」页口径一致） */
const CALLER_OPTIONS: { value: string; label: string }[] = [
  { value: 'repo_analysis', label: '仓库速览' },
  { value: 'repo_match', label: '推荐判定' },
  { value: 'repo_deep_planner', label: '深度分析·划模块' },
  { value: 'repo_deep_module', label: '深度分析·读模块' },
  { value: 'repo_deep_summary', label: '深度分析·汇总' },
  { value: 'deep_module', label: '深度分析·读模块（旧）' },
  { value: 'deep_summary', label: '深度分析·汇总（旧）' },
  { value: 'ai_review', label: '代码审查' },
  { value: 'scope_check', label: '范围对照' },
  { value: 'import_rows', label: '导入识别' },
  { value: 'assistant', label: '业务助手' },
  { value: 'channel_assistant', label: '业务助手' },
  { value: 'channel_assistant_genui', label: '业务助手(卡片)' },
  { value: 'inbox_parse', label: '随手记拆单' },
  { value: 'excel_import', label: 'Excel导入' },
  { value: 'dev_repo_analysis', label: '代码分析' },
  { value: 'mobile_intent', label: '移动端·意图' },
  { value: 'unknown', label: '未知' }
]
const callerLabel = (code?: string) =>
  code ? (CALLER_OPTIONS.find((item) => item.value === code)?.label ?? code) : '—'

/** 失败原因分类 → 人话 */
const FAIL_KIND_LABELS: Record<string, string> = {
  NO_MODEL: '没配模型',
  NO_BALANCE: '余额不足',
  AUTH: '密钥失效',
  RATE_LIMIT: '模型限流',
  TIMEOUT: '请求超时',
  NETWORK: '网络不通',
  SERVER: '服务端错误',
  EMPTY: '空响应',
  PARSE: '输出格式不对',
  BLOCKED: '未调用·已熔断'
}
const failKindLabel = (kind?: string) => (kind ? (FAIL_KIND_LABELS[kind] ?? kind) : '未知')

const CALL_STATUS_OPTIONS: { value: string; label: string }[] = [
  { value: 'succeeded', label: '成功' },
  { value: 'failed', label: '失败' },
  { value: 'blocked', label: '未调用·已熔断' }
]
const CALL_STATUS_LABELS: Record<string, string> = {
  succeeded: '成功',
  failed: '失败',
  blocked: '未调用·已熔断'
}
const callStatusLabel = (status?: string) => (status ? (CALL_STATUS_LABELS[status] ?? status) : '—')
const callStatusTag = (status?: string) =>
  status === 'succeeded' ? 'success' : status === 'blocked' ? 'info' : 'danger'

/** 模型显示名：优先用配置的模型名，否则退回编号 */
const modelLabel = (row: { modelName?: string; modelId?: number }) =>
  row.modelName || (row.modelId ? `模型 #${row.modelId}` : '—')
const breakerModelLabel = (breaker: AiCallBreaker) =>
  breaker.modelName || (breaker.modelId ? `模型 #${breaker.modelId}` : '未知模型')

const STATUS_LABELS: Record<string, string> = {
  running: '进行中',
  succeeded: '成功',
  failed: '失败',
  cancelled: '已取消'
}
const statusLabel = (status?: string) => (status ? (STATUS_LABELS[status] ?? status) : '—')
const statusTag = (status?: string) =>
  status === 'failed'
    ? 'danger'
    : status === 'succeeded'
      ? 'success'
      : status === 'running'
        ? 'warning'
        : 'info'

const ADOPTION_LABELS: Record<string, string> = {
  pending: '待处理',
  accepted: '已采纳',
  rejected: '已忽略'
}
const adoptionLabel = (status?: string) => (status ? (ADOPTION_LABELS[status] ?? status) : '')

const summary = ref<AiRunSummary>()
const breakers = computed<AiCallBreaker[]>(() => summary.value?.breakers ?? [])

// ---- 模型调用流水 ----
const callLoading = ref(false)
const callList = ref<AiCallLog[]>([])
const callTotal = ref(0)
const callQuery = reactive({
  pageNo: 1,
  pageSize: 20,
  caller: undefined as string | undefined,
  status: undefined as string | undefined,
  range: [] as string[]
})

// ---- 业务运行记录 ----
const loading = ref(false)
const list = ref<AiRun[]>([])
const total = ref(0)
const onlyFailed = ref(false)
const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  agentCode: undefined as string | undefined,
  status: undefined as string | undefined,
  createTime: [] as string[]
})

const tokensOf = (row: { inputTokens?: number; outputTokens?: number }) =>
  Number(row.inputTokens ?? 0) + Number(row.outputTokens ?? 0)
/** token 用千分位 */
const formatTokens = (value?: number) => Number(value ?? 0).toLocaleString('zh-CN')
const formatDuration = (ms?: number) => {
  const num = Number(ms ?? 0)
  if (!num) return '—'
  return num >= 1000 ? `${(num / 1000).toFixed(1)} 秒` : `${num} 毫秒`
}

const pretty = (text?: string | null) => {
  if (!text) return ''
  try {
    return JSON.stringify(JSON.parse(text), null, 2)
  } catch {
    return text
  }
}

/**
 * 模型/传输层的英文原始错误对用户没有意义（多半还带内网地址或英文技术串）：
 * 翻成一句人话，地址换成「模型服务」，中文业务原因原样保留。
 * 原始错误仍完整保留在「调用明细」里给管理员排查。
 */
const friendlyCallError = (raw?: string | null) => {
  const text = String(raw ?? '').trim()
  if (!text) return ''
  if (/not found: limit=|invalid required from role|must be a valid|invalid_request_error/i.test(text))
    return '模型返回的参数不合法'
  if (/transport error|SSE|stream read failed|unexpected end of stream|socket/i.test(text))
    return '模型连接中断'
  if (/timeout|timed out|deadline/i.test(text)) return '模型响应超时'
  if (/401|403|unauthorized|invalid api key|invalid_api_key/i.test(text)) return '密钥失效或没有权限'
  if (/429|rate limit|too many requests/i.test(text)) return '模型限流'
  if (/insufficient|balance|quota/i.test(text)) return '余额不足'
  return text.replace(/https?:\/\/\S+/g, '模型服务').slice(0, 120)
}

const detailVisible = ref(false)
const detail = ref<AiRun>()
const openDetail = (row: AiRun) => {
  detail.value = row
  detailVisible.value = true
}

const getCallList = async () => {
  callLoading.value = true
  try {
    const data = await AiRunApi.getCallLogPage({
      pageNo: callQuery.pageNo,
      pageSize: callQuery.pageSize,
      caller: callQuery.caller,
      status: callQuery.status,
      startTime: callQuery.range?.[0],
      endTime: callQuery.range?.[1]
    })
    callList.value = data.list
    callTotal.value = data.total
  } finally {
    callLoading.value = false
  }
}

const handleCallQuery = () => {
  callQuery.pageNo = 1
  getCallList()
}

const resetCallQuery = () => {
  callQuery.caller = undefined
  callQuery.status = undefined
  callQuery.range = []
  handleCallQuery()
}

const getList = async () => {
  loading.value = true
  try {
    const data = await AiRunApi.getAiRunPage({
      ...queryParams,
      status: onlyFailed.value ? 'failed' : queryParams.status
    })
    list.value = data.list
    total.value = data.total
  } finally {
    loading.value = false
  }
}

const resumeBreaker = async (modelId?: number | null) => {
  if (!modelId) return
  await DevRepositoryApi.resumeBreaker(modelId)
  useMessage().success('已恢复，下一次调用会直接发出')
  await getSummary()
}

const getSummary = async () => {
  summary.value = await AiRunApi.summary().catch(() => undefined)
}

const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}

const resetQuery = () => {
  queryParams.agentCode = undefined
  queryParams.status = undefined
  queryParams.createTime = []
  onlyFailed.value = false
  handleQuery()
}

watch(onlyFailed, handleQuery)

onMounted(() => {
  getSummary()
  getCallList()
  getList()
})
</script>

<style scoped>
.airun__banner {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 12px 16px;
  margin-bottom: 12px;
  border-radius: 8px;
}

.airun__banner.is-danger {
  color: var(--el-color-danger);
  background: var(--el-color-danger-light-9);
  border: 1px solid var(--el-color-danger-light-7);
}

.airun__banner.is-ok {
  color: var(--el-color-success);
  background: var(--el-color-success-light-9);
  border: 1px solid var(--el-color-success-light-7);
}

.airun__banner-icon {
  margin-top: 2px;
  font-size: 18px;
}

.airun__banner-body {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.airun__banner-title {
  font-weight: 600;
}

.airun__banner-item {
  font-size: 13px;
  color: var(--el-text-color-regular);
}

.airun__stats {
  display: flex;
  gap: 24px;
  padding: 14px 16px;
  margin-bottom: 12px;
  background: var(--el-fill-color-light);
  border-radius: 8px;
}

.airun__stat {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 90px;
}

.airun__stat span {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.airun__stat b {
  font-size: 20px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.airun__stat.is-bad b {
  color: var(--el-color-danger);
}

.airun__section-title {
  margin: 18px 0 10px;
  padding-left: 8px;
  font-size: 15px;
  font-weight: 600;
  border-left: 3px solid var(--el-color-primary);
}

.airun__filter {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
}

.airun__adopt {
  margin-left: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.airun__muted {
  color: var(--el-text-color-secondary);
}

.airun__block {
  margin-bottom: 14px;
}

.airun__block-title {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  margin-bottom: 4px;
}

.airun__bad {
  color: var(--el-color-danger);
}

.airun__pre {
  max-height: 320px;
  overflow: auto;
  padding: 10px;
  margin: 0;
  font-size: 12px;
  line-height: 1.5;
  white-space: pre-wrap;
  word-break: break-all;
  background: var(--el-fill-color-light);
  border-radius: 6px;
}
</style>
