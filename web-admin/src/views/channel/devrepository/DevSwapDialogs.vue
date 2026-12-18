<template>
  <!-- 批量确认预览：先看每个仓库将挂到哪，再提交 -->
  <el-dialog v-model="previewVisible" title="批量确认预览（可逐行改目标或取消勾选）" width="860px">
    <el-table :data="previewRows" size="small" max-height="420">
      <el-table-column label="确认" width="60">
        <template #default="{ row }">
          <el-checkbox v-model="row.included" :disabled="row.skip" />
        </template>
      </el-table-column>
      <el-table-column label="仓库" min-width="180" prop="repositoryName" />
      <el-table-column label="将挂到" min-width="260">
        <template #default="{ row }">
          <span v-if="row.skip" class="dev-repo__muted">跳过</span>
          <el-select
            v-else
            v-model="row.picked"
            size="small"
            class="!w-240px"
            @change="onPickChange(row)"
          >
            <el-option
              v-for="option in row.options || []"
              :key="option.candidateType + '#' + option.candidateId"
              :label="`${option.candidateName}（${option.aiConfidence !== '' && option.aiConfidence != null ? 'AI ' + (Number(option.aiConfidence) * 100).toFixed(0) + '%' : '规则分 ' + option.ruleScore}）`"
              :value="option.candidateType + '#' + option.candidateId"
            />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="依据" align="center" width="90">
        <template #default="{ row }">
          <el-tag v-if="!row.skip" size="small" :type="row.by === 'AI' ? 'success' : 'info'">{{
            row.by
          }}</el-tag>
          <span v-else class="dev-repo__muted">—</span>
        </template>
      </el-table-column>
      <el-table-column label="说明" min-width="180">
        <template #default="{ row }">
          <span v-if="row.skip" class="dev-repo__warn">{{ row.reason }}</span>
          <span v-else>{{ row.candidateName }}</span>
        </template>
      </el-table-column>
    </el-table>
    <template #footer>
      <span class="dev-repo__muted mr-12px"
        >将挂 {{ includedCount }} 个，跳过 {{ previewRows.length - includedCount }} 个</span
      >
      <el-button @click="previewVisible = false">取消</el-button>
      <el-button type="primary" @click="submitBatch">确认提交</el-button>
    </template>
  </el-dialog>

  <!-- 换一个 / 手动挂：搜索项目或赢单商机 -->
  <el-dialog v-model="swapVisible" title="挂到项目或商机" width="560px">
    <el-input
      v-model="swapKeyword"
      placeholder="搜索项目 / 商机名称、客户"
      clearable
      @keyup.enter="searchCandidates"
    >
      <template #append><el-button @click="searchCandidates">搜索</el-button></template>
    </el-input>
    <div class="dev-swap__list">
      <div
        v-for="item in swapCandidates"
        :key="item.candidateType + '#' + item.candidateId"
        class="dev-swap__item"
      >
        <div>
          <b>{{ item.candidateName }}</b>
          <el-tag
            size="small"
            class="ml-5px"
            :type="item.candidateType === 'opportunity' ? 'warning' : 'info'"
            >{{ item.candidateType === 'opportunity' ? '商机' : '项目' }}</el-tag
          >
          <div class="dev-repo__muted">
            {{ item.customer || '—' }} · {{ item.stage || '—' }}
            <template v-if="item.amount"> · 合同额 {{ item.amount }}</template>
          </div>
        </div>
        <el-button size="small" type="primary" @click="confirmSwap(item)">挂到这里</el-button>
      </div>
      <el-empty v-if="!swapCandidates.length" description="没有匹配的候选" />
    </div>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed } from 'vue'

/** 批量确认预览 + 换一个候选列表两个弹窗（从 devrepository/index.vue 机械抽出，逻辑在 useDevSwap）。 */
defineOptions({ name: 'DevSwapDialogs' })

const props = defineProps<{
  swapVisible: boolean
  swapKeyword: string
  swapCandidates: any[]
  previewRows: any[]
  previewVisible: boolean
  includedCount: number
}>()
const emit = defineEmits<{
  'update:swapVisible': [value: boolean]
  'update:swapKeyword': [value: string]
  'update:previewVisible': [value: boolean]
  searchCandidates: []
  confirmSwap: [item: any]
  onPickChange: [row: any]
  submitBatch: []
}>()

const swapVisible = computed({
  get: () => props.swapVisible,
  set: (v) => emit('update:swapVisible', v)
})
const swapKeyword = computed({
  get: () => props.swapKeyword,
  set: (v) => emit('update:swapKeyword', v)
})
const previewVisible = computed({
  get: () => props.previewVisible,
  set: (v) => emit('update:previewVisible', v)
})
const previewRows = computed(() => props.previewRows)
const includedCount = computed(() => props.includedCount)
const swapCandidates = computed(() => props.swapCandidates)
const searchCandidates = () => emit('searchCandidates')
const confirmSwap = (item: any) => emit('confirmSwap', item)
const onPickChange = (row: any) => emit('onPickChange', row)
const submitBatch = () => emit('submitBatch')
</script>

<style scoped>
.dev-repo__muted {
  color: var(--el-text-color-secondary);
}

.dev-repo__warn {
  color: var(--el-color-warning);
}

.dev-swap__list {
  margin-top: 8px;
  max-height: 360px;
  overflow: auto;
}

.dev-swap__item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 0;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
</style>
