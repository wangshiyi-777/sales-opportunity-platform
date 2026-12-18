<template>
  <!-- 你的复盘 -->
  <section class="card" :class="{ cd: isLiquid }" :data-glass="isLiquid ? 'card' : undefined">
    <div class="card-head">
      <b>你的复盘</b>
      <span class="card-head__hint">{{ hint }}</span>
    </div>
    <div class="note">
      <span class="note__label">做得好的</span>
      <el-input v-model="notes.good" type="textarea" :rows="2" placeholder="写一两句" />
    </div>
    <div class="note">
      <span class="note__label">问题</span>
      <el-input v-model="notes.bad" type="textarea" :rows="2" placeholder="写一两句" />
    </div>
    <div class="note">
      <span class="note__label">下个月要做的</span>
      <el-input v-model="notes.next" type="textarea" :rows="3" placeholder="每行一件" />
    </div>
    <el-button type="primary" class="w-full" :loading="savingNotes" @click="saveNotes"
      >保存</el-button
    >
  </section>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { ReviewNoteApi } from '@/api/channel/reviewnote'

/**
 * 「你的复盘」笔记卡（从 reviewboard/index.vue 机械抽出，结构与类名原样搬）：
 * 三栏笔记（做得好的 / 问题 / 下个月要做的）读写后端 channel_review_note，周期键由父组件传入。
 */
defineOptions({ name: 'ReviewNoteCard' })

const props = defineProps<{
  isLiquid: boolean
  hint: string
  periodType: string
  periodKey: string
}>()
const message = useMessage()
const notes = reactive({ good: '', bad: '', next: '' })
const savingNotes = ref(false)

const load = async () => {
  try {
    const data = await ReviewNoteApi.get(props.periodType, props.periodKey)
    notes.good = data?.good ?? ''
    notes.bad = data?.bad ?? ''
    notes.next = data?.next ?? ''
  } catch {
    notes.good = ''
    notes.bad = ''
    notes.next = ''
  }
}
const saveNotes = async () => {
  savingNotes.value = true
  try {
    await ReviewNoteApi.save({ periodType: props.periodType, periodKey: props.periodKey, ...notes })
    message.success('已保存')
  } finally {
    savingNotes.value = false
  }
}
defineExpose({ load, saveNotes, notes })
</script>

<style scoped lang="scss">
.note {
  margin-bottom: 10px;

  &__label {
    display: block;
    margin-bottom: 4px;
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }

  &__tip {
    margin-top: 8px;
    font-size: 12px;
    line-height: 1.5;
    color: var(--el-text-color-secondary);
  }
}

html[data-ui-edition='liquid'] .card-head__hint,
html[data-ui-edition='liquid'] .muted-line,
html[data-ui-edition='liquid'] .line__side,
html[data-ui-edition='liquid'] .note__label,
html[data-ui-edition='liquid'] .note__tip,
html[data-ui-edition='liquid'] .what__key,
html[data-ui-edition='liquid'] .what__empty {
  color: var(--tx3);
}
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

  &__hint {
    font-size: 12px;
    color: var(--el-text-color-secondary);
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

html[data-ui-edition='liquid'] .card-head__hint {
  color: var(--tx3);
}

html[data-ui-edition='liquid'] .card.cd {
  padding: 14px 16px;
  background: transparent;
  border: 0;
  border-top: 0;
  border-radius: var(--r);
}
</style>
