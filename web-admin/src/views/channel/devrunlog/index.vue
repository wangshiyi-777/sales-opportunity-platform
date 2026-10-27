<template>
  <ContentWrap>
    <!-- 当天汇总 -->
    <div class="dev-log__summary">
      <span>同步 <b>{{ today.catalog_sync?.total ?? 0 }}</b> 次<template v-if="Number(today.catalog_sync?.failed ?? 0)">（失败 {{ today.catalog_sync.failed }}）</template></span>
      <span>分析 成功 <b>{{ today.analysis?.success ?? 0 }}</b> / 失败 <b class="dev-log__bad">{{ today.analysis?.failed ?? 0 }}</b></span>
      <span>推荐 <b>{{ today.suggest?.total ?? 0 }}</b></span>
      <span>审查 <b>{{ today.review?.total ?? 0 }}</b></span>
      <span>今日用量 <b>{{ statusBar?.tokensUsed ?? 0 }}</b> / {{ statusBar?.tokensBudget ?? 0 }}</span>
    </div>

    <div class="dev-log__filter">
      <el-select v-model="queryParams.type" placeholder="类型" clearable class="!w-140px" @change="handleQuery">
        <el-option v-for="(label, key) in RUN_TYPE_LABEL" :key="key" :label="label" :value="key" />
      </el-select>
      <el-select v-model="queryParams.status" placeholder="状态" clearable class="!w-130px" @change="handleQuery">
        <el-option v-for="(label, key) in RUN_STATUS_LABEL" :key="key" :label="label" :value="key" />
      </el-select>
      <el-select v-model="queryParams.triggerType" placeholder="触发方式" clearable class="!w-120px" @change="handleQuery">
        <el-option v-for="(label, key) in RUN_TRIGGER_LABEL" :key="key" :label="label" :value="key" />
      </el-select>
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
      <el-switch v-model="failedOnly" active-text="只看失败" @change="handleQuery" />
      <el-button @click="handleQuery">刷新</el-button>
    </div>

    <el-table
      v-loading="loading"
      :data="list"
      row-key="id"
      :tree-props="{ children: 'children' }"
      :row-class-name="rowClass"
    >
      <el-table-column label="类型" width="110">
        <template #default="{ row }">
          <el-tag size="small">{{ runTypeLabel(row.type) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="对象" min-width="160">
        <template #default="{ row }">{{ row.repositoryName || '全部仓库' }}</template>
      </el-table-column>
      <el-table-column label="状态" width="110">
        <template #default="{ row }">
          <el-tag size="small" :type="runStatusTag(row.status)">{{ runStatusLabel(row.status) }}</el-tag>
          <el-progress
            v-if="row.status === 'running' && row.progressTotal"
            :percentage="Math.round(((row.progressDone ?? 0) / row.progressTotal) * 100)"
            :stroke-width="4"
          />
        </template>
      </el-table-column>
      <el-table-column label="结果" min-width="260">
        <template #default="{ row }">
          <el-tooltip :content="row.error || row.summary || '—'" placement="top">
            <span class="dev-log__result">{{ row.error || row.summary || '—' }}</span>
          </el-tooltip>
        </template>
      </el-table-column>
      <el-table-column label="触发" width="80" align="center">
        <template #default="{ row }">{{ runTriggerLabel(row.triggerType) }}</template>
      </el-table-column>
      <el-table-column label="耗时" width="90" align="right">
        <template #default="{ row }">{{ row.durationMs ? Math.round(row.durationMs / 1000) + 's' : '—' }}</template>
      </el-table-column>
      <el-table-column label="用量" width="90" align="right">
        <template #default="{ row }">{{ (row.inputTokens ?? 0) + (row.outputTokens ?? 0) || '—' }}</template>
      </el-table-column>
      <el-table-column label="开始时间" width="160">
        <template #default="{ row }">{{ fullTime(row.startedTime) }}</template>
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

    <el-drawer v-model="detailVisible" title="运行明细" size="720px">
      <template v-if="detail">
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item label="类型">{{ runTypeLabel(detail.log?.type) }}</el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag size="small" :type="runStatusTag(detail.log?.status)">{{ runStatusLabel(detail.log?.status) }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="触发">{{ runTriggerLabel(detail.log?.triggerType) }}</el-descriptions-item>
          <el-descriptions-item label="耗时">{{ detail.log?.durationMs ? Math.round(detail.log.durationMs / 1000) + 's' : '—' }}</el-descriptions-item>
          <el-descriptions-item label="开始">{{ fullTime(detail.log?.startedTime) }}</el-descriptions-item>
          <el-descriptions-item label="结束">{{ fullTime(detail.log?.endedTime) }}</el-descriptions-item>
          <el-descriptions-item label="结果" :span="2">{{ detail.log?.summary || '—' }}</el-descriptions-item>
          <el-descriptions-item v-if="detail.log?.error" label="原因" :span="2">
            <span class="dev-log__bad">{{ detail.log.error }}</span>
          </el-descriptions-item>
        </el-descriptions>

        <div v-if="detail.children?.length" class="mt-12px">
          <div class="dev-log__section">子记录（失败排前面）</div>
          <el-table :data="sortedChildren" size="small">
            <el-table-column label="对象" min-width="140">
              <template #default="{ row }">{{ row.repositoryName || '全部仓库' }}</template>
            </el-table-column>
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag size="small" :type="runStatusTag(row.status)">{{ runStatusLabel(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="结果" min-width="240" prop="summary" show-overflow-tooltip />
            <el-table-column label="原因" min-width="200" prop="error" show-overflow-tooltip />
          </el-table>
        </div>

        <div v-if="detail.aiRuns?.length" class="mt-12px">
          <div class="dev-log__section">AI 调用</div>
          <el-collapse>
            <el-collapse-item v-for="run in detail.aiRuns" :key="run.id" :title="`${run.agent_code} · ${run.status} · 用量 ${(run.input_tokens ?? 0) + (run.output_tokens ?? 0)}`">
              <div class="dev-log__muted">模型 {{ run.model_id }} · 耗时 {{ run.duration_ms }}ms</div>
              <pre class="dev-log__output">{{ run.output_content }}</pre>
            </el-collapse-item>
          </el-collapse>
        </div>
      </template>
    </el-drawer>
  </ContentWrap>
</template>

<script setup lang="ts">
import { DevRunLogApi, type DevRunLog, type DevStatusBar } from '@/api/channel/devrunlog'
import {
  fullTime,
  runStatusLabel,
  runStatusTag,
  runTriggerLabel,
  runTypeLabel,
  RUN_STATUS_LABEL,
  RUN_TRIGGER_LABEL,
  RUN_TYPE_LABEL
} from '../dev/devLabels'
import { usePoll } from '../dev/usePoll'

defineOptions({ name: 'ChannelDevRunLog' })

const route = useRoute()
const loading = ref(false)
const list = ref<DevRunLog[]>([])
const total = ref(0)
const statusBar = ref<DevStatusBar>()
const failedOnly = ref(false)
const timeRange = ref<[string, string]>()
const detailVisible = ref(false)
const detail = ref<any>()
const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  type: '',
  status: '',
  triggerType: '',
  repositoryId: route.query.repositoryId ? Number(route.query.repositoryId) : undefined,
  parentOnly: true
})

const today = ref<Record<string, { total: number; success: number; failed: number }>>({})
const sortedChildren = computed(() =>
  [...(detail.value?.children ?? [])].sort((a: any, b: any) =>
    a.status === 'failed' && b.status !== 'failed' ? -1 : b.status === 'failed' && a.status !== 'failed' ? 1 : 0
  )
)
const rowClass = ({ row }: any) => (row.status === 'failed' ? 'dev-log__row-failed' : '')

const getList = async () => {
  loading.value = true
  try {
    const params: any = {
      ...queryParams,
      type: queryParams.type || undefined,
      status: failedOnly.value ? 'failed' : queryParams.status || undefined,
      triggerType: queryParams.triggerType || undefined,
      startTime: timeRange.value?.[0],
      endTime: timeRange.value?.[1]
    }
    const data = await DevRunLogApi.page(params)
    // 批次行带上子记录（树形）
    list.value = await Promise.all(
      (data.list ?? []).map(async (row: DevRunLog) => {
        if (row.childCount && row.childCount > 0) {
          const detailData = await DevRunLogApi.get(row.id)
          return { ...row, children: detailData.children ?? [] }
        }
        return row
      })
    )
    total.value = data.total ?? 0
    await loadToday()
  } finally {
    loading.value = false
  }
}
const loadToday = async () => {
  statusBar.value = await DevRunLogApi.statusBar().catch(() => undefined)
  today.value = (statusBar.value as any)?.todaySummary ?? {}
}
const todayStart = () => {
  const now = new Date()
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())} 00:00:00`
}
const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}
const openDetail = async (row: DevRunLog) => {
  detail.value = await DevRunLogApi.get(row.id)
  detailVisible.value = true
}

const poll = usePoll()
onMounted(async () => {
  await getList()
  poll.start({
    interval: 5000,
    run: async () => {
      await getList()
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

.dev-log__result {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.dev-log__muted {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.dev-log__section {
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
