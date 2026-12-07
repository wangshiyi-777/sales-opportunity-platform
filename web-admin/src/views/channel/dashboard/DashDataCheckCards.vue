<template>
  <!--
    E-36：数据体检「差异卡片」。
    每类问题一张卡：件数、涉及金额（有权限才显示）、最近一次检查时间，点卡直接去对应页筛出来。
    全部达标时整块换成一行「都齐了」——不占版面。
  -->
  <section v-if="loaded" class="dcheck">
    <template v-if="warns.length">
      <div class="dcheck__head">
        <span class="dcheck__title">要补的数据 {{ warns.length }} 类</span>
        <span class="dcheck__meta">最近检查：{{ asOf }}</span>
      </div>
      <div class="dcheck__cards">
        <button
          v-for="card in warns"
          :key="card.key"
          type="button"
          class="dcard"
          :title="card.hint || ''"
          @click="emit('go', card)"
        >
          <span class="dcard__label">{{ card.label }}</span>
          <b class="dcard__count">{{ card.count }}</b>
          <span v-if="card.amount != null && Number(card.amount) > 0" class="dcard__amount">
            涉及 {{ formatWan(card.amount) }}
          </span>
          <span v-else class="dcard__amount is-muted">{{ card.hint }}</span>
        </button>
      </div>
    </template>
    <div v-else class="dcheck__ok">
      自检 {{ total }} 项全部达标，系统里的数据是完整的一份。
    </div>
  </section>
</template>

<script setup lang="ts">
import { formatWan } from '../components/useChannelFormat'

defineOptions({ name: 'DashDataCheckCards' })

interface CheckItem {
  key: string
  label: string
  count: number | string
  level: string
  hint?: string | null
  amount?: number | string | null
}

const props = defineProps<{
  checks?: CheckItem[]
  asOfDate?: string | null
}>()

const emit = defineEmits<{ (e: 'go', card: CheckItem): void }>()

const loaded = computed(() => Array.isArray(props.checks))
const total = computed(() => props.checks?.length ?? 0)
const asOf = computed(() => props.asOfDate || '—')
const warns = computed(() => (props.checks ?? []).filter((item) => item.level !== 'ok'))
</script>

<style scoped lang="scss">
.dcheck {
  margin-bottom: 14px;
}

.dcheck__head {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 8px;
}

.dcheck__title {
  font-size: 13px;
  color: var(--el-color-warning-dark-2);
}

.dcheck__meta {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.dcheck__cards {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(200px, 1fr));
  gap: 10px;
}

.dcard {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 10px 12px;
  text-align: left;
  background: var(--el-color-warning-light-9);
  border: 1px solid var(--el-color-warning-light-5);
  border-radius: 8px;
  cursor: pointer;

  &:hover {
    border-color: var(--el-color-primary-light-5);
  }
}

.dcard__label {
  font-size: 12px;
  color: var(--el-text-color-regular);
}

.dcard__count {
  font-size: 20px;
  font-weight: 600;
  color: var(--el-color-warning-dark-2);
  font-variant-numeric: tabular-nums;
}

.dcard__amount {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;

  &.is-muted {
    color: var(--el-text-color-placeholder);
  }
}

.dcheck__ok {
  padding: 10px 12px;
  font-size: 13px;
  color: var(--el-color-success);
  background: var(--el-color-success-light-9);
  border-radius: 8px;
}
</style>
