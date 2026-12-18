<template>
  <el-table :data="rows" :max-height="420" size="small" row-key="rowKey">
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
              formatMoneyExact(item.amount)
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
              <el-button size="small" type="primary" @click="saveFix(row, item)">确认</el-button>
            </template>
            <el-button v-else link size="small" @click="editing[item.textHash] = true"
              >修正</el-button
            >
          </div>
          <div v-for="(clue, index) in row.clues" :key="'clue' + index" class="remark-clue">
            <el-tag size="small" type="warning" effect="plain">{{ CLUE_LABEL[clue.type] }}</el-tag>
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
        <span v-if="!row.error && !row.changes.length && !row.warnings.length" class="import-muted"
          >无变化</span
        >
        <div v-for="(issue, index) in row.issues" :key="'i' + index" class="import-line is-info">
          <Icon icon="ep:info-filled" class="mr-2px" />{{ issue.message }}
          <el-button
            v-if="issue.code === 'similar_name' && !aliasDone[issue.alias + '|' + issue.candidate]"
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
  <ClueAdoptDialog ref="adoptRef" @success="onClueAdopted" />
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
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
import { formatMoneyExact } from '../components/useChannelFormat'
import ClueAdoptDialog from '../components/ClueAdoptDialog.vue'

/**
 * Excel 导入结果明细表（从 ExcelImportDialog.vue 机械抽出，模板与行为零改动）：
 * 展开行看备注识别 / 线索，处理、内容、修正存疑等全部保留。
 * 需要外部传入：结果行、完整结果（preview 判定）、是否在预览中；修正与别名记录在内部维护。
 */
defineOptions({ name: 'ExcelImportTable' })

const props = defineProps<{
  rows: (ExcelImportRow & { rowKey: string })[]
  result?: ExcelImportResult
  filteredRows: (ExcelImportRow & { rowKey: string })[]
}>()
const emit = defineEmits<{ rePreview: []; success: [] }>()

const message = useMessage()
const adoptRef = ref()
const editing = reactive<Record<string, boolean>>({})
const fixes = reactive<Record<string, { kind: string; date: string }>>({})

const aliasDone = reactive<Record<string, boolean>>({})
const fixedPending = ref(0)
const confirmAlias = async (issue: ImportIssue) => {
  if (!issue.alias || !issue.candidate) return
  await ExcelImportApi.alias(issue.alias, issue.candidate)
  aliasDone[issue.alias + '|' + issue.candidate] = true
  fixedPending.value++
  message.success(`已记住：「${issue.alias}」就是「${issue.candidate}」`)
}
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
  for (const row of props.result?.rows ?? []) {
    for (const item of row.clues ?? []) {
      if (item.id === clue.id) {
        item.status = 'adopted'
      }
    }
  }
  emit('success')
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
</script>

<style scoped>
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
