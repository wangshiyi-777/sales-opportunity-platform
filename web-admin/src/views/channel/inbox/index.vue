<template>
  <ContentWrap>
    <div class="inbox-head ch-group-title">
      <span>待确认收件箱</span>
      <span class="ch-text-muted">历史遗留的待确认事项；新内容请直接在「记一笔 / 助手」里粘贴或拖文件</span>
      <el-button class="ml-auto" size="small" :loading="loading" @click="load">刷新</el-button>
    </div>

    <el-skeleton v-if="loading && !list.length" :rows="6" animated />
    <div v-else-if="!list.length" class="inbox-empty" style="margin-bottom: 8px">
      收件箱是空的。新的记录请点顶部<b>「记一笔 / 助手」</b>，直接粘贴聊天记录或拖入附件，助手会当场拆成可确认的卡片。
    </div>

    <div v-for="item in list" :key="item.id" class="inbox-item ch-panel">
      <div class="inbox-item__head">
        <span class="ch-tag">{{ sourceLabel(item.source_channel) }}</span>
        <span v-if="item.opportunity_name" class="inbox-item__opp">{{ item.opportunity_name }}</span>
        <span v-else class="ch-text-amber">未认领项目</span>
        <span v-if="item.ai_confidence != null" class="ch-text-muted ch-num">
          把握 {{ Math.round(item.ai_confidence) }}%
        </span>
        <span class="ch-text-muted ml-auto ch-num">{{ formatDateTime(item.create_time) }}</span>
      </div>

      <div v-if="item.raw_text" class="inbox-item__text">{{ item.raw_text }}</div>

      <div v-for="(card, index) in item.cards" :key="index" class="inbox-item__card">
        <el-checkbox v-model="card.checked" />
        <span class="ch-tag">{{ INBOX_KIND_LABELS[card.kind] ?? card.kind }}</span>
        <span class="inbox-item__card-title">{{ card.title }}</span>
        <span v-if="card.amount != null" class="ch-num">{{ formatMoneyExact(card.amount) }}</span>
      </div>

      <div class="inbox-item__foot">
        <OpportunitySelect
          v-model="picked[item.id]"
          :placeholder="item.opportunity_name ? '可改认领项目' : '选一个项目'"
          class="inbox-item__pick"
        />
        <el-button size="small" :loading="ignoringId === item.id" :disabled="!!ignoringId" @click="ignore(item)"
          >忽略</el-button
        >
        <el-button size="small" type="primary" :loading="savingId === item.id" @click="adopt(item)">
          确认入库
        </el-button>
      </div>
    </div>

    <!-- 处理过的收件：一忽略就消失，事后说不清是不是误点；这里按需展开，只列自己的 -->
    <div v-if="handled.length" class="inbox-handled">
      <el-button link size="small" @click="showHandled = !showHandled">
        {{ showHandled ? '收起' : '我最近处理过的（' + handled.length + '）' }}
      </el-button>
      <div v-if="showHandled" class="inbox-handled__list">
        <div v-for="item in handled" :key="'h-' + item.id" class="inbox-handled__row">
          <el-tag size="small" :type="item.status === 'adopted' ? 'success' : 'info'">
            {{ item.status === 'adopted' ? '已入库' : '已忽略' }}
          </el-tag>
          <span class="inbox-handled__text">{{ (item.raw_text || '').slice(0, 60) }}</span>
          <span class="ch-text-muted ch-num ml-auto">{{ formatDateTime(item.update_time) }}</span>
        </div>
      </div>
    </div>
  </ContentWrap>
</template>

<script setup lang="ts">
import { InboxApi, InboxItem, InboxCard, INBOX_KIND_LABELS } from '@/api/channel/inbox'
import OpportunitySelect from '../components/OpportunitySelect.vue'
import { formatDateTime, formatMoneyExact } from '../components/useChannelFormat'

/**
 * 待确认收件箱（二期 §2.1）。
 *
 * 视觉按《UI视觉升级与设计规范》：白底细边框、浅灰标签，只有「确认入库」一个实心蓝按钮。
 */
defineOptions({ name: 'ChannelInboxList' })

const message = useMessage()
const loading = ref(false)
const savingId = ref<number>()
const list = ref<InboxItem[]>([])
const picked = reactive<Record<number, number | undefined>>({})

