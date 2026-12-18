<script lang="ts" setup>
/**
 * 九期 Phase 0 · 整数/小数双色阶金额展示
 *
 * 口径唯一入口：useChannelFormat.splitWanParts（原函数签名零破坏）。
 * 空值一律显示 `—`，绝不把 NULL 价格当 0 计算。
 */
import { computed } from 'vue'
import { splitWanParts } from '@/views/channel/components/useChannelFormat'

defineOptions({ name: 'SplitAmount' })

const props = withDefaults(
  defineProps<{
    value?: number | string | null
    /** 单位后缀，默认「万」（splitWanParts 按 ≥1 万自动切换） */
    unit?: string
    /** 空值占位，默认 `—` */
    empty?: string
    /** 是否显示前缀符号（如 ¥），默认不显示 */
    prefix?: string
  }>(),
  { value: null, unit: '万', empty: '—', prefix: '' }
)

const parts = computed(() => splitWanParts(props.value, props.empty))
</script>

<template>
  <span class="amt-split">
    <template v-if="parts.empty">
      <span class="amt-int">{{ parts.empty }}</span>
    </template>
    <template v-else>
      <span v-if="prefix" class="amt-pre">{{ prefix }}</span>
      <span class="amt-int">{{ parts.int }}</span>
      <span v-if="parts.dec" class="amt-dec">.{{ parts.dec }}</span>
      <span v-if="parts.unit" class="amt-u">{{ parts.unit || unit }}</span>
    </template>
  </span>
</template>

<style scoped>
.amt-split {
  display: inline-flex;
  align-items: baseline;
  font-variant-numeric: tabular-nums;
  font-feature-settings: 'tnum' 1;
  white-space: nowrap;
}
</style>
