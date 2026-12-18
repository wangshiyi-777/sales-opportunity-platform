<template>
  <div v-if="showStrip" class="digest-strip" role="group" aria-label="我的今日待办摘要">
    <span class="digest-strip__title">今天要盯</span>
    <button
      v-for="bucket in buckets"
      :key="bucket.key"
      type="button"
      class="digest-strip__item"
      :class="{ 'is-zero': !bucket.count }"
      :disabled="!bucket.count"
      @click="goKind(bucket)"
    >
      <span class="digest-strip__label">{{ bucket.label }}</span>
      <b class="digest-strip__count">{{ bucket.count }}</b>
      <span v-if="bucket.amountText" class="digest-strip__amount">{{ bucket.amountText }}</span>
    </button>
  </div>
</template>

<script setup lang="ts">
import { PushApi } from '@/api/channel/push'
import { checkPermi } from '@/utils/permission'
import { CHANNEL_DATA_CHANGED } from '../../components/agent/useAgentContext'
import { buildDigestBuckets, digestTotal, type DigestBucket } from './digestBuckets'

/**
 * 十期 Batch 1：工作台 / 待办页顶部的单行摘要条。
 *
 * 只在 liquid（新版）挂载，经典老版 DOM 里绝不渲染这条（由调用方 v-if="!isClassic" 控制）。
 * 只读 /channel/push/my-digest；无 channel:task:query 权限不发请求。金额走 formatWan，零 Emoji、零嵌套白卡。
 */
defineOptions({ name: 'MyDigestStrip' })

const router = useRouter()
const buckets = ref<DigestBucket[]>(buildDigestBuckets([]))
const loaded = ref(false)
const allowed = computed(() => checkPermi(['channel:task:query']))
const total = computed(() => digestTotal(buckets.value))
const showStrip = computed(() => allowed.value && loaded.value && total.value > 0)

const load = async () => {
  if (!allowed.value) return
  try {
    const digest = await PushApi.myDigest()
    buckets.value = buildDigestBuckets(digest?.groups)
    loaded.value = true
  } catch {
    loaded.value = false
  }
}

const goKind = (bucket: DigestBucket) => {
  if (!bucket.count) return
  router.push({ path: '/channel/todo', query: { kind: bucket.kind } })
}

const refresh = () => load()
onMounted(() => {
  load()
  window.addEventListener(CHANNEL_DATA_CHANGED, refresh)
})
onUnmounted(() => window.removeEventListener(CHANNEL_DATA_CHANGED, refresh))
</script>

<style scoped>
.digest-strip {
  display: flex;
  flex-wrap: wrap;
  gap: 0;
  align-items: center;
  margin-bottom: 10px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.digest-strip__title {
  flex: none;
  padding: 8px 12px 8px 0;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.digest-strip__item {
  display: inline-flex;
  gap: 6px;
  align-items: baseline;
  padding: 8px 14px;
  font: inherit;
  color: var(--el-text-color-primary);
  cursor: pointer;
  background: transparent;
  border: 0;
  border-left: 1px solid var(--el-border-color-lighter);
}

.digest-strip__item:hover:not(:disabled) {
  color: var(--el-color-primary);
}

.digest-strip__item.is-zero,
.digest-strip__item:disabled {
  color: var(--el-text-color-placeholder);
  cursor: default;
}

.digest-strip__label {
  font-size: 12px;
}

.digest-strip__count {
  font-size: 14px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.digest-strip__amount {
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  color: var(--el-color-danger);
}

.digest-strip__item.is-zero .digest-strip__amount {
  color: var(--el-text-color-placeholder);
}
</style>