const SOURCE_LABELS: Record<string, string> = {
  web: '网页',
  mobile: '手机',
  wecom: '企微',
  dingtalk: '钉钉',
  feishu: '飞书'
}
const sourceLabel = (source: string) => SOURCE_LABELS[source] ?? source

/** parsed_payload 是 JSON 字符串：只在加载时解析一次并挂到 item.cards 上，避免每次渲染都重建数组导致勾选失效 */
const cardsOf = (item: InboxItem & { cards?: InboxCard[] }): InboxCard[] => item.cards ?? []

const parseCards = (item: InboxItem): InboxCard[] => {
  const payload = item.parsed_payload
  if (!payload) return []
  let cards: InboxCard[]
  if (Array.isArray(payload)) {
    cards = payload
  } else {
    try {
      cards = JSON.parse(payload) as InboxCard[]
    } catch {
      return []
    }
  }
  // 深拷贝，避免改到原始 payload；默认全选
  return cards.map((card) => ({ ...card, checked: card.checked !== false }))
}

const handled = ref<InboxItem[]>([])
const showHandled = ref(false)
/** 处理过的记录：失败不影响主列表，静默留空 */
const loadHandled = async () => {
  try {
    handled.value = await InboxApi.handled(10)
  } catch {
    handled.value = []
  }
}

const load = async () => {
  loading.value = true
  try {
    await loadHandled()
    const items = await InboxApi.list('pending_confirm')
    // 卡片只在加载时解析一次，之后勾选直接改这份响应式数据
    list.value = items.map((item) => {
      const withCards = item as InboxItem & { cards?: InboxCard[] }
      withCards.cards = parseCards(item)
      picked[item.id] = item.matched_opportunity_id ?? undefined
      return withCards
    })
  } finally {
    loading.value = false
  }
}

const adopt = async (item: InboxItem) => {
  const opportunityId = picked[item.id] ?? undefined
  if (!opportunityId) {
    message.warning('请先选一个项目')
    return
  }
  const cards = cardsOf(item as InboxItem & { cards?: InboxCard[] }).filter((card) => card.checked)
  if (!cards.length) {
    message.warning('至少勾选一件')
    return
  }
  savingId.value = item.id
  try {
    const count = await InboxApi.adopt({ id: item.id, opportunityId, cards })
    message.success(`已入库 ${count} 件`)
    await load()
  } finally {
    savingId.value = undefined
  }
}

/** 正在忽略的那一条：连点两次会各发一次请求，第二条回来时列表已经刷新，会弹一个「不存在」的错 */
const ignoringId = ref<number | null>(null)
const ignore = async (item: InboxItem) => {
  if (ignoringId.value) return
  ignoringId.value = item.id
  try {
    await InboxApi.ignore(item.id)
    message.success('已忽略')
    await load()
  } finally {
    ignoringId.value = null
  }
}

onMounted(load)
</script>

<style scoped>
.inbox-handled {
  margin-top: 12px;
}

.inbox-handled__list {
  margin-top: 6px;
  border-top: 1px solid var(--el-border-color-lighter);
}

.inbox-handled__row {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 2px;
  font-size: 13px;
}

.inbox-handled__row + .inbox-handled__row {
  border-top: 1px solid var(--el-border-color-lighter);
}

.inbox-handled__text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--el-text-color-regular);
}

.inbox-head {
  margin-bottom: 12px;
}

.inbox-empty {
  padding: 40px 0;
  font-size: 13px;
  color: var(--ch-ink-3);
  text-align: center;
}

.inbox-item {
  margin-bottom: 10px;
}

.inbox-item__head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
  font-size: 13px;
}

.inbox-item__opp {
  color: var(--ch-ink);
}

.inbox-item__text {
  padding: 8px 10px;
  margin-bottom: 6px;
  font-size: 13px;
  line-height: 1.6;
  color: var(--ch-ink-2);
  white-space: pre-wrap;
  background: var(--ch-surface-subtle);
  border-radius: var(--ch-radius-btn);
}

.inbox-item__card {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 4px 0;
  font-size: 13px;
  border-bottom: 1px solid var(--ch-border-light);
}

.inbox-item__card-title {
  flex: 1;
  min-width: 0;
  color: var(--ch-ink);
}

.inbox-item__foot {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  padding-top: 8px;
}

.inbox-item__pick {
  width: 260px;
}
</style>
