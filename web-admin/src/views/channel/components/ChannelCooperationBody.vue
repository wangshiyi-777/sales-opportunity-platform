<template>
  <!--
    选渠道 / 看渠道时的一行客观事实：
    「合作 N 单 · 赢单后平均 X 天补签合同 · 开票后平均 Y 天回款（· 谁累计还欠 Z）」
    只给算得出来的事实；样本太少就说样本太少，不把两单的平均当结论。
  -->
  <div v-if="channelId" class="coop-body" :class="{ 'is-loading': loading }">
    <span v-if="loading" class="coop-body__muted">查合作记录…</span>
    <span
      v-else-if="!body || (!body.dealCount && body.currentDebt == null)"
      class="coop-body__muted"
    >
      这家渠道还没有已签的本方合同，先按新渠道对待
    </span>
    <template v-else-if="body">
      <!-- 主语写清楚：这是这家渠道过往所有单子的统计，不是本单状态；放在项目详情里曾被看成「本单还没签合同」 -->
      <span class="coop-body__item">{{ channelLabel }}过往合作 {{ body.dealCount ?? 0 }} 单</span>
      <span class="coop-body__sep">·</span>
      <span class="coop-body__item" :class="{ 'is-warn': slowSign }">
        赢单后<template v-if="body.avgSignDelayDays != null"
          >平均 {{ body.avgSignDelayDays }} 天补签合同</template
        >
        <template v-else>{{
          (body.signSampleCount ?? 0) > 0 ? '补签样本太少' : '还没有补签记录'
        }}</template>
      </span>
      <span class="coop-body__sep">·</span>
      <span class="coop-body__item" :class="{ 'is-warn': slowCollect }">
        开票后<template v-if="body.avgCollectDays != null"
          >平均 {{ body.avgCollectDays }} 天回款</template
        >
        <template v-else>{{
          (body.collectSampleCount ?? 0) > 0 ? '回款样本太少' : '还没有回款记录'
        }}</template>
      </span>
      <!-- 只有有欠款权限的账号后端才会返回这个字段；没有就整段不渲染 -->
      <template v-if="body.currentDebt != null">
        <span class="coop-body__sep">·</span>
        <!-- F-30：加上主语，说清楚这是「这家渠道」累计欠我们的，不是本单的还欠 -->
        <span
          class="coop-body__item"
          :class="{ 'is-warn': Number(body.currentDebt) > 0 }"
          :title="`${channelLabel}累计还欠我们这么多（含所有项目），不是本项目的还欠`"
        >
          {{ channelLabel }}累计还欠我们 {{ formatWan(body.currentDebt) }}
        </span>
      </template>
    </template>
  </div>
</template>

<script setup lang="ts">
import { PartyProfileApi, PartyCooperationBody } from '@/api/channel/partyprofile'
import { formatWan } from '../components/useChannelFormat'

defineOptions({ name: 'ChannelCooperationBody' })

const props = defineProps<{
  channelId?: number | null
  /** 详情页顶栏里用；选渠道时就在下拉框下面 */
  compact?: boolean
}>()

const body = ref<PartyCooperationBody | null>(null)
const loading = ref(false)
let seq = 0

const load = async (id?: number | null) => {
  body.value = null
  if (!id) return
  const requestSeq = ++seq
  loading.value = true
  try {
    const data = await PartyProfileApi.cooperationBody(id)
    if (requestSeq === seq) body.value = data
  } catch {
    if (requestSeq === seq) body.value = null
  } finally {
    if (requestSeq === seq) loading.value = false
  }
}

watch(
  () => props.channelId,
  (id) => load(id),
  { immediate: true }
)

/** 渠道称呼：优先「名称」，取不到退回「这家渠道」，避免出现「累计还欠」没主语的句子 */
const channelLabel = computed(() => {
  const name = (body.value?.channelName ?? '').trim()
  return name || '这家渠道'
})

/** 补签超过 14 天才算「拖」，回款超过 45 天（平均账期 30 + 半月）才提示 */
const slowSign = computed(() => Number(body.value?.avgSignDelayDays ?? 0) > 14)
const slowCollect = computed(() => Number(body.value?.avgCollectDays ?? 0) > 45)

defineExpose({ reload: () => load(props.channelId) })
</script>

<style scoped lang="scss">
.coop-body {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 4px;
  font-size: 12px;
  line-height: 1.7;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}

.coop-body__item.is-warn {
  color: var(--el-color-warning-dark-2);
}

.coop-body__item.is-danger {
  color: var(--el-color-danger);
}

.coop-body__sep {
  color: var(--el-text-color-placeholder);
}

.coop-body__muted {
  color: var(--el-text-color-placeholder);
}
</style>
