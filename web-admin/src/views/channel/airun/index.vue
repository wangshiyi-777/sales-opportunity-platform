<template>
  <div class="airun">
    <!-- 概览：今天调了多少、花了多少、有没有失败 -->
    <div class="airun__stats">
      <div class="airun__stat">
        <span>今日调用</span>
        <b>{{ summary?.todayCount ?? 0 }}</b>
      </div>
      <div class="airun__stat">
        <span>今日 token</span>
        <b>{{ formatToken(summary?.todayTokens) }}</b>
      </div>
      <div class="airun__stat" :class="{ 'is-bad': Number(summary?.todayFailed) > 0 }">
        <span>今日失败</span>
        <b>{{ summary?.todayFailed ?? 0 }}</b>
      </div>
      <div class="airun__stat">
        <span>近 7 天日均</span>
        <b>{{ formatToken(summary?.weekAvgTokens) }}</b>
      </div>
    </div>

    <!-- 筛选 -->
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
        :default-time="[new Date('1 00:00:00'), new Date('1 23:59:59')]"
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
        <template #default="{ row }">{{ formatToken(tokensOf(row)) }}</template>
      </el-table-column>
      <el-table-column label="耗时" width="100" align="right">
        <template #default="{ row }">{{ formatDuration(row.durationMs) }}</template>
      </el-table-column>
      <el-table-column label="摘要" min-width="200" show-overflow-tooltip>
        <template #default="{ row }">
          {{ row.status === 'failed' ? row.errorSummary || '调用失败' : '—' }}
        </template>
      </el-table-column>
      <el-table-column label="操作" width="90" fixed="right">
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
          <div>{{ formatDateTime(detail.createTime) }} · 耗时 {{ formatDuration(detail.durationMs) }}</div>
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
  </div>
</template>

<script setup lang="ts">
import { AiRunApi, AiRun, AiRunSummary } from '@/api/channel/airun'
import { formatDateTime } from '../components/useChannelFormat'

/**
 * 调用监控（原「AI 运行记录」代码生成表）。
 *
 * 原来 19 列全是原始字段（「渠道商机管理平台 AI模型编号」「输入资源引用及版本，按权限裁剪」…），
 * 内容是被截断的 JSON，对人没用。这里只留：时间 / 助手 / 结果 / token / 耗时 / 摘要，
 * 原始 JSON 收进「明细」抽屉。
 */
defineOptions({ name: 'ChannelAiRun' })

/** 助手编码 → 中文（拿不到的保留原样，至少不是一列编码） */
const AGENT_LABELS: Record<string, string> = {
  repo_analysis: '仓库分析',
  repo_match_judge: '仓库归属判断',
  handle_concern: '处理疑点',
  assistant: '业务助手'
}
const agentLabel = (code?: string) => (code ? AGENT_LABELS[code] ?? code : '—')

const STATUS_LABELS: Record<string, string> = {
  running: '进行中',
  succeeded: '成功',
  failed: '失败',
  cancelled: '已取消'
}
const statusLabel = (status?: string) => (status ? STATUS_LABELS[status] ?? status : '—')
const statusTag = (status?: string) =>
  status === 'failed' ? 'danger' : status === 'succeeded' ? 'success' : status === 'running' ? 'warning' : 'info'

const ADOPTION_LABELS: Record<string, string> = {
  pending: '待处理',
  accepted: '已采纳',
  rejected: '已忽略'
}
const adoptionLabel = (status?: string) => (status ? ADOPTION_LABELS[status] ?? status : '')

const loading = ref(false)
const list = ref<AiRun[]>([])
const total = ref(0)
const summary = ref<AiRunSummary>()
const onlyFailed = ref(false)
const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  agentCode: undefined as string | undefined,
  status: undefined as string | undefined,
  createTime: [] as string[]
})

const tokensOf = (row: AiRun) => Number(row.inputTokens ?? 0) + Number(row.outputTokens ?? 0)
/** 大数走「万」，小的直接给数字 */
const formatToken = (value?: number) => {
  const num = Number(value ?? 0)
  if (!num) return '0'
  return num >= 10000 ? `${(num / 10000).toFixed(1)} 万` : String(num)
}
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

const detailVisible = ref(false)
const detail = ref<AiRun>()
const openDetail = (row: AiRun) => {
  detail.value = row
  detailVisible.value = true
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
  getList()
  getSummary()
})
</script>

<style scoped>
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
