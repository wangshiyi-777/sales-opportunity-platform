<template>
  <aside class="ledger__rail" :class="{ cd: isLiquid }" :data-glass="isLiquid ? 'card' : undefined">
    <div class="card">
      <div class="card-head">
        <b>联系人</b>
        <el-button
          link
          type="primary"
          size="small"
          v-hasPermi="['channel:party-contact:create']"
          @click="emit('addContact')"
        >
          加联系人
        </el-button>
      </div>
      <div v-if="contacts.length === 0" class="muted-line">还没有联系人</div>
      <div v-for="item in contacts.slice(0, 5)" :key="item.id" class="line">
        <span class="line__main">{{ item.name }}</span>
        <span class="line__side">{{ item.position || item.phone || '' }}</span>
      </div>
    </div>

    <div class="card">
      <div class="card-head">
        <b>合作底线</b>
        <el-button
          link
          type="primary"
          size="small"
          v-hasPermi="['channel:party-rule:query']"
          @click="emit('openRule')"
        >
          改规则
        </el-button>
      </div>
      <div v-if="rules.length === 0" class="muted-line">还没有设底线</div>
      <div v-for="item in rules" :key="item.id" class="line">
        <span class="line__main">{{ item.ruleLabel || ruleLabel(item.ruleType) }}</span>
        <span class="line__side">{{ ruleValueText(item) }}</span>
      </div>
    </div>
  </aside>
</template>

<script setup lang="ts">
import type { PartyContact } from '@/api/channel/partycontact'
import { PARTY_RULE_TYPES, type PartyRule } from '@/api/channel/partyrule'
import { formatWan } from '../components/useChannelFormat'

/**
 * 渠道账右栏（从 ledger/index.vue 机械抽出，结构与类名原样搬）：联系人（最多 5 条）+ 合作底线规则。
 * 打开表单动作通过 emit 交回父组件；规则阈值展示与父组件同口径。
 */
defineOptions({ name: 'LedgerChannelRail' })

defineProps<{
  isLiquid: boolean
  contacts: PartyContact[]
  rules: PartyRule[]
}>()
const emit = defineEmits<{ addContact: []; openRule: [] }>()

const ruleLabel = (type?: string) =>
  PARTY_RULE_TYPES.find((item) => item.value === type)?.label ?? type ?? ''
const ruleValueText = (item: PartyRule) => {
  const type = PARTY_RULE_TYPES.find((row) => row.value === item.ruleType)
  if (type?.unit === 'ratio') {
    return `不低于 ${(Number(item.threshold) * 100).toFixed(0)}%`
  }
  return `${formatWan(item.threshold)}`
}
</script>

<style scoped lang="scss">
.card {
  padding: 12px;
  margin-bottom: 12px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
}

.card-head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 8px;

  &__hint {
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }
}

.line {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
  padding: 4px 0;
  font-size: 13px;

  &__main {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &__date {
    font-variant-numeric: tabular-nums;
    color: var(--el-text-color-secondary);
  }

  &__side {
    flex-shrink: 0;
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }
}

.proj-link {
  color: var(--el-color-primary);
  cursor: pointer;
}

.flow-type {
  &.is-danger {
    color: var(--el-color-danger);
  }

  &.is-success {
    color: var(--el-color-success);
  }

  &.is-warning {
    color: var(--el-color-warning-dark-2);
  }

  &.is-primary {
    color: var(--el-color-primary);
  }
}

.is-primary {
  color: var(--el-color-primary);
}

.muted-line {
  padding: 6px 0;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.is-danger {
  color: var(--el-color-danger);
}

.is-success {
  color: var(--el-color-success);
}

.is-warning {
  color: var(--el-color-warning-dark-2);
}

html[data-ui-edition='liquid'] .card {
  padding: 12px 0 0;
  margin-bottom: 12px;
  border: 0;
  border-top: 1px solid var(--line);
  border-radius: 0;
}

html[data-ui-edition='liquid'] .card-head b {
  font-size: 15px;
  font-weight: 600;
  color: var(--tx);
}

html[data-ui-edition='liquid'] .card-head__hint,
html[data-ui-edition='liquid'] .muted-line,
html[data-ui-edition='liquid'] .line__side,
html[data-ui-edition='liquid'] .line__date {
  color: var(--tx3);
}

html[data-ui-edition='liquid'] .line__main {
  color: var(--tx);
}

html[data-ui-edition='liquid'] .proj-link {
  color: var(--tx);
}

html[data-ui-edition='liquid'] .proj-link:hover {
  color: var(--ac);
}

html[data-ui-edition='liquid'] .flow-type.is-danger,
html[data-ui-edition='liquid'] .is-danger {
  color: var(--bad);
}

html[data-ui-edition='liquid'] .flow-type.is-success,
html[data-ui-edition='liquid'] .is-success {
  color: var(--ok);
}

html[data-ui-edition='liquid'] .flow-type.is-warning,
html[data-ui-edition='liquid'] .is-warning {
  color: var(--warn);
}

html[data-ui-edition='liquid'] .flow-type.is-primary,
html[data-ui-edition='liquid'] .is-primary {
  color: var(--ac);
}

html[data-ui-edition='liquid'] .card[data-glass='table'] {
  background: transparent;
  border-radius: var(--r);
}

.ledger__side,
.ledger__rail {
  position: sticky;
  top: 0;
}

html[data-ui-edition='liquid'] .ledger__side,
html[data-ui-edition='liquid'] .ledger__main,
html[data-ui-edition='liquid'] .ledger__rail {
  background: transparent;
  border-radius: var(--r);
}

html[data-ui-edition='liquid'] .ledger__side.cd,
html[data-ui-edition='liquid'] .ledger__main.cd,
html[data-ui-edition='liquid'] .ledger__rail.cd {
  padding: 14px 16px;
}
/* liquid: 右栏内层卡改成标题 + 细分割线，不再白卡套白卡 */
html[data-ui-edition='liquid'] .ledger__rail .card {
  padding: 0 0 10px;
  margin-bottom: 10px;
  background: transparent;
  border: 0;
  border-bottom: 1px solid var(--ap-line-soft, var(--el-border-color-lighter));
  border-radius: 0;
}
</style>
