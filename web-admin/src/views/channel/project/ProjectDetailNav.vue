<template>
  <!--
    项目详情顶栏「列表第 i/N 单 + 上下单」：
    悬停按钮先预览上下单名称，点了才切；Alt+← / Alt+→ 乘车同理。
    只在看板给了同口径的列表时才显示序号（直接打开链接进来没有列表上下文，只给上/下）。
  -->
  <div class="detail-nav">
    <el-tooltip :content="prevHint" placement="bottom" :disabled="!hasPrev">
      <el-button link :disabled="!hasPrev" @click="$emit('prev')">‹ 上一个</el-button>
    </el-tooltip>
    <span v-if="position" class="detail-nav__pos">{{ position.index + 1 }} / {{ position.total }}</span>
    <el-tooltip :content="nextHint" placement="bottom" :disabled="!hasNext">
      <el-button link :disabled="!hasNext" @click="$emit('next')">下一个 ›</el-button>
    </el-tooltip>
    <span class="detail-nav__kbd" title="Alt + ← / → 切换上下单">Alt ← / →</span>
  </div>
</template>

<script setup lang="ts">
defineOptions({ name: 'ProjectDetailNav' })

const props = defineProps<{
  /** 当前在第几单 / 共几单；列表上下文缺失时为 null */
  position?: { index: number; total: number } | null
  prevName?: string | null
  nextName?: string | null
  hasPrev?: boolean
  hasNext?: boolean
}>()

defineEmits<{ (e: 'prev'): void; (e: 'next'): void }>()

const prevHint = computed(() => (props.prevName ? `上一单：${props.prevName}` : '已经是第一单'))

const nextHint = computed(() => (props.nextName ? `下一单：${props.nextName}` : '已经是最后一单'))
</script>

<style scoped lang="scss">
.detail-nav {
  display: flex;
  align-items: center;
  gap: 6px;
}

.detail-nav__pos {
  padding: 0 6px;
  font-size: 12px;
  line-height: 18px;
  color: var(--el-text-color-secondary);
  background: var(--el-fill-color-light);
  border-radius: 9px;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.detail-nav__kbd {
  padding: 0 5px;
  font-size: 11px;
  line-height: 16px;
  color: var(--el-text-color-placeholder);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 3px;
  white-space: nowrap;
}
</style>
