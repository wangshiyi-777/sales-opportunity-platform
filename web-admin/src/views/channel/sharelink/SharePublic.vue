<template>
  <div class="share-page">
    <div class="share-card" v-loading="loading">
      <template v-if="data">
        <div class="share-title">{{ data.opportunityName || '项目' }}</div>
        <div class="share-sub">{{ data.opportunityCode }}</div>
        <div class="share-row">
          <span>阶段</span><b>{{ STAGE[data.stage || ''] || data.stage || '—' }}</b>
        </div>
        <div class="share-row">
          <span>约定价</span><b>{{ formatMoneyExact(data.agreedPrice) }}</b>
        </div>
        <div v-if="data.expiresTime" class="share-row">
          <span>链接有效期至</span>
          <b :class="{ 'share-expiring': expiresSoon }">
            {{ formatDate(data.expiresTime, 'YYYY-MM-DD HH:mm') }}
            <span v-if="expiresSoon" class="share-tip">（即将到期）</span>
          </b>
        </div>
        <div v-if="data.viewCount" class="share-row">
          <span>被查看</span><b>{{ data.viewCount }} 次</b>
        </div>
        <div v-if="data.watermark" class="share-mark">{{ data.watermark }}</div>
      </template>
      <el-result v-else-if="error" icon="warning" title="链接不可用" :sub-title="error" />
    </div>
  </div>
</template>

<script setup lang="ts">
import { ShareLinkApi, ShareLinkView } from '@/api/channel/sharelink'
import { formatMoneyExact } from '../components/useChannelFormat'
import { formatDate } from '@/utils/formatTime'

/** 对外分享页：不需要登录，凭链接里的 token 查看生成时的商机摘要 */
defineOptions({ name: 'ChannelSharePublic' })

const STAGE: Record<string, string> = {
  new: '新建',
  discovery: '需求了解',
  proposal: '方案',
  quotation: '报价',
  negotiation: '谈判',
  won: '中标',
  lost: '未中标'
}

/** 48 小时内到期就提示一句，免得对方拿着快过期的链接再转发 */
const expiresSoon = computed(() => {
  const t = data.value?.expiresTime
  if (!t) return false
  return t - Date.now() <= 48 * 3600 * 1000
})

const route = useRoute()
const loading = ref(true)
const data = ref<ShareLinkView>()
const error = ref('')

onMounted(async () => {
  try {
    data.value = await ShareLinkApi.view(String(route.params.token || ''))
  } catch (e: any) {
    error.value = e?.message || '链接已过期、已撤销或不存在'
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.share-expiring {
  color: var(--el-color-warning);
}

.share-tip {
  font-weight: 400;
}

.share-page {
  display: flex;
  min-height: 100vh;
  padding: 24px 16px;
  justify-content: center;
  align-items: flex-start;
  background: var(--el-bg-color-page);
}

.share-card {
  position: relative;
  width: 100%;
  max-width: 420px;
  min-height: 160px;
  padding: 20px;
  border-radius: 10px;
  overflow: hidden;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-light);
}

.share-title {
  font-size: 18px;
  font-weight: 600;
}

.share-sub {
  margin: 4px 0 12px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.share-row {
  display: flex;
  justify-content: space-between;
  padding: 8px 0;
  font-size: 14px;
  border-top: 1px solid var(--el-border-color-lighter);
}

.share-row span {
  color: var(--el-text-color-secondary);
}

.share-mark {
  margin-top: 16px;
  font-size: 12px;
  text-align: right;
  color: var(--el-text-color-placeholder);
}
</style>
