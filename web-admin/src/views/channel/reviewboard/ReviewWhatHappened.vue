<template>
  <section class="card" :class="{ cd: isLiquid }" :data-glass="isLiquid ? 'card' : undefined">
    <div class="card-head">
      <b>{{ title }}发生了什么（系统整理）</b>
    </div>
    <div v-for="group in whatGroups" :key="group.key" class="what">
      <div class="what__head">
        <span class="what__key">{{ group.label }}</span>
        <span class="what__sum">{{ group.summary }}</span>
      </div>
      <div v-if="group.items.length === 0" class="what__empty">—</div>
      <template v-else>
        <div v-for="(item, index) in visibleItems(group)" :key="index" class="what__item">
          <span class="what__name">{{ item.name }}</span>
          <span class="what__side">{{ item.side }}</span>
        </div>
        <el-button
          v-if="group.items.length > MAX_WHAT_ITEMS"
          link
          type="primary"
          size="small"
          class="what__more"
          @click="toggleGroup(group.key)"
        >
          {{ expanded[group.key] ? '收起' : `展开全部 ${group.items.length} 条` }}
        </el-button>
      </template>
    </div>
  </section>
</template>

<script setup lang="ts">
import { reactive } from 'vue'

/** 「这个月发生了什么」每条：名字 + 右侧金额/提示 */
export interface WhatItem {
  name: string
  side: string
}

/**
 * 复盘「这个月发生了什么（系统整理）」卡（从 reviewboard/index.vue 机械抽出，结构与类名原样搬）：
 * 签下 / 收到 / 丢单 / 卡住四组，先列 5 条、超出折叠。分组数据由父组件算好传入。
 */
defineOptions({ name: 'ReviewWhatHappened' })

const props = defineProps<{
  isLiquid: boolean
  title: string
  whatGroups: { key: string; label: string; summary: string; items: WhatItem[] }[]
}>()

/** 每类最多先列 5 条，超出折叠，点「展开」看全部 */
const MAX_WHAT_ITEMS = 5
const expanded = reactive<Record<string, boolean>>({
  signed: false,
  received: false,
  lost: false,
  stuck: false
})
const visibleItems = (group: { key: string; items: WhatItem[] }) =>
  expanded[group.key] ? group.items : group.items.slice(0, MAX_WHAT_ITEMS)
const toggleGroup = (key: string) => {
  expanded[key] = !expanded[key]
}
void props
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
  align-items: baseline;
  gap: 10px;
  margin-bottom: 8px;
}

.what {
  padding: 7px 0;

  & + & {
    border-top: 1px dashed var(--el-border-color-lighter);
  }

  &__head {
    display: flex;
    gap: 10px;
    font-size: 13px;
    line-height: 1.6;
  }

  &__key {
    flex-shrink: 0;
    width: 42px;
    color: var(--el-text-color-secondary);
  }

  &__sum {
    flex: 1;
  }

  &__empty {
    padding-left: 52px;
    font-size: 13px;
    color: var(--el-text-color-secondary);
  }

  &__item {
    display: flex;
    gap: 10px;
    justify-content: space-between;
    padding: 2px 0 2px 52px;
    font-size: 13px;
    line-height: 1.6;
  }

  &__name {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &__side {
    flex-shrink: 0;
    font-variant-numeric: tabular-nums;
    color: var(--el-text-color-regular);
  }

  &__more {
    margin-left: 52px;
  }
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

html[data-ui-edition='liquid'] .what + .what {
  border-top-color: var(--line);
}

html[data-ui-edition='liquid'] .what__sum,
html[data-ui-edition='liquid'] .what__name {
  color: var(--tx);
}

html[data-ui-edition='liquid'] .what__side {
  color: var(--tx2);
  font-variant-numeric: tabular-nums;
}

html[data-ui-edition='liquid'] .what__key,
html[data-ui-edition='liquid'] .what__empty {
  color: var(--tx3);
}
</style>
