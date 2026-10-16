<template>
  <el-row :gutter="12" class="mt-12px">
    <!-- 39. 需要关注的项目：按风险分取前 5 -->
    <el-col v-if="checkPermi(['channel:debt:query'])" :xs="24" :lg="targets.length ? 14 : 24">
      <el-card shadow="never">
        <template #header>
          <div class="flex items-center justify-between">
            <span>需要关注的项目</span>
            <span class="focus__muted">按停留天数、欠款、承诺兑现和渠道画像打分</span>
          </div>
        </template>
        <el-empty v-if="!risks.length" description="没有高风险项目" :image-size="50" />
        <div
          v-for="item in risks"
          :key="item.opportunityId"
          class="focus__row"
          @click="emit('open', item.opportunityId, item.opportunityName)"
        >
          <el-tag size="small" :type="projectRiskLevel(item.level).type">{{
            Math.round(Number(item.score))
          }}</el-tag>
          <span class="focus__name">{{ item.opportunityName }}</span>
          <span class="focus__muted">{{ item.channelName || '' }}</span>
          <span class="focus__reason">{{ item.reason }}</span>
        </div>
      </el-card>
    </el-col>

    <!-- 59. 年度目标完成度 -->
    <el-col v-if="targets.length" :xs="24" :lg="10">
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
import { ProjectRisk, ProjectRiskApi, projectRiskLevel } from '@/api/channel/projectrisk'
import { AnnualTargetApi, AnnualTargetProgress } from '@/api/channel/annualtarget'
import { checkPermi } from '@/utils/permission'
import AnnualTargetPage from '../annualtarget/index.vue'

/** 看板：需要关注的项目（风险分前 5）＋年度目标完成度 */
defineOptions({ name: 'ChannelFocusCard' })

const emit = defineEmits<{ open: [id: number, name: string] }>()
const year = new Date().getFullYear()
const risks = ref<ProjectRisk[]>([])
const targets = ref<AnnualTargetProgress[]>([])
const targetVisible = ref(false)

/** 后端返回的完成率已是百分数 */
const pct = (rate?: number | null) => Math.min(100, Math.max(0, Math.round(Number(rate ?? 0))))

const load = async () => {
  const [r, t] = await Promise.all([
    checkPermi(['channel:debt:query'])
      ? ProjectRiskApi.list(5).catch((): ProjectRisk[] => [])
      : Promise.resolve<ProjectRisk[]>([]),
    checkPermi(['channel:annual-target:query'])
      ? AnnualTargetApi.progress(year).catch((): AnnualTargetProgress[] => [])
      : Promise.resolve<AnnualTargetProgress[]>([])
  ])
  risks.value = r.filter((item) => item.level !== 'low')
  targets.value = t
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
