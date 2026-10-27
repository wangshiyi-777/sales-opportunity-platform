<template>
  <ContentWrap>
    <div class="run-log__filters">
      <el-select v-model="queryParams.type" clearable placeholder="类型" class="!w-160px" @change="handleQuery">
        <el-option v-for="item in TYPES" :key="item.value" :label="item.label" :value="item.value" />
      </el-select>
      <el-select v-model="queryParams.status" clearable placeholder="状态" class="!w-140px" @change="handleQuery">
        <el-option v-for="item in STATUS" :key="item.value" :label="item.label" :value="item.value" />
      </el-select>
      <el-select
        v-model="queryParams.triggerType"
        clearable
        placeholder="触发方式"
        class="!w-140px"
        @change="handleQuery"
      >
        <el-option label="手动" value="manual" />
        <el-option label="定时任务" value="job" />
        <el-option label="自动" value="auto" />
      </el-select>
      <el-button @click="handleQuery">查询</el-button>
    </div>

    <el-table v-loading="loading" :data="list" stripe>
      <el-table-column label="时间" width="170">
        <template #default="{ row }">{{ formatDate(row.startedTime) }}</template>
      </el-table-column>
      <el-table-column label="类型" align="center" width="110">
        <template #default="{ row }">
          <el-tag size="small" type="info">{{ typeLabel(row.type) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="触发" align="center" width="90">
        <template #default="{ row }">{{ triggerLabel(row.triggerType, row.operator) }}</template>
      </el-table-column>
      <el-table-column label="状态" align="center" width="90">
        <template #default="{ row }">
          <el-tag size="small" :type="statusTag(row.status)">{{ statusLabel(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="进度" align="center" width="110">
        <template #default="{ row }">
          <span v-if="row.progressTotal">{{ row.progressDone }} / {{ row.progressTotal }}</span>
          <span v-else class="run-log__muted">—</span>
        </template>
      </el-table-column>
      <el-table-column label="结果" min-width="280" show-overflow-tooltip>
        <template #default="{ row }">
          <span v-if="row.error" class="run-log__error">{{ row.error }}</span>
          <span v-else>{{ row.summary || '—' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="耗时" align="right" width="100">
        <template #default="{ row }">{{ row.durationMs ? (row.durationMs / 1000).toFixed(1) + 's' : '—' }}</template>
      </el-table-column>
      <el-table-column label="操作" align="center" width="90">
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

    <el-drawer v-model="detailVisible" title="运行明细" size="50%">
      <div v-if="detail?.log">
        <div><b>{{ typeLabel(detail.log.type) }}</b> · {{ detail.log.summary }}</div>
        <div v-if="detail.log.error" class="run-log__error">{{ detail.log.error }}</div>
        <div class="run-log__muted">
          耗时 {{ ((detail.log.durationMs || 0) / 1000).toFixed(1) }}s ｜ 用量
          {{ (detail.log.inputTokens || 0) + (detail.log.outputTokens || 0) }} tokens
        </div>
        <el-divider content-position="left">子记录（{{ detail.children?.length || 0 }}）</el-divider>
        <div v-for="item in detail.children || []" :key="item.id" class="run-log__child">
          <el-tag size="small" :type="statusTag(item.status)">{{ statusLabel(item.status) }}</el-tag>
          <span>{{ item.summary || item.error || '—' }}</span>
        </div>
        <el-divider content-position="left">AI 调用（{{ detail.aiRuns?.length || 0 }}）</el-divider>
        <div v-for="item in detail.aiRuns || []" :key="item.id" class="run-log__child">
          <el-tag size="small" type="info">{{ item.agent_code }}</el-tag>
          <span>{{ item.status }}</span>
          <span class="run-log__muted"
            >{{ (item.input_tokens || 0) + (item.output_tokens || 0) }} tokens ｜
            {{ item.duration_ms }}ms</span
          >
          <div v-if="item.error_summary" class="run-log__error">{{ item.error_summary }}</div>
          <pre v-if="item.output_content" class="run-log__output">{{ item.output_content }}</pre>
        </div>
      </div>
    </el-drawer>
  </ContentWrap>
</template>

<script setup lang="ts">
import { DevRunLogApi, type DevRunLog } from '@/api/channel/devrunlog'
import { formatDate } from '@/utils/formatTime'

defineOptions({ name: 'ChannelDevRunLog' })

const loading = ref(false)
const list = ref<DevRunLog[]>([])
const total = ref(0)
const detail = ref<any>()
const detailVisible = ref(false)
const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  type: '',
  status: '',
  triggerType: ''
})

const TYPES = [
  { label: '同步仓库', value: 'catalog_sync' },
  { label: '同步提交', value: 'commit_sync' },
  { label: '仓库分析', value: 'analysis' },
  { label: '匹配推荐', value: 'suggest' },
  { label: '代码审查', value: 'review' },
  { label: '挂项目', value: 'attach' }
]
const STATUS = [
  { label: '进行中', value: 'running' },
  { label: '成功', value: 'success' },
  { label: '部分成功', value: 'partial' },
  { label: '失败', value: 'failed' },
  { label: '跳过', value: 'skipped' },
  { label: '顺延', value: 'deferred' }
]
const typeLabel = (type: string) => TYPES.find((item) => item.value === type)?.label ?? type
const statusLabel = (status: string) => STATUS.find((item) => item.value === status)?.label ?? status
const statusTag = (status: string): 'success' | 'danger' | 'warning' | 'info' | undefined =>
  status === 'success' ? 'success' : status === 'failed' ? 'danger' : status === 'running' ? 'warning' : 'info'
const triggerLabel = (trigger: string, operator: number) =>
  trigger === 'manual' ? `手动(${operator})` : trigger === 'job' ? '系统' : '自动'

const getList = async () => {
  loading.value = true
  try {
    const data = await DevRunLogApi.page(queryParams)
    list.value = data.list ?? []
    total.value = data.total ?? 0
  } finally {
    loading.value = false
  }
}
const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}
const openDetail = async (row: DevRunLog) => {
  detail.value = await DevRunLogApi.get(row.id)
  detailVisible.value = true
}

onMounted(getList)
</script>

<style lang="scss" scoped>
.run-log__filters {
  display: flex;
  gap: 12px;
  margin-bottom: 12px;
}

.run-log__muted {
  color: var(--el-text-color-secondary);
  font-size: 12px;
  margin-left: 8px;
}

.run-log__error {
  color: var(--el-color-danger);
}

.run-log__child {
  margin-bottom: 6px;
  font-size: 13px;
}

.run-log__output {
  background: var(--el-fill-color-light);
  padding: 8px;
  border-radius: 4px;
  max-height: 240px;
  overflow: auto;
  font-size: 12px;
}
</style>
