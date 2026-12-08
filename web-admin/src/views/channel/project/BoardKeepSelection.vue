<template>
  <!--
    E-80：看板「跨页选中保持」。
    以前翻到下一页，上一页勾的那几单就悄悄没了，回头还得再翻回去找。
    现在每勾一次都记在本机（按页面会话 key 区分），翻页回来还在；顶部给一条「还勾着 N 条」，
    可以一键带回当前视图（只把还在本页列表里的勾回来），也可以一键清空。
  -->
  <div v-if="count > 0" class="keep">
    <span class="keep__text">上几页还勾着 <b class="keep__n">{{ count }}</b> 条</span>
    <el-button link type="primary" size="small" :disabled="!restorable" @click="emit('restore')">
      {{ restorable ? `带回这 ${restorable} 条` : '当前视图没有这些单' }}
    </el-button>
    <el-button link size="small" @click="emit('clear')">清空勾选</el-button>
  </div>
</template>

<script setup lang="ts">
defineOptions({ name: 'BoardKeepSelection' })

const props = defineProps<{
  /** 跨页记住的商机编号 */
  ids: number[]
  /** 其中当前视图里还在的，几条可以一键勾回 */
  restorable: number
}>()

const emit = defineEmits<{
  (e: 'restore'): void
  (e: 'clear'): void
}>()

const count = computed(() => props.ids.length)
</script>

<style scoped lang="scss">
.keep {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  width: fit-content;
  margin-bottom: 8px;
  padding: 4px 10px;
  font-size: 12px;
  color: var(--el-text-color-regular);
  background: var(--el-color-primary-light-9);
  border-radius: 6px;
}

.keep__text {
  color: var(--el-text-color-secondary);
}

.keep__n {
  font-size: 13px;
  color: var(--el-color-primary);
  font-variant-numeric: tabular-nums;
}
</style>
