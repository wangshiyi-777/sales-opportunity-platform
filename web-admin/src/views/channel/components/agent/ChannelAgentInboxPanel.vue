<template>
  <div class="ai-inbox">
    <!-- 四期：没有助手权限的现场实施 / 研发全靠这块投递，必须在抽屉里就能打字、传文件 -->
    <div v-if="canCreate" class="ai-inbox__compose">
      <el-input
        v-model="text"
        type="textarea"
        :rows="3"
        resize="none"
        placeholder="粘贴微信聊天记录，或写一句现场情况（如：客户要求明天下午到场调试）"
        @paste="onPaste"
        @dragover.prevent="dragging = true"
        @dragleave.prevent="dragging = false"
        @drop.prevent="onDrop"
        :class="{ 'is-dragging': dragging }"
      />
      <div class="ai-inbox__compose-bar">
        <el-upload
          :limit="5"
          :show-file-list="false"
          :http-request="uploadFile"
          accept="image/*,.pdf,.txt,.md,.csv,.doc,.docx,.xls,.xlsx"
        >
          <el-button size="small" plain>
            <Icon icon="ep:paperclip" class="mr-4px" />附件
          </el-button>
        </el-upload>
        <span v-if="fileNames.length" class="ai-inbox__files">{{ fileNames.join('、') }}</span>
        <span class="ai-inbox__hint">{{ text.length ? `${text.length} 字` : '' }}</span>
        <el-button
          type="primary"
          size="small"
          :loading="submitting"
          :disabled="!text.trim() && !fileIds"
          @click="submit"
        >
          拆成卡片
        </el-button>
      </div>
    </div>

    <div v-if="!items.length && !loading" class="ai-inbox__empty">
      没有待确认的收件。粘贴一段聊天记录，或拖入图片 / Word / Excel / txt，AI 会拆成卡片放这里。
    </div>

    <div v-for="item in items" :key="item.id" class="ai-inbox__item">
      <div class="ai-inbox__meta">
        <span v-if="item.opportunity_name" class="ai-inbox__opp">{{ item.opportunity_name }}</span>
        <span v-else class="ai-inbox__unclaimed">未认领项目</span>
        <span class="ai-inbox__time">{{ formatDateTime(item.create_time) }}</span>
      </div>

      <div v-if="item.raw_text" class="ai-inbox__text">{{ item.raw_text }}</div>

      <div v-for="(card, index) in item.cards" :key="index" class="ai-inbox__card">
        <el-checkbox v-model="card.checked" />
        <span class="ai-inbox__kind">{{ INBOX_KIND_LABELS[card.kind] ?? card.kind }}</span>
        <span class="ai-inbox__title">{{ card.title }}</span>
        <span v-if="card.amount != null" class="ai-inbox__amount">{{ formatAmount(card.amount, '') }}</span>
      </div>

      <div class="ai-inbox__foot">
        <OpportunitySelect
          v-model="picked[item.id]"
          :placeholder="item.opportunity_name ? '可改认领项目' : '选一个项目'"
          class="ai-inbox__pick"
        />
        <!-- 四期（W-10）：按钮跟后端权限对齐，没权限就不显示，避免点了才 403 -->
        <el-button v-if="canIgnore" link size="small" @click="ignore(item)">忽略</el-button>
        <el-button
          v-if="canAdopt"
          size="small"
          type="primary"
          :loading="savingId === item.id"
          @click="adopt(item)"
        >
          确认入库
        </el-button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { InboxApi, InboxItem, INBOX_KIND_LABELS } from '@/api/channel/inbox'
import OpportunitySelect from '../OpportunitySelect.vue'
import { formatAmount, formatDateTime } from '../useChannelFormat'
import { uploadChannelFile, serializeFileIds, parseFileIds } from '../useChannelFiles'
import { checkPermi } from '@/utils/permission'

/**
 * 四期：抽屉内的「待确认收件」。
 *
 * 收件菜单从侧栏撤掉、右下悬浮球也删了，这里是 PC 端唯一的入口（顶栏「记一笔」抽屉里）。
 * 和独立页面 index.vue 用同一组接口，视觉按方案 A 收敛到抽屉宽度内。
 */
defineOptions({ name: 'ChannelAgentInboxPanel' })

const emit = defineEmits<{ changed: [] }>()

const message = useMessage()
/** 有投递权才显示输入区（只看不记的人不该看到「拆成卡片」） */
const canCreate = computed(() => checkPermi(['channel:inbox:create']))
/** 四期（W-10）：与后端 /channel/inbox/adopt、/channel/inbox/ignore 的权限码一致 */
const canAdopt = computed(() => checkPermi(['channel:inbox:adopt']))
const canIgnore = computed(() => checkPermi(['channel:inbox:ignore']))
const loading = ref(false)
const text = ref('')
const fileIds = ref('')
const fileNames = ref<string[]>([])
const dragging = ref(false)
const submitting = ref(false)
const items = ref<InboxItem[]>([])
const picked = reactive<Record<number, number | undefined>>({})
const savingId = ref<number>()

const normalize = (item: InboxItem): InboxItem => {
  let cards = item.parsed_payload
  if (typeof cards === 'string') {
    try {
      cards = JSON.parse(cards)
    } catch {
      cards = []
    }
  }
  return {
    ...item,
    cards: (Array.isArray(cards) ? cards : []).map((card) => ({ ...card, checked: true }))
  }
}

