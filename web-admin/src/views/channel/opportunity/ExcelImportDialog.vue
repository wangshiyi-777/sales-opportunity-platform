<template>
  <Drawer v-model="visible" title="导入 Excel 项目进展" width="960px" :close-on-click-modal="false">
    <ExcelImportIntro />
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
      <ExcelImportTable
        :rows="rows"
        :filtered-rows="filteredRows"
        :result="result"
        @re-preview="rePreview"
        @success="emit('success')"
      />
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
  </Drawer>
</template>

<script setup lang="ts">
import type { UploadFile } from 'element-plus'
import { ExcelImportApi, ExcelImportResult } from '@/api/channel/import'
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'
import ExcelImportIntro from './ExcelImportIntro.vue'
import DebtChange from './DebtChange.vue'
import ExcelImportTable from './ExcelImportTable.vue'
import { useExcelImportAgent } from './useExcelImportAgent'

/** Excel 项目进展导入：选择文件 → 预览 → 确认导入 */
defineOptions({ name: 'ChannelExcelImportDialog' })

const emit = defineEmits<{ success: []; records: [] }>()
const message = useMessage()

const visible = ref(false)
const loading = ref(false)
const file = ref<File>()
const result = ref<ExcelImportResult>()
const filter = ref<'changed' | 'warn' | 'remark' | 'all'>('changed')
const fixedPending = ref(0)

const missingDismissed = ref(false)
const missingProjects = computed(() =>
  missingDismissed.value ? [] : (result.value?.missingProjects ?? [])
)
const lostCandidates = computed(() => missingProjects.value.filter((item) => item.canMarkLost))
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
const remarkFlags = (row: { timeline?: { doubtful?: boolean }[]; clues?: unknown[] }) => {
  const doubtful = (row.timeline ?? []).filter((item) => item.doubtful).length
  const parts: string[] = []
  if (doubtful) parts.push(`备注存疑 ${doubtful} 条`)
  if (row.clues?.length) parts.push(`线索 ${row.clues.length} 条`)
  return parts.length ? parts.join('，') + '（展开查看）' : ''
}
const { summarizeWithAgent } = useExcelImportAgent(result, warningCount, visible)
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
</style>
