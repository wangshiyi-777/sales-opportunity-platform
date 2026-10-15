<template>
  <Dialog v-model="visible" title="导入 Excel 项目进展" width="960px" :close-on-click-modal="false">
    <div class="import-tip">
      按「归属 + 客户名称 +
      项目名称」识别同一个项目，可以反复导入：已导入过的项目按表更新三价、阶段、合同金额和开票收款（只补差额），不会重复新建。
      作废的项目不导入；「培育中心」「短信服务费」页不导入。
    </div>
    <el-upload
      v-if="!result"
      drag
      :auto-upload="false"
      :show-file-list="false"
      accept=".xlsx,.xls"
      :on-change="handleFile"
      class="import-upload"
    >
      <Icon icon="ep:upload-filled" :size="40" class="import-upload__icon" />
      <div>把 Excel 拖到这里，或<em>点击选择</em></div>
      <div class="import-upload__hint">支持 .xlsx / .xls，先预览，确认后才写入</div>
    </el-upload>

    <div v-else v-loading="loading" class="import-result">
      <div class="import-summary">
        <span class="import-file">{{ file?.name }}</span>
        <el-tag v-if="result.preview" type="warning">预览，未写入</el-tag>
        <el-tag v-else type="success">已导入</el-tag>
        <span class="import-count is-create">新建 {{ result.created }}</span>
        <span class="import-count is-update">更新 {{ result.updated }}</span>
        <span class="import-count">无变化 {{ result.unchanged }}</span>
        <span class="import-count">跳过 {{ result.skipped }}</span>
        <span v-if="result.failed" class="import-count is-fail">失败 {{ result.failed }}</span>
        <span v-if="warningCount" class="import-count is-warn">需核对 {{ warningCount }}</span>
      </div>
      <div v-if="result.skippedSheets?.length" class="import-sheets">
        未导入的工作表：{{ result.skippedSheets.join('，') }}
      </div>
      <el-radio-group v-model="filter" size="small" class="mb-8px">
        <el-radio-button value="changed">有变化</el-radio-button>
        <el-radio-button value="warn">需核对</el-radio-button>
        <el-radio-button value="all">全部</el-radio-button>
      </el-radio-group>
      <el-table :data="filteredRows" :max-height="420" size="small" row-key="rowKey">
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
          </template>
        </el-table-column>
      </el-table>
    </div>

    <template #footer>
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
  </Dialog>
</template>

<script setup lang="ts">
import type { UploadFile } from 'element-plus'
import { ExcelImportApi, ExcelImportResult } from '@/api/channel/import'

/** Excel 项目进展导入：选择文件 → 预览 → 确认导入 */
defineOptions({ name: 'ChannelExcelImportDialog' })

const emit = defineEmits<{ success: [] }>()
const message = useMessage()
const visible = ref(false)
const loading = ref(false)
const file = ref<File>()
const result = ref<ExcelImportResult>()
const filter = ref<'changed' | 'warn' | 'all'>('changed')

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
  () => rows.value.filter((row) => row.warnings.length || row.error).length
)
const filteredRows = computed(() => {
  if (filter.value === 'warn') return rows.value.filter((row) => row.warnings.length || row.error)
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
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.import-tip {
  margin-bottom: 12px;
  padding: 8px 12px;
  border-radius: 6px;
  background: var(--el-fill-color-light);
  font-size: 13px;
  line-height: 1.6;
  color: var(--el-text-color-regular);
}

.import-upload__icon {
  margin-bottom: 6px;
  color: var(--el-color-primary);
}

.import-upload__hint {
  margin-top: 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.import-summary {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 14px;
  margin-bottom: 8px;
  font-size: 13px;
}

.import-file {
  font-weight: 600;
}

.import-count {
  color: var(--el-text-color-secondary);
}

.import-count.is-create {
  color: var(--el-color-success);
}

.import-count.is-update {
  color: var(--el-color-primary);
}

.import-count.is-fail {
  color: var(--el-color-danger);
}

.import-count.is-warn {
  color: var(--el-color-warning-dark-2);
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

.import-muted {
  font-size: 12px;
  color: var(--el-text-color-placeholder);
}
</style>
