<template>
  <Drawer v-model="visible" title="导入 Excel 项目进展" width="960px" :close-on-click-modal="false">
    <!-- 七期 A-13：顶部说明收成 1 个圆角分组盒（标题 + 一句人话 + 颗粒度提示） -->
    <section class="ap-form-group import-intro">
      <div class="ap-form-group__title">
        <ChIcon name="sparkles" :size="13" />
        <span>怎么识别</span>
        <span class="ap-form-group__hint">
          <ChBadge tone="cobalt" icon="dot">可反复导入，只补差额</ChBadge>
        </span>
      </div>
      <div class="import-intro__rows">
        <div class="import-intro__row">
          <ChIcon name="folder" :size="14" />
          <span>按「归属 + 客户名称 + 项目名称」认同一个项目，重复导入按表更新三价、阶段、合同金额和开票收款。</span>
        </div>
        <div class="import-intro__row">
          <ChIcon name="alert-circle" :size="14" />
          <span>作废的项目、「培育中心」「短信服务费」页不导入；备注里的日期会拆成跟进记录。</span>
        </div>
        <div class="import-intro__row">
          <ChIcon name="check" :size="14" />
          <span>签约、中标、开票、收款日期用于合同和开票收款；识别不准的标「存疑」，展开行修正后会被记住。</span>
        </div>
      </div>
    </section>
    <el-upload
      v-if="!result"
      drag
      :auto-upload="false"
      :show-file-list="false"
      accept=".xlsx,.xls"
      :on-change="handleFile"
      class="import-upload"
    >
      <ChIcon name="inbox" :size="28" class="import-upload__icon" />
      <div class="import-upload__title">把 Excel 拖到这里，或<em>点击选择</em></div>
      <div class="import-upload__hint">支持 .xlsx / .xls，先预览，确认后才写入</div>
    </el-upload>

    <div v-else v-loading="loading" class="import-result">
      <!-- 七期 A-13：一行结果横梁——文件名 + 状态胶囊 + 五枚计数微胶囊 -->
      <div class="import-summary">
        <span class="import-file">
          <ChIcon name="file-text" :size="14" />
          {{ file?.name }}
        </span>
        <ChBadge v-if="result.preview" tone="amber" icon="dot">预览，未写入</ChBadge>
        <ChBadge v-else tone="emerald" icon="check">已导入</ChBadge>
        <span class="import-summary__gap"></span>
        <ChBadge tone="emerald" icon="dot">新建 {{ result.created }}</ChBadge>
        <ChBadge tone="cobalt" icon="dot">更新 {{ result.updated }}</ChBadge>
        <ChBadge tone="neutral" icon="dot">无变化 {{ result.unchanged }}</ChBadge>
        <ChBadge tone="neutral" icon="dot">跳过 {{ result.skipped }}</ChBadge>
        <ChBadge v-if="result.failed" tone="ruby" icon="alert">失败 {{ result.failed }}</ChBadge>
        <ChBadge v-if="warningCount" tone="amber" icon="alert">需核对 {{ warningCount }}</ChBadge>
        <ChBadge v-if="result.doubtfulCount" tone="amber" icon="clock"
          >备注存疑 {{ result.doubtfulCount }}</ChBadge
        >
        <ChBadge v-if="result.clueCount" tone="cobalt" icon="dot"
          >待确认线索 {{ result.clueCount }}</ChBadge
        >
        <ChBadge v-if="result.unknownDateCount" tone="amber" icon="clock"
          >日期未知 {{ result.unknownDateCount }} 笔</ChBadge
        >
      </div>
      <div v-if="result.duplicateOf && result.preview" class="import-dup">
        <ChIcon name="alert-circle" :size="12" />
        这份文件已于 {{ result.duplicateOf }} 导入过，再次导入只会补上有变化的部分
      </div>
      <div v-if="statChips.length" class="import-stats">
        <span v-for="chip in statChips" :key="chip.key">{{ chip.key }} {{ chip.value }}</span>
      </div>
      <DebtChange
        v-if="!result.preview"
        :before="result.debtBefore"
        :after="result.debtAfter"
        class="mb-8px"
      />
      <div v-if="missingProjects.length" class="import-missing">
        <div class="import-missing__head">
          <ChIcon name="alert-circle" :size="13" />
          <span
            >上次导入有、这次表里没有的项目 {{ missingProjects.length }} 个（不会自动处理）</span
          >
          <el-button v-if="lostCandidates.length" size="small" class="ml-auto" @click="markLost"
            >把其中 {{ lostCandidates.length }} 个未赢单的标记丢单</el-button
          >
          <el-button size="small" link @click="missingDismissed = true">忽略</el-button>
        </div>
        <div class="import-missing__list">
          <span v-for="item in missingProjects" :key="item.opportunityId"
            >{{ item.name }}<em v-if="!item.canMarkLost">（已赢单）</em></span
          >
        </div>
      </div>
      <div v-if="result.skippedSheets?.length" class="import-sheets">
        未导入的工作表：{{ result.skippedSheets.join('，') }}
      </div>
      <el-radio-group v-model="filter" size="small" class="mb-8px">
        <el-radio-button value="changed">有变化</el-radio-button>
        <el-radio-button value="warn">需核对</el-radio-button>
        <el-radio-button value="remark">备注存疑/线索</el-radio-button>
        <el-radio-button value="all">全部</el-radio-button>
      </el-radio-group>
      <el-button
        v-if="fixedPending"
        size="small"
        type="warning"
        class="ml-8px mb-8px"
        @click="rePreview"
      >
        已修正 {{ fixedPending }} 处，重新预览
      </el-button>
      <el-table :data="filteredRows" :max-height="420" size="small" row-key="rowKey">
        <el-table-column type="expand" width="28">
          <template #default="{ row }">
            <div class="remark">
              <div v-if="!row.timeline?.length && !row.clues?.length" class="import-muted"
                >备注里没有识别到日期事件</div
              >
              <div v-for="item in row.timeline" :key="item.textHash" class="remark-item">
                <span class="remark-date">{{ item.date }}</span>
                <el-tag size="small" :type="kindOf(item.kind).type">{{
                  kindOf(item.kind).label
                }}</el-tag>
                <span class="remark-text">{{ item.text }}</span>
                <span v-if="item.amount" class="remark-amount">{{
                  formatAmount(item.amount, '')
                }}</span>
                <el-tag v-if="item.usedFor" size="small" type="success" effect="plain"
                  >用作{{ item.usedFor }}</el-tag
                >
                <el-tag v-if="item.fixed" size="small" effect="plain">已修正</el-tag>
                <template v-if="item.doubtful || editing[item.textHash]">
                  <span v-if="item.doubtful" class="remark-doubt"
                    ><Icon icon="ep:warning-filled" />{{ item.doubtReason }}</span
                  >
                  <el-select v-model="fixForm(item).kind" size="small" class="remark-kind">
                    <el-option
                      v-for="option in TIMELINE_KINDS"
                      :key="option.value"
                      :label="option.label"
                      :value="option.value"
                    />
                  </el-select>
                  <el-date-picker
                    v-model="fixForm(item).date"
                    type="date"
                    size="small"
                    value-format="YYYY-MM-DD"
                    class="remark-datepicker"
                  />
                  <el-button size="small" type="primary" @click="saveFix(row, item)"
                    >确认</el-button
                  >
                </template>
                <el-button v-else link size="small" @click="editing[item.textHash] = true"
                  >修正</el-button
                >
              </div>
              <div v-for="(clue, index) in row.clues" :key="'clue' + index" class="remark-clue">
                <el-tag size="small" type="warning" effect="plain">{{
                  CLUE_LABEL[clue.type]
                }}</el-tag>
                <span class="remark-text">{{ clue.text }}</span>
                <span v-if="clue.suggestion" class="import-muted">{{ clue.suggestion }}</span>
                <template v-if="clue.id && !result?.preview">
                  <template v-if="clue.status === 'pending'">
                    <el-button
                      link
                      type="primary"
                      size="small"
                      :disabled="clue.adoptable === false"
                      @click="adoptRef.open(clueFor(row, clue))"
                      >采纳</el-button
                    >
                    <el-button link size="small" @click="ignoreClue(clue)">忽略</el-button>
                  </template>
                  <el-tag v-else-if="clue.status === 'adopted'" size="small" type="success"
                    >已采纳</el-tag
                  >
                  <el-tag v-else size="small" type="info">已忽略</el-tag>
                </template>
                <span v-else-if="clue.id" class="import-muted">导入后可采纳</span>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="位置" width="130">
          <template #default="{ row }">
            <span class="import-pos">{{ row.sheet }} 第 {{ row.rowNo }} 行</span>
          </template>
        </el-table-column>
        <el-table-column label="项目" prop="name" min-width="200" show-overflow-tooltip />
        <el-table-column label="处理" width="80" align="center">
          <template #default="{ row }">
            <el-tag :type="ACTION[row.action]?.type" size="small">{{
              ACTION[row.action]?.label
            }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="内容" min-width="360">
          <template #default="{ row }">
            <div v-if="row.error" class="import-error">{{ row.error }}</div>
            <div v-for="(change, index) in row.changes" :key="'c' + index" class="import-line">{{
              change
            }}</div>
            <div
              v-for="(warning, index) in row.warnings"
              :key="'w' + index"
              class="import-line is-warn"
            >
              <Icon icon="ep:warning-filled" class="mr-2px" />{{ warning }}
            </div>
            <span
              v-if="!row.error && !row.changes.length && !row.warnings.length"
              class="import-muted"
              >无变化</span
            >
            <div
              v-for="(issue, index) in row.issues"
              :key="'i' + index"
              class="import-line is-info"
            >
              <Icon icon="ep:info-filled" class="mr-2px" />{{ issue.message }}
              <el-button
                v-if="
                  issue.code === 'similar_name' && !aliasDone[issue.alias + '|' + issue.candidate]
                "
                link
                type="primary"
                size="small"
                @click="confirmAlias(issue)"
                >是同一个</el-button
              >
              <span v-else-if="issue.code === 'similar_name'" class="import-muted"
                >已合并，重新预览后生效</span
              >
            </div>
            <div v-if="remarkFlags(row)" class="import-line is-remark">{{ remarkFlags(row) }}</div>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <template #footer>
      <el-button v-if="result && !result.preview" @click="emit('records')">查看导入记录</el-button>
      <el-button
        v-if="result && !result.preview"
        type="primary"
        plain
        v-hasPermi="['channel:assistant:query']"
        @click="summarizeWithAgent"
      >
        <Icon icon="ep:magic-stick" class="mr-4px" /> 让助手总结这次变化
      </el-button>
      <el-button v-if="result" :disabled="loading" @click="reset">重新选择文件</el-button>
      <el-button @click="visible = false">{{
        result && !result.preview ? '完成' : '取消'
      }}</el-button>
      <el-button
        v-if="result?.preview"
        type="primary"
        :loading="loading"
        :disabled="!result.created && !result.updated"
        @click="apply"
      >
        确认导入（新建 {{ result.created }}，更新 {{ result.updated }}）
      </el-button>
    </template>
    <ClueAdoptDialog ref="adoptRef" @success="onClueAdopted" />
  </Drawer>
</template>

<script setup lang="ts">
import type { UploadFile } from 'element-plus'
import {
  ClueApi,
  CLUE_LABEL,
  ExcelImportApi,
  ExcelImportResult,
  ExcelImportRow,
  ImportIssue,
  TIMELINE_KINDS,
  TimelineItem,
  type ClueItem,
  type ImportClue
} from '@/api/channel/import'
import { formatAmount } from '../components/useChannelFormat'
import ClueAdoptDialog from '../components/ClueAdoptDialog.vue'
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'
import DebtChange from './DebtChange.vue'
import { useAgentContext } from '../components/agent/useAgentContext'

/** Excel 项目进展导入：选择文件 → 预览 → 确认导入 */
defineOptions({ name: 'ChannelExcelImportDialog' })

const emit = defineEmits<{ success: []; records: [] }>()
const { openAgent } = useAgentContext()

/** 导入后交给助手：带上本次导入的具体事实，逐个追问处理方式 */
const summarizeWithAgent = () => {
  const r = result.value
  if (!r) return
  const facts: string[] = [
    `我刚导入了一份 Excel：新建 ${r.created} 个、更新 ${r.updated} 个、无变化 ${r.unchanged} 个、跳过 ${r.skipped} 个${
      r.failed ? `、失败 ${r.failed} 个` : ''
    }。`
  ]
  if (r.debtBefore && r.debtAfter) {
    facts.push(
      `电信还欠 导入前 ${formatAmount(r.debtBefore.outstanding, '')} → 导入后 ${formatAmount(
        r.debtAfter.outstanding,
        ''
      )}。`
    )
  }
  const missing = (r.missingProjects ?? []).map((item) => item.name).slice(0, 10)
  if (missing.length) {
    facts.push(`缺价格的项目有：${missing.join('、')}。`)
  }
  const warn = warningCount.value
  if (warn) facts.push(`有 ${warn} 行警告需要确认。`)
  if (r.doubtfulCount) facts.push(`备注存疑 ${r.doubtfulCount} 条。`)
  if (r.clueCount) facts.push(`待确认线索 ${r.clueCount} 条。`)
  if (r.unknownDateCount) facts.push(`日期未知 ${r.unknownDateCount} 笔。`)
  facts.push('请总结这次变化，并逐个问我缺价格的项目和警告怎么处理；我可以说「先不管」跳过。')
  visible.value = false
  openAgent(facts.join(''))
}
const message = useMessage()
const visible = ref(false)
const loading = ref(false)
const file = ref<File>()
const result = ref<ExcelImportResult>()
const filter = ref<'changed' | 'warn' | 'remark' | 'all'>('changed')
const adoptRef = ref()
const editing = reactive<Record<string, boolean>>({})
const fixes = reactive<Record<string, { kind: string; date: string }>>({})
const fixedPending = ref(0)

const aliasDone = reactive<Record<string, boolean>>({})
const missingDismissed = ref(false)
const missingProjects = computed(() =>
  missingDismissed.value ? [] : (result.value?.missingProjects ?? [])
)
const lostCandidates = computed(() => missingProjects.value.filter((item) => item.canMarkLost))
const confirmAlias = async (issue: ImportIssue) => {
  if (!issue.alias || !issue.candidate) return
  await ExcelImportApi.alias(issue.alias, issue.candidate)
  aliasDone[issue.alias + '|' + issue.candidate] = true
  fixedPending.value++
  message.success(`已记住：「${issue.alias}」就是「${issue.candidate}」`)
}
const markLost = async () => {
  await message.confirm(
    `把 ${lostCandidates.value.length} 个表里已没有的项目标记为丢单？已赢单的不会改动。`
  )
  const count = await ExcelImportApi.markLost(
    lostCandidates.value.map((item) => item.opportunityId),
    'Excel 表中已没有此项目'
  )
  message.success(`已标记 ${count} 个项目丢单`)
  missingDismissed.value = true
  emit('success')
}
const statChips = computed(() =>
  Object.entries(result.value?.stats ?? {})
    .filter(([, value]) => Number(value) > 0)
    .map(([key, value]) => ({ key, value }))
)
const kindOf = (kind: string) =>
  TIMELINE_KINDS.find((item) => item.value === kind) ?? { label: kind, type: 'info' as const }
const fixForm = (item: TimelineItem) =>
  (fixes[item.textHash] ??= { kind: item.kind, date: item.date })
const remarkFlags = (row: ExcelImportRow) => {
  const doubtful = (row.timeline ?? []).filter((item) => item.doubtful).length
  const parts: string[] = []
  if (doubtful) parts.push(`备注存疑 ${doubtful} 条`)
  if (row.clues?.length) parts.push(`线索 ${row.clues.length} 条`)
  return parts.length ? parts.join('，') + '（展开查看）' : ''
}
const saveFix = async (row: ExcelImportRow, item: TimelineItem) => {
  if (!row.importKey) return
  const form = fixForm(item)
  await ExcelImportApi.remarkFix({
    importKey: row.importKey,
    textHash: item.textHash,
    kind: form.kind,
    date: form.date
  })
  item.kind = form.kind
  item.date = form.date
  item.doubtful = false
  item.fixed = true
  editing[item.textHash] = false
  fixedPending.value++
  message.success('已记住修正，重新预览后生效')
}
const clueFor = (row: ExcelImportRow, clue: ClueItem): ImportClue => ({
  id: clue.id as number,
  opportunityId: row.opportunityId as number,
  type: clue.type,
  text: clue.text,
  status: clue.status ?? 'pending',
  suggestion: clue.suggestion,
  adoptable: clue.adoptable,
  blocker: clue.blocker
})
const ignoreClue = async (clue: ClueItem) => {
  if (!clue.id) return
  await ClueApi.ignore(clue.id)
  clue.status = 'ignored'
  message.success('已忽略')
}
const onClueAdopted = (clue: ImportClue) => {
  for (const row of result.value?.rows ?? []) {
    for (const item of row.clues ?? []) {
      if (item.id === clue.id) {
        item.status = 'adopted'
      }
    }
  }
  emit('success')
}

const rePreview = async () => {
  if (!file.value) return
  loading.value = true
  try {
    result.value = await ExcelImportApi.preview(file.value)
    fixedPending.value = 0
  } finally {
    loading.value = false
  }
}

const ACTION: Record<
  string,
  { label: string; type: 'primary' | 'success' | 'info' | 'warning' | 'danger' }
> = {
  create: { label: '新建', type: 'success' },
  update: { label: '更新', type: 'primary' },
  unchanged: { label: '无变化', type: 'info' },
  skip: { label: '跳过', type: 'info' },
  fail: { label: '失败', type: 'danger' }
}

const rows = computed(() =>
  (result.value?.rows ?? []).map((row) => ({ ...row, rowKey: `${row.sheet}-${row.rowNo}` }))
)
const warningCount = computed(
  () => rows.value.filter((row) => row.warnings.length || row.error || row.issues?.length).length
)
const filteredRows = computed(() => {
  if (filter.value === 'warn')
    return rows.value.filter((row) => row.warnings.length || row.error || row.issues?.length)
  if (filter.value === 'remark') return rows.value.filter((row) => remarkFlags(row))
  if (filter.value === 'changed') {
    return rows.value.filter(
      (row) => ['create', 'update', 'fail'].includes(row.action) || row.warnings.length
    )
  }
  return rows.value
})

const open = () => {
  reset()
  visible.value = true
}
defineExpose({ open })

const reset = () => {
  file.value = undefined
  result.value = undefined
  filter.value = 'changed'
  fixedPending.value = 0
  missingDismissed.value = false
}

const handleFile = async (upload: UploadFile) => {
  if (!upload.raw) return
  file.value = upload.raw
  loading.value = true
  result.value = {
    preview: true,
    total: 0,
    created: 0,
    updated: 0,
    unchanged: 0,
    skipped: 0,
    failed: 0,
    skippedSheets: [],
    rows: []
  }
  try {
    result.value = await ExcelImportApi.preview(upload.raw)
  } catch (error) {
    result.value = undefined
    throw error
  } finally {
    loading.value = false
  }
}

const apply = async () => {
  if (!file.value) return
  loading.value = true
  try {
    result.value = await ExcelImportApi.apply(file.value)
    filter.value = result.value.failed ? 'warn' : 'changed'
    if (result.value.failed) {
      message.warning(`导入完成，${result.value.failed} 行失败，请查看原因`)
    } else {
      message.success(`导入完成：新建 ${result.value.created}，更新 ${result.value.updated}`)
    }
    emit('success')
    const actionable =
      (result.value.missingProjects?.length ?? 0) > 0 ||
      warningCount.value > 0 ||
      !!result.value.doubtfulCount ||
      !!result.value.clueCount ||
      !!result.value.unknownDateCount
    if (!result.value.failed && actionable) {
      summarizeWithAgent()
    }
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
/* 七期 A-13：导入说明收进 13px 圆角分组盒，行与行之间 0.5px 内缩切线 */
.import-intro__rows {
  padding-bottom: 10px;
}

.import-intro__row {
  display: flex;
  gap: 9px;
  align-items: flex-start;
  padding: 7px 0;
  font-size: 12.5px;
  line-height: 1.65;
  color: var(--ap-ink-2, var(--el-text-color-regular));
  border-top: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));

  &:first-child {
    border-top: 0;
    padding-top: 0;
  }

  svg {
    flex: none;
    margin-top: 2px;
    color: var(--ap-ink-3, var(--el-text-color-secondary));
  }
}

.import-upload {
  margin-bottom: 8px;
}

.import-upload__icon {
  margin-bottom: 6px;
  color: var(--ap-cobalt, var(--el-color-primary));
}

.import-upload__title {
  font-size: 13.5px;
  color: var(--ap-ink-1, var(--el-text-color-primary));

  em {
    font-style: normal;
    color: var(--ap-cobalt, var(--el-color-primary));
  }
}

.import-upload__hint {
  margin-top: 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.import-dup {
  display: flex;
  gap: 6px;
  align-items: center;
  padding: 7px 10px;
  margin-bottom: 8px;
  font-size: 12.5px;
  line-height: 1.6;
  color: var(--ap-amber, var(--el-color-warning-dark-2));
  background: var(--ap-amber-bg, var(--el-color-warning-light-9));
  border: 0.5px solid var(--ap-amber-bd, var(--el-color-warning-light-7));
  border-radius: var(--ap-r-ctrl, 6px);
}

.import-summary {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 8px;
  margin-bottom: 10px;
  font-size: 13px;
}

.import-file {
  display: inline-flex;
  gap: 6px;
  align-items: center;
  max-width: 320px;
  overflow: hidden;
  font-weight: 500;
  color: var(--ap-ink-1, var(--el-text-color-primary));
  text-overflow: ellipsis;
  white-space: nowrap;
}

.import-summary__gap {
  flex: 1;
  min-width: 8px;
}

/* 老版：说明盒退回原浅灰提示块，胶囊计数退成朴素一行文字 */
html[data-ui-edition='classic'] .import-intro__row {
  border-top: 0;
}

.import-stats {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
  margin-bottom: 8px;
  font-size: 12px;
  color: var(--el-text-color-regular);
}

.import-sheets {
  margin-bottom: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.import-pos {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.import-line {
  font-size: 12px;
  line-height: 1.7;
}

.import-line.is-warn {
  color: var(--el-color-warning-dark-2);
}

.import-error {
  font-size: 12px;
  color: var(--el-color-danger);
}

.import-line.is-info {
  color: var(--el-color-info-dark-2);
}

.import-missing {
  margin-bottom: 8px;
  padding: 8px 12px;
  border-radius: 6px;
  background: var(--el-color-info-light-9);
  font-size: 13px;
}

.import-missing__head {
  display: flex;
  align-items: center;
  gap: 6px;
}

.import-missing__list {
  display: flex;
  flex-wrap: wrap;
  gap: 2px 12px;
  margin-top: 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.import-missing__list em {
  font-style: normal;
}

.import-line.is-remark {
  color: var(--el-color-primary);
}

.remark {
  padding: 4px 12px 8px 48px;
}

.remark-item,
.remark-clue {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  padding: 4px 0;
  font-size: 12px;
  border-bottom: 1px dashed var(--el-border-color-extra-light);
}

.remark-date {
  width: 82px;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}

.remark-text {
  flex: 1;
  min-width: 200px;
  color: var(--el-text-color-regular);
}

.remark-amount {
  font-variant-numeric: tabular-nums;
  font-weight: 600;
}

.remark-doubt {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  color: var(--el-color-warning-dark-2);
}

.remark-kind {
  width: 90px;
}

.remark-datepicker {
  width: 130px !important;
}

.import-muted {
  font-size: 12px;
  color: var(--el-text-color-placeholder);
}
</style>
