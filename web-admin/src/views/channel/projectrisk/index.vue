<template>
  <ContentWrap>
    <!-- 顶部一行工具条：条数 + 刷新，30px 等高对齐，不再用 label-width 直角内联表单 -->
    <div class="risk-bar">
      <span class="risk-bar__label">显示条数</span>
      <el-input-number v-model="topN" :min="1" :max="50" size="small" controls-position="right" class="risk-bar__num" />
      <el-button
        class="risk-bar__refresh"
        type="primary"
        size="small"
        :loading="loading"
        v-hasPermi="['channel:debt:query']"
        @click="getList"
      >
        <ChIcon name="alert-circle" :size="13" class="mr-5px" /> 刷新风险榜
      </el-button>
    </div>
  </ContentWrap>

  <ContentWrap>
    <!-- E-34：四象限小矩阵，点一格筛出那一类 -->
    <ProjectRiskMatrix :rows="list" :show-amount="showAmount" :active="activeCell" @pick="pickCell" />
    <div class="risk-sort">
      <span>排序：</span>
      <el-radio-group v-model="sortBy" size="small">
        <el-radio-button value="score">按风险分</el-radio-button>
        <el-radio-button value="days">按停留天数</el-radio-button>
        <el-radio-button value="money">按欠款</el-radio-button>
      </el-radio-group>
      <span class="risk-sort__hint">没有欠款权限时「按欠款」不显示金额，只用于排序</span>
    </div>
    <!-- E-79：把当前筛选后的风险拼成周会播报，复制即用 -->
    <ProjectRiskBrief v-if="!firstLoading && sortedRows.length" :rows="sortedRows" :show-amount="showAmount" />
    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table v-else v-loading="loading" :data="sortedRows" class="ch-table" :show-overflow-tooltip="true">
      <el-table-column label="排名" type="index" width="48" align="center" />
      <el-table-column label="项目" prop="opportunityName" min-width="150" />
      <el-table-column label="阶段" width="76">
        <template #default="{ row }">{{ stageLabel(row.stage) }}</template>
      </el-table-column>
      <el-table-column label="渠道" min-width="90">
        <template #default="{ row }">{{ row.channelName || '未指定' }}</template>
      </el-table-column>
      <!-- E-84：人工登记「概率 × 影响」，有修改权限的人直接改 -->
      <el-table-column label="概率 × 影响" align="center" width="118">
        <template #default="{ row }">
          <RiskScoreCells :row="row" :editable="canScore" @saved="getList" />
        </template>
      </el-table-column>
      <el-table-column label="风险分" align="center" width="68">
        <template #default="{ row }">
          <span class="font-600">{{ row.score }}</span>
        </template>
      </el-table-column>
      <el-table-column label="等级" align="center" width="60">
        <template #default="{ row }">
          <el-tag :type="projectRiskLevel(row.level).type">{{
            projectRiskLevel(row.level).label
          }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="停留天数" align="right" width="76">
        <template #default="{ row }">{{ row.staleDays ?? '—' }}</template>
      </el-table-column>
      <el-table-column v-if="showAmount" label="欠款" align="right" min-width="130">
        <template #default="{ row }">{{ formatMoneyExact(row.owed) }}</template>
      </el-table-column>
      <el-table-column label="承诺兑现率" align="right" width="82">
        <template #default="{ row }">{{ percent(row.promiseFulfillRate) }}</template>
      </el-table-column>
      <el-table-column label="风险原因" min-width="220">
        <template #default="{ row }">
          <span class="risk-reason">{{ tidyAmounts(row.reason) || '—' }}</span>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty description="暂无风险项目" :image-size="80" />
      </template>
    </el-table>
  </ContentWrap>
</template>

<script setup lang="ts">
import { ProjectRisk, ProjectRiskApi, projectRiskLevel } from '@/api/channel/projectrisk'
import ProjectRiskBrief from './ProjectRiskBrief.vue'
import RiskScoreCells from './RiskScoreCells.vue'
import { formatMoneyExact } from '../components/useChannelFormat'
import { tidyAmounts } from '../components/useMoneyText'
import ProjectRiskMatrix from './ProjectRiskMatrix.vue'
import { checkPermi } from '@/utils/permission'
import ChIcon from '../components/ChIcon.vue'

defineOptions({ name: 'ChannelProjectRisk' })

const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const topN = ref(10)
const list = ref<ProjectRisk[]>([])

const STAGE_LABELS: Record<string, string> = {
  lead: '线索',
  requirement: '需求沟通',
  proposal: '方案报价',
  negotiation: '商务谈判',
  won: '已赢单',
  lost: '已丢单',
  delivering: '交付中',
  closed: '已结清'
}
const stageLabel = (stage?: string | null) =>
  (stage && STAGE_LABELS[stage]) || stage || '—'

const percent = (value?: number | null) =>
  value === undefined || value === null ? '—' : (value * 100).toFixed(1) + '%'

// ---------------------------------------------------------------- E-34 四象限 + 排序

/** 欠款维度只有欠款权限可见（与看板/复盘同口径） */
const showAmount = computed(() => checkPermi(['channel:debt:query']))
/** E-84：风险登记人工打分与改商机同一条权限 */
const canScore = computed(() => checkPermi(['channel:opportunity:update']))
const activeCell = ref('')
const sortBy = ref<'score' | 'days' | 'money'>('score')

const pickCell = (key: string) => {
  activeCell.value = key
}

const BIG = 500000
const SLOW = 14
const LONG = 30
const dayOf = (row: ProjectRisk) => Number(row.staleDays ?? 0)
const moneyOf = (row: ProjectRisk) => Number(row.owed ?? 0)

/** 象限筛选 + 排序（排序只在当前象限内做，不改变筛选结果） */
const sortedRows = computed(() => {
  const key = activeCell.value
  const MATCH: Record<string, (row: ProjectRisk) => boolean> = {
    'big-long': (row) => moneyOf(row) >= BIG && dayOf(row) >= LONG,
    'big-slow': (row) => moneyOf(row) >= BIG && dayOf(row) >= SLOW && dayOf(row) < LONG,
    'small-long': (row) => moneyOf(row) < BIG && dayOf(row) >= LONG,
    other: (row) => !(moneyOf(row) >= BIG && dayOf(row) >= SLOW) && !(moneyOf(row) < BIG && dayOf(row) >= LONG),
    'slow-30': (row) => dayOf(row) >= LONG,
    'slow-14': (row) => dayOf(row) >= SLOW && dayOf(row) < LONG,
    moving: (row) => dayOf(row) < SLOW
  }
  const rows = key && MATCH[key] ? list.value.filter(MATCH[key]) : list.value.slice()
  return rows.sort((a, b) => {
    if (sortBy.value === 'days') return dayOf(b) - dayOf(a)
    if (sortBy.value === 'money') return moneyOf(b) - moneyOf(a)
    return Number(b.score) - Number(a.score)
  })
})

const getList = async () => {
  loading.value = true
  try {
    list.value = await ProjectRiskApi.list(topN.value)
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

onMounted(getList)
</script>

<style scoped lang="scss">
.risk-bar {
  display: flex;
  gap: 10px;
  align-items: center;
}

.risk-bar__label {
  font-size: 12.5px;
  color: var(--ap-ink-2, var(--el-text-color-regular));
}

/* 选择器与刷新胶囊同高 30px，基线对齐 */
.risk-bar__num {
  width: 112px;

  :deep(.el-input__wrapper) {
    height: 30px;
  }
}

.risk-bar__refresh {
  height: 30px;
}

.risk-sort {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.risk-sort__hint {
  color: var(--el-text-color-placeholder);
}

/* 风险原因允许换行，最后一条信息不被容器右缘裁掉 */
.risk-reason {
  display: block;
  line-height: 1.5;
  white-space: normal;
  word-break: break-word;
}
</style>