/**
 * 上传附件到平台文件存储，只记编号；真正的「转文字 → 拆卡」由后端 submit 完成。
 */
const uploadFile = async (options: any) => {
  const file: File = options.file
  try {
    const item = await uploadChannelFile(file)
    if (!item) {
      message.warning(`「${file.name}」上传失败`)
      return
    }
    const ids = [...parseFileIds(fileIds.value), item.id].slice(0, 5)
    fileIds.value = serializeFileIds(ids)
    fileNames.value = [...fileNames.value, file.name].slice(0, 5)
  } catch {
    message.warning(`「${file.name}」上传失败`)
  }
}

const onPaste = (event: ClipboardEvent) => {
  const files = Array.from(event.clipboardData?.items ?? [])
    .filter((item) => item.type.startsWith('image/'))
    .map((item) => item.getAsFile())
    .filter((file): file is File => !!file)
  files.forEach((file) => uploadFile({ file }))
}

const onDrop = async (event: DragEvent) => {
  dragging.value = false
  const files = Array.from(event.dataTransfer?.files ?? []).slice(0, 5)
  for (const file of files) {
    await uploadFile({ file })
  }
}

/**
 * 投递：粘贴的文字 + 附件一起交给后端，AI 拆出卡片后直接出现在下面的待确认列表里。
 */
const submit = async () => {
  if (!text.value.trim() && !fileIds.value) return
  submitting.value = true
  try {
    const result = await InboxApi.submit({
      rawText: text.value.trim() || undefined,
      fileIds: fileIds.value || undefined,
      sourceChannel: 'web'
    })
    const count = result?.cards?.length ?? 0
    if (result?.degraded && count <= 1) {
      message.warning('没认出具体事项，已按原文收下，可以勾选后手工确认')
    } else {
      message.success(`拆出 ${count} 件事，请在下面核对后确认入库`)
    }
    text.value = ''
    fileIds.value = ''
    fileNames.value = []
    await load()
    emit('changed')
  } finally {
    submitting.value = false
  }
}

const load = async () => {
  loading.value = true
  try {
    const list = await InboxApi.list('pending_confirm')
    items.value = (list ?? []).map(normalize)
    for (const item of items.value) {
      picked[item.id] = item.matched_opportunity_id ?? undefined
    }
  } catch {
    items.value = []
  } finally {
    loading.value = false
  }
}

const adopt = async (item: InboxItem) => {
  const opportunityId = picked[item.id]
  if (!opportunityId) {
    message.warning('请先选一个项目')
    return
  }
  const cards = (item.cards ?? []).filter((card) => card.checked)
  if (!cards.length) {
    message.warning('至少勾选一件事')
    return
  }
  savingId.value = item.id
  try {
    const count = await InboxApi.adopt({ id: item.id, opportunityId, cards })
    message.success(`已入库 ${count} 件`)
    await load()
    emit('changed')
  } finally {
    savingId.value = undefined
  }
}

const ignore = async (item: InboxItem) => {
  await InboxApi.ignore(item.id)
  message.success('已忽略')
  await load()
  emit('changed')
}

const pendingCount = computed(() => items.value.length)

onMounted(load)
defineExpose({ load, pendingCount })
</script>

<style scoped>
.ai-inbox {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 10px;
  min-height: 0;
  overflow-y: auto;
  padding: 12px 2px;
}

.ai-inbox__compose {
  flex: none;
  padding: 0 2px 12px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.ai-inbox__compose :deep(.el-textarea__inner) {
  font-size: 13px;
}

.ai-inbox__compose-bar {
  display: flex;
  gap: 8px;
  align-items: center;
  margin-top: 8px;
}

.ai-inbox__files {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ai-inbox__hint {
  margin-left: auto;
  font-size: 12px;
  color: var(--el-text-color-placeholder);
  font-variant-numeric: tabular-nums;
}

.ai-inbox__compose.is-dragging :deep(.el-textarea__inner) {
  border-color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
}

.ai-inbox__empty {
  padding: 20px 4px;
  font-size: 13px;
  line-height: 1.7;
  color: var(--el-text-color-secondary);
}

.ai-inbox__item {
  padding: 10px 12px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
}

.ai-inbox__meta {
  display: flex;
  gap: 8px;
  align-items: center;
  font-size: 12px;
}

.ai-inbox__opp {
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.ai-inbox__unclaimed {
  font-weight: 600;
  color: var(--el-color-warning-dark-2);
}

.ai-inbox__time {
  margin-left: auto;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}

.ai-inbox__text {
  margin-top: 6px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--el-text-color-regular);
  white-space: pre-wrap;
}

.ai-inbox__card {
  display: flex;
  gap: 8px;
  align-items: center;
  margin-top: 6px;
  font-size: 13px;
}

.ai-inbox__kind {
  flex: none;
  padding: 0 6px;
  font-size: 11px;
  line-height: 18px;
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  border-radius: 4px;
}

.ai-inbox__title {
  flex: 1;
  min-width: 0;
}

.ai-inbox__amount {
  color: var(--el-text-color-primary);
  font-variant-numeric: tabular-nums;
}

.ai-inbox__foot {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  margin-top: 10px;
  padding-top: 10px;
  border-top: 1px solid var(--el-border-color-lighter);
}

.ai-inbox__pick {
  flex: 1;
  min-width: 140px;
}
</style>
