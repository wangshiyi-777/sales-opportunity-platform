<template>
  <section v-if="checkPermi(['channel:annual-target:query'])" class="goal">
    <div class="goal__head">
      <h2>{{ year }} 年目标</h2>
      <el-button link type="primary" size="small" @click="targetVisible = true">
        {{ targets.length ? '调整' : '设置目标' }}
      </el-button>
    </div>
    <p v-if="!targets.length" class="goal__empty"
      >设好签约、回款、追欠目标后，这里显示完成到哪了。</p
    >
    <div v-for="row in targets" :key="row.id" class="goal__group">
      <div v-if="targets.length > 1" class="goal__who">
        {{ row.userName || '全公司' }}{{ row.channelName ? '，' + row.channelName : '' }}
      </div>
      <div v-for="line in lines(row)" :key="line.label" class="goal__line">
        <span class="goal__label">{{ line.label }}</span>
        <div class="goal__track">
          <div class="goal__fill" :style="{ width: line.pct + '%' }"></div>
        </div>
        <span class="goal__pct">{{ line.pct }}%</span>
        <span class="goal__nums">{{ formatWan(line.done) }} / {{ formatWan(line.target) }}</span>
      </div>
    </div>

    <el-drawer
      v-model="targetVisible"
      title="年度目标"
      size="820px"
      destroy-on-close
      @closed="load"
    >
      <AnnualTargetPage />
    </el-drawer>
  </section>
</template>

<script setup lang="ts">
import { AnnualTargetApi, AnnualTargetProgress } from '@/api/channel/annualtarget'
import { checkPermi } from '@/utils/permission'
import { formatWan } from '../components/useChannelFormat'
import AnnualTargetPage from '../annualtarget/index.vue'

/** 看板侧栏：年度目标完成度（签约 / 回款 / 追欠） */
defineOptions({ name: 'ChannelFocusCard' })

const year = new Date().getFullYear()
const targets = ref<AnnualTargetProgress[]>([])
const targetVisible = ref(false)

/** 后端返回的完成率已是百分数 */
const pct = (rate?: number | null) => Math.min(100, Math.max(0, Math.round(Number(rate ?? 0))))

const lines = (row: AnnualTargetProgress) =>
  [
    { label: '签约', target: row.signTarget, done: row.signedAmount, pct: pct(row.signRate) },
    {
      label: '回款',
      target: row.receiptTarget,
      done: row.receivedAmount,
      pct: pct(row.receiptRate)
    },
    { label: '追欠', target: row.debtTarget, done: row.debtRecoveredAmount, pct: pct(row.debtRate) }
  ].filter((line) => Number(line.target) > 0)

const load = async () => {
  targets.value = checkPermi(['channel:annual-target:query'])
    ? await AnnualTargetApi.progress(year).catch((): AnnualTargetProgress[] => [])
    : []
}
onMounted(load)
defineExpose({ load })
</script>

<style scoped>
.goal {
  padding: 16px 20px;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 10px;
  font-variant-numeric: tabular-nums;
}

.goal__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}

.goal__head h2 {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
}

.goal__empty {
  margin: 0;
  font-size: 13px;
  line-height: 1.6;
  color: var(--el-text-color-secondary);
}

.goal__group + .goal__group {
  margin-top: 12px;
}

.goal__who {
  margin-bottom: 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.goal__line {
  display: grid;
  grid-template-columns: 30px minmax(0, 1fr) 36px;
  gap: 2px 10px;
  align-items: center;
  padding: 4px 0;
  font-size: 13px;
}

.goal__track {
  height: 8px;
  overflow: hidden;
  background: var(--el-fill-color-light);
  border-radius: 4px;
}

.goal__fill {
  height: 100%;
  background: var(--el-color-primary);
  border-radius: 4px;
}

.goal__pct {
  font-weight: 600;
  text-align: right;
}

.goal__nums {
  grid-column: 2 / -1;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
