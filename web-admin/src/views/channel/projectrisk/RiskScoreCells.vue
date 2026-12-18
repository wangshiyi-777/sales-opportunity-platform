<template>
  <!--
    E-84：风险登记「概率 × 影响」两维打分。
    有修改权限的人直接在这行改两格（1~5），改完立刻存并重排；
    没打分的那格显示「自动」，点开选一次就成了人工登记；清掉（选「自动」）回到系统算的分。
  -->
  <div class="rscore">
    <el-select
      :model-value="row.riskProbability ?? 0"
      size="small"
      :disabled="!editable"
      class="rscore__sel"
      title="发生概率（1 很低 ~ 5 几乎确定）"
      @update:model-value="(value) => change('probability', Number(value))"
    >
      <el-option
        v-for="item in LEVELS"
        :key="item"
        :label="item === 0 ? '自动' : `${item}`"
        :value="item"
      />
    </el-select>
    <span class="rscore__x">×</span>
    <el-select
      :model-value="row.riskImpact ?? 0"
      size="small"
      :disabled="!editable"
      class="rscore__sel"
      title="影响大小（1 无关紧要 ~ 5 直接影响回款）"
      @update:model-value="(value) => change('impact', Number(value))"
    >
      <el-option
        v-for="item in LEVELS"
        :key="item"
        :label="item === 0 ? '自动' : `${item}`"
        :value="item"
      />
    </el-select>
  </div>
</template>

<script setup lang="ts">
import { ElMessage } from 'element-plus'
import { ProjectRiskApi, type ProjectRisk } from '@/api/channel/projectrisk'

defineOptions({ name: 'RiskScoreCells' })

const props = defineProps<{
  row: ProjectRisk
  editable: boolean
}>()

const emit = defineEmits<{ (e: 'saved'): void }>()

const LEVELS = [0, 1, 2, 3, 4, 5]
const saving = ref(false)

const change = async (field: 'probability' | 'impact', value: number) => {
  if (saving.value) return
  const probability = field === 'probability' ? value : (props.row.riskProbability ?? 0)
  const impact = field === 'impact' ? value : (props.row.riskImpact ?? 0)
  if (value !== 0 && (probability === 0 || impact === 0)) {
    ElMessage.info('概率和影响都要填（都选「自动」就是回到系统算的分）')
    return
  }
  saving.value = true
  try {
    await ProjectRiskApi.score(props.row.opportunityId, probability || null, impact || null)
    emit('saved')
  } finally {
    saving.value = false
  }
}
</script>

<style scoped lang="scss">
.rscore {
  display: inline-flex;
  align-items: center;
  gap: 2px;
}

.rscore__sel {
  width: 58px;
}

.rscore__x {
  font-size: 12px;
  color: var(--el-text-color-placeholder);
}
</style>
