<script lang="ts" setup>
/**
 * 八期 B-01：全站统一空态（替代散落的 Element 空状态大图与裸灰字）
 *
 * 形态：克制 26px 1.65px 线性图标（浅石板灰圆圈底座）+ 一行人话说明
 *      + 可选一行更淡的补充 + 可选一个主动作。
 *
 * 用法：
 *   <ChEmpty icon="inbox" text="还没有待确认的收件" hint="拖张截图或粘贴一段文字就能识别" />
 *   <ChEmpty icon="folder" text="暂无回款记录">
 *     <el-button size="small" @click="open">登记回款</el-button>
 *   </ChEmpty>
 */
import ChIcon from './ChIcon.vue'
import type { ChIconName } from './ChIcon.vue'

defineOptions({ name: 'ChEmpty' })

withDefaults(
  defineProps<{
    /** 主线性图标 */
    icon?: ChIconName
    /** 一行人话说明（必填，15px 石板黑） */
    text: string
    /** 更淡的补充说明（12.5px 石板灰） */
    hint?: string
    /** 紧凑模式：无图标底座、纵向更矮，用于表格内空态 */
    dense?: boolean
  }>(),
  { icon: 'inbox', hint: '', dense: false }
)
</script>

<template>
  <div class="ch-empty" :class="{ 'is-dense': dense }">
    <span v-if="!dense" class="ch-empty__icon">
      <ChIcon :name="icon" :size="20" />
    </span>
    <p class="ch-empty__text">{{ text }}</p>
    <p v-if="hint" class="ch-empty__hint">{{ hint }}</p>
    <div v-if="$slots.default" class="ch-empty__action">
      <slot></slot>
    </div>
  </div>
</template>

<style scoped>
.ch-empty {
  display: flex;
  flex-direction: column;
  gap: 8px;
  align-items: center;
  justify-content: center;
  padding: 30px 18px;
  text-align: center;
}

.ch-empty.is-dense {
  gap: 4px;
  padding: 16px 12px;
}

.ch-empty__icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 46px;
  height: 46px;
  color: var(--ap-ink-3);
  background: var(--ap-bg-subtle);
  border: 0.5px solid var(--ap-line-soft);
  border-radius: 50%;
}

.ch-empty__text {
  margin: 0;
  font-size: 13.5px;
  font-weight: 500;
  color: var(--ap-ink-2);
}

.ch-empty.is-dense .ch-empty__text {
  font-size: 12.5px;
  font-weight: 400;
  color: var(--ap-ink-3);
}

.ch-empty__hint {
  max-width: 320px;
  margin: 0;
  font-size: 12px;
  line-height: 1.6;
  color: var(--ap-ink-3);
}

.ch-empty__action {
  margin-top: 4px;
}
</style>
