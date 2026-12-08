<template>
  <!--
    E-73：工作台空状态向导。
    真的一件待办都没有的时候，这里不是一句「安心推进」就完事，而是给三条最像「今天该干的事」的入口：
    记一条跟进 / 从没成交的渠道捞一单 / 看一眼这周为什么没签下来。每条都按能力显隐。
  -->
  <div v-if="entries.length" class="starter">
    <div class="starter__head">今天可以从这里开始</div>
    <div class="starter__grid">
      <button v-for="entry in entries" :key="entry.key" type="button" class="starter__item" @click="entry.run()">
        <span class="starter__title">{{ entry.title }}</span>
        <span class="starter__desc">{{ entry.desc }}</span>
      </button>
    </div>
  </div>
  <div v-else class="starter starter--plain">没有要处理的事，安心推进。</div>
</template>

<script setup lang="ts">
defineOptions({ name: 'DashEmptyStarter' })

const props = defineProps<{
  /** 有商机查看权：可以去商机列表 */
  canOpportunity: boolean
  /** 能记跟进：直接打开最近的商机记一条 */
  canFollowUp: boolean
  /** 能看复盘：去本周复盘 */
  canReview: boolean
  /** 最近有在跟的商机（第一条用来「记一条跟进」） */
  latestOpportunityId?: number | null
}>()

const emit = defineEmits<{
  (e: 'follow-up', id: number): void
  (e: 'go', route: string): void
}>()

const entries = computed(() => {
  const list: { key: string; title: string; desc: string; run: () => void }[] = []
  if (props.canFollowUp && props.latestOpportunityId) {
    list.push({
      key: 'follow',
      title: '记一条跟进',
      desc: '刚打过电话、发过方案，顺手记一句',
      run: () => emit('follow-up', props.latestOpportunityId as number)
    })
  }
  if (props.canOpportunity) {
    list.push({
      key: 'hunt',
      title: '找一单新的',
      desc: '拖了很久没动静的渠道，今天主动问一句',
      run: () => emit('go', '/channel/opportunity?stage=negotiating')
    })
  }
  if (props.canReview) {
    list.push({
      key: 'review',
      title: '看这周为什么没签下来',
      desc: '本周复盘里能看到卡在哪一步',
      run: () => emit('go', '/channel/review-board')
    })
  }
  return list.slice(0, 3)
})
</script>

<style scoped lang="scss">
.starter {
  padding: 4px 0;
}

.starter__head {
  margin-bottom: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.starter__grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  gap: 8px;
}

.starter__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 10px 12px;
  text-align: left;
  background: var(--el-fill-color-blank);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  cursor: pointer;

  &:hover {
    border-color: var(--el-color-primary-light-5);

    .starter__title {
      color: var(--el-color-primary);
    }
  }
}

.starter__title {
  font-size: 13px;
  color: var(--el-text-color-primary);
}

.starter__desc {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.starter--plain {
  font-size: 13px;
  color: var(--el-text-color-placeholder);
}
</style>
