<template>
  <div v-if="needsExtra" class="inbox-extra">
    <template v-if="card.kind === 'new_opportunity'">
      <label class="inbox-extra__label">新项目名</label>
      <input v-model="card.title" class="inbox-extra__input" placeholder="新项目叫什么" />
    </template>
    <template v-else-if="card.kind === 'debt_promise'">
      <label class="inbox-extra__label">约定还款日</label>
      <input
        v-model="card.dueDate"
        type="date"
        class="inbox-extra__input is-date"
        :disabled="promiseLocked"
      />
      <span v-if="promiseLocked" class="inbox-extra__warn">这一条要老板登记</span>
    </template>
  </div>
</template>

<script setup lang="ts">
import type { InboxCard } from '@/api/channel/inbox'
import { checkPermi } from '@/utils/permission'

/**
 * 十期 Batch 1：随手记新增两类卡片的补充字段。
 *
 * new_opportunity 直接建新项目，标题即项目名；debt_promise 需要约定还款日（yyyy-MM-dd）。
 * 还款承诺后端要 channel:debt:create + channel:finance:secret（只有总控有），
 * 行级 canAdoptFinance 为 false 或本人没有这两个码时，日期控件锁住并提示交给老板登记。
 */
defineOptions({ name: 'InboxCardExtraFields' })

const props = defineProps<{
  card: InboxCard
  canAdoptFinance: boolean
}>()

const canPromise = computed(
  () => checkPermi(['channel:debt:create']) && checkPermi(['channel:finance:secret'])
)

const promiseLocked = computed(
  () => props.card.kind === 'debt_promise' && (props.canAdoptFinance === false || !canPromise.value)
)

const needsExtra = computed(
  () => props.card.kind === 'new_opportunity' || props.card.kind === 'debt_promise'
)
</script>

<style scoped>
.inbox-extra {
  display: flex;
  flex: 1 0 100%;
  gap: 6px;
  align-items: center;
  padding-left: 26px;
  box-sizing: border-box;
}

.inbox-extra__label {
  flex: none;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.inbox-extra__input {
  flex: 1;
  min-width: 0;
  height: 24px;
  padding: 0 6px;
  font-size: 13px;
  color: var(--el-text-color-primary);
  background: var(--el-fill-color-blank);
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
  outline: none;
}

.inbox-extra__input:focus {
  border-color: var(--el-color-primary);
}

.inbox-extra__input.is-date {
  flex: none;
  width: 148px;
  font-variant-numeric: tabular-nums;
}

.inbox-extra__warn {
  font-size: 12px;
  color: var(--el-color-warning);
}
</style>
