<template>
  <el-row :gutter="12" class="mt-12px">
    <!-- 59. 年度目标完成度 -->
    <el-col v-if="targets.length" :xs="24">
      <el-card shadow="never">
        <template #header>
          <div class="flex items-center justify-between">
            <span>{{ year }} 年目标</span>
            <el-button link type="primary" @click="targetVisible = true">设置</el-button>
          </div>
        </template>
        <div v-for="row in targets" :key="row.id" class="focus__target">
          <div class="focus__muted"
            >{{ row.userName || '全公司' }} · {{ row.channelName || '不限渠道' }}</div
          >
          <div v-if="row.signTarget" class="focus__bar">
            <span>签约</span>
            <el-progress :percentage="pct(row.signRate)" :stroke-width="8" />
          </div>
          <div v-if="row.receiptTarget" class="focus__bar">
            <span>回款</span>
            <el-progress :percentage="pct(row.receiptRate)" :stroke-width="8" />
          </div>
          <div v-if="row.debtTarget" class="focus__bar">
            <span>追欠</span>
            <el-progress :percentage="pct(row.debtRate)" :stroke-width="8" />
          </div>
        </div>
      </el-card>
    </el-col>
  </el-row>
  <div
    v-if="!targets.length && checkPermi(['channel:annual-target:query'])"
    class="focus__muted mt-6px"
  >
    还没设年度目标，
    <el-button link type="primary" size="small" @click="targetVisible = true">设置目标</el-button>
    后这里会显示完成度。
  </div>

  <el-drawer v-model="targetVisible" title="年度目标" size="820px" destroy-on-close @closed="load">
    <AnnualTargetPage />
  </el-drawer>
</template>

<script setup lang="ts">
import { AnnualTargetApi, AnnualTargetProgress } from '@/api/channel/annualtarget'
import { checkPermi } from '@/utils/permission'
import AnnualTargetPage from '../annualtarget/index.vue'

/** 看板：年度目标完成度（风险项目并入「风险提醒」列表，不再单列） */
defineOptions({ name: 'ChannelFocusCard' })

const year = new Date().getFullYear()
const targets = ref<AnnualTargetProgress[]>([])
const targetVisible = ref(false)

/** 后端返回的完成率已是百分数 */
const pct = (rate?: number | null) => Math.min(100, Math.max(0, Math.round(Number(rate ?? 0))))

const load = async () => {
  targets.value = checkPermi(['channel:annual-target:query'])
    ? await AnnualTargetApi.progress(year).catch((): AnnualTargetProgress[] => [])
    : []
}
onMounted(load)
defineExpose({ load })
</script>

<style scoped>
.focus__row {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 0;
  font-size: 13px;
  cursor: pointer;
  border-top: 1px solid var(--el-border-color-extra-light);
}

.focus__row:hover {
  background: var(--el-fill-color-light);
}

.focus__name {
  font-weight: 500;
}

.focus__reason {
  margin-left: auto;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.focus__muted {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.focus__target + .focus__target {
  margin-top: 10px;
}

.focus__bar {
  display: grid;
  grid-template-columns: 36px 1fr;
  align-items: center;
  font-size: 12px;
}
</style>
