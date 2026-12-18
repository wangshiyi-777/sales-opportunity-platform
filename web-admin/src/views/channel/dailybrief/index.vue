<template>
  <ContentWrap>
    <div class="mb-8px flex items-center justify-between">
      <span class="text-13px text-[var(--el-text-color-secondary)]"
        >每天 8:00 自动生成，汇总当天到期的应收、承诺与时效提醒。</span
      >
      <div class="flex items-center gap-8px">
        <el-button plain @click="copy(today?.content || '')">
          <Icon icon="ep:document-copy" class="mr-5px" /> 复制今天的简报
        </el-button>
        <!-- 只读视图作为「分享给别人看」的模式：不占菜单，从这里进（样稿 13） -->
        <el-button type="primary" plain @click="router.push({ name: 'ChannelReadonlyView' })">
          <Icon icon="ep:share" class="mr-5px" /> 分享只读链接
        </el-button>
      </div>
    </div>

    <el-card shadow="never" class="mb-12px">
      <template #header>
        <div class="flex items-center justify-between">
          <b>今日简报 · {{ today?.briefDate || '—' }}</b>
          <el-tag size="small" type="primary" effect="plain">一句话</el-tag>
        </div>
      </template>
      <div v-loading="loading" class="brief-content">{{ today?.content || todayEmptyText }}</div>
    </el-card>

    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table v-else v-loading="loading" :data="history" :stripe="true">
      <el-table-column label="日期" prop="briefDate" width="140" />
      <el-table-column label="简报" min-width="320" show-overflow-tooltip>
        <template #default="{ row }">{{ row.content }}</template>
      </el-table-column>
      <el-table-column label="操作" width="100" align="center" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="copy(row.content)">复制</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty description="还没有历史简报" :image-size="80" />
      </template>
    </el-table>
  </ContentWrap>
</template>

<script setup lang="ts">
import { DailyBrief, DailyBriefApi } from '@/api/channel/dailybrief'
import { copyPlainText } from '../components/useChannelFormat'

defineOptions({ name: 'ChannelDailyBrief' })

const message = useMessage()
const router = useRouter()
const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const today = ref<DailyBrief>()
const history = ref<DailyBrief[]>([])

const load = async () => {
  loading.value = true
  try {
    today.value = await DailyBriefApi.today()
    history.value = await DailyBriefApi.list(30)
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

/**
 * 今天还没生成时别说「暂无简报」：8 点才自动生成，早上 7 点看就成了「没有」，
 * 而且周末 / 节假日可能压根没有简报。说清楚是「还没到时间」还是「今天没有」。
 */
const todayEmptyText = computed(() => {
  const hour = new Date().getHours()
  const weekend = [0, 6].includes(new Date().getDay())
  if (weekend) return '周末不自动生成简报；工作日 8:00 会有当日汇总。'
  if (hour < 8) return '今天的简报 8:00 自动生成，还没到时间。'
  return '今天还没有简报（可能到点任务未执行），可稍后再刷新。'
})

const copy = async (content: string) => {
  if (!content) return
  const ok = await copyPlainText(content)
  if (ok) message.success('已复制')
  else message.warning('复制失败，请手动选择文本')
}

onMounted(load)
</script>

<style scoped>
.brief-content {
  font-size: 14px;
  line-height: 1.8;
  white-space: pre-wrap;
}
</style>
