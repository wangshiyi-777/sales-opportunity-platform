<template>
  <section v-if="shown" class="share ch-panel">
    <div class="share__head ch-group-title" @click="expanded = !expanded">
      <span>谁干了多少</span>
      <span class="ch-text-muted">研发按 Codeup 活跃天，实施按关单人天（零日报）</span>
      <el-button
        v-if="canSettle && !frozen"
        class="ml-auto"
        link
        type="primary"
        size="small"
        @click.stop="settleMode = !settleMode"
      >
        {{ settleMode ? '完成核定' : '核定人天' }}
      </el-button>
      <Icon :icon="expanded ? 'ep:arrow-up' : 'ep:arrow-down'" class="ch-text-muted ml-auto" />
    </div>

    <el-skeleton v-if="loading" :rows="3" animated />
    <template v-else>
      <div v-if="!rows.length" class="share__empty">还没有可统计的成员产出。</div>
      <div v-for="row in rows" :key="row.userId" class="share__row">
        <span class="share__name">{{ row.nickname || `用户 ${row.userId}` }}</span>
        <span class="ch-tag">{{ ROLE_LABELS[row.memberRole ?? 'impl'] ?? '成员' }}</span>
        <span class="share__stat ch-text-muted" v-if="row.codeupActiveDays">
          代码活跃 <b class="ch-num">{{ row.codeupActiveDays }}</b> 天
        </span>
        <span class="share__stat ch-text-muted" v-if="row.closedItemCount">
          关单 <b class="ch-num">{{ row.closedItemCount }}</b
          >（缺陷 {{ row.closedBugCount }}）
        </span>

        <template v-if="settleMode && !frozen">
          <el-input-number
            v-model="editDays[row.userId]"
            :min="0"
            :precision="2"
            :step="0.5"
            :controls="false"
            size="small"
            class="share__edit"
          />
        </template>
        <span v-else class="ch-num share__days">{{ row.settledManDays ?? '—' }} 人天</span>

        <span class="ch-num share__percent">{{ row.contributionPercent ?? 0 }}%</span>

        <!-- 金额列只有总控能拿到数据 -->
        <template v-if="row.dailyCostSnapshot != null">
          <span class="ch-num share__cost ch-text-muted"
            >日成本 {{ formatMoneyExact(row.dailyCostSnapshot) }}</span
          >
          <span class="ch-num share__cost">人工 {{ formatMoneyExact(row.settledLaborCost) }}</span>
        </template>
      </div>

      <div v-if="settleMode && !frozen" class="share__foot">
        <el-button size="small" @click="settleMode = false">取消</el-button>
        <el-button size="small" type="primary" :loading="saving" @click="saveSettle"
          >保存核定</el-button
        >
      </div>
      <!-- 占比是「谁干了多少」的核心，但它默认每人一行看不清合计对不对：先给一行合计 -->
      <div v-if="rows.length" class="share__sum">
        合计 <b class="ch-num">{{ totalDays }}</b> 人天 · 占比合计
        <b class="ch-num" :class="{ 'is-off': percentOff }">{{ totalPercent }}%</b>
      </div>
      <div v-if="frozen" class="share__frozen">项目已结项，人天与人工成本已冻结，不再变动。</div>
    </template>
  </section>
</template>

<script setup lang="ts">
import { MemberShareApi, MemberShare } from '@/api/channel/membershare'
import { formatMoneyExact } from '../../components/useChannelFormat'
import { useChannelPerm } from '../../components/useChannelPerm'
import { checkPermi } from '@/utils/permission'

/**
 * 项目成员贡献面板（二期 §2.4），紧随 P&L 面板。
 *
 * 三段可见性由服务端裁剪：PM 看不到金额列（字段为 null），研发只看自己一行。
 */
defineOptions({ name: 'ProjectMemberSharePanel' })

/** 人天合计（按两位小数，与列表展示一致） */
const totalDays = computed(() =>
  rows.value.reduce((sum, row) => sum + Number(row.settledManDays ?? 0), 0).toFixed(2)
)
/** 占比合计：正常应为 100%，四舍五入后可能差 1，明显偏离说明有人没算进去 */
const totalPercent = computed(() =>
  Math.round(rows.value.reduce((sum, row) => sum + Number(row.contributionPercent ?? 0), 0))
)
const percentOff = computed(() => totalPercent.value !== 100)

const props = defineProps<{ projectId?: number }>()
const message = useMessage()
const { canSecret } = useChannelPerm()

const ROLE_LABELS: Record<string, string> = { dev: '研发', pm: '项目经理', impl: '实施' }

const loading = ref(false)
const rows = ref<MemberShare[]>([])
const expanded = ref(false)
const settleMode = ref(false)
const saving = ref(false)
const editDays = reactive<Record<number, number | undefined>>({})
const frozen = computed(() => rows.value.some((row) => row.frozen))

const canSettle = computed(() => checkPermi(['channel:member-share:settle']))
// 有查看权限或总控才渲染
const shown = computed(
  () => !!props.projectId && (checkPermi(['channel:member-share:query']) || canSecret.value)
)

const load = async () => {
  if (!props.projectId || !shown.value) return
  loading.value = true
  try {
    rows.value = await MemberShareApi.summary(props.projectId)
    rows.value.forEach((row) => {
      editDays[row.userId] = row.settledManDays ?? 0
    })
    if (rows.value.length) expanded.value = true
  } catch {
    rows.value = []
  } finally {
    loading.value = false
  }
}
watch(() => props.projectId, load, { immediate: true })

const saveSettle = async () => {
  if (!props.projectId) return
  saving.value = true
  try {
    for (const row of rows.value) {
      const value = editDays[row.userId]
      if (value != null && value !== row.settledManDays) {
        await MemberShareApi.settle(props.projectId, row.userId, value)
      }
    }
    message.success('已核定')
    settleMode.value = false
    await load()
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.share {
  margin-bottom: 14px;
}

.share__head {
  margin-bottom: 6px;
  cursor: pointer;
}

.share__empty {
  padding: 16px 0;
  font-size: 13px;
  color: var(--ch-ink-3);
  text-align: center;
}

.share__row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  padding: 6px 0;
  font-size: 13px;
  border-bottom: 1px solid var(--ch-border-light);
}

.share__row:last-of-type {
  border-bottom: none;
}

.share__name {
  min-width: 80px;
  color: var(--ch-ink);
}

.share__stat {
  font-size: 12px;
}

.share__days {
  margin-left: auto;
  color: var(--ch-ink);
}

.share__edit {
  width: 90px;
  margin-left: auto;
}

.share__percent {
  min-width: 56px;
  font-weight: 600;
  color: var(--ch-primary);
  text-align: right;
}

.share__cost {
  font-size: 12px;
}

.share__foot {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding-top: 8px;
}

.share__frozen {
  margin-top: 6px;
  font-size: 12px;
  color: var(--ch-ink-3);
}

.share__sum {
  margin-top: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}

.share__sum .is-off {
  color: var(--el-color-danger);
}
</style>
