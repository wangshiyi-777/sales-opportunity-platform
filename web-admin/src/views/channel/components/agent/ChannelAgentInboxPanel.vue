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
      <div v-if="canCreate && !isClassic" class="ai-inbox__quick">
        <InboxTokenPopover />
      </div>
    </div>

    <!-- E-19：已认领项目的一键全部入库（没认领的留在原位，点选项目后再入库） -->
    <div v-if="items.length && canAdopt" class="ai-inbox__bulk">
      <span class="ai-inbox__bulk-text">
        已认领 {{ claimableCount }} 件<span v-if="claimableCount < items.length">
          · 另有 {{ items.length - claimableCount }} 件还没选项目</span
        >
      </span>
      <el-button
        v-if="claimableCount"
        size="small"
        type="primary"
        :loading="adoptAllLoading"
        @click="adoptAll"
      >
        一键全部确认入库
      </el-button>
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

      <!--
        E-19：卡片原位改字改类型改金额。点标题 / 类型 / 金额就地变成输入，
        回车或失焦即保存到这张卡（只用改，不额外打接口；确认入库时才落库）。
      -->
      <div v-for="(card, index) in item.cards" :key="index" class="ai-inbox__card">
        <el-checkbox v-model="card.checked" :disabled="cardLocked(item, card)" />
        <el-select
          v-model="card.kind"
          size="small"
          class="ai-inbox__kind-pick"
          :disabled="cardLocked(item, card)"
          @change="onKindChange(item, card)"
        >
          <el-option
            v-for="(label, kind) in INBOX_KIND_LABELS"
            :key="kind"
            :label="label"
            :value="kind"
          />
        </el-select>
        <!-- 建成新项目：项目名只在下面的「新项目名」输入框里出现一次，这里不再重复 -->
        <input
          v-if="card.kind !== 'new_opportunity' && editingCard === `${item.id}:${index}:title`"
          :ref="(el) => setEditRef(el, `${item.id}:${index}:title`)"
          v-model="card.title"
          class="ai-inbox__edit"
          @keydown.enter.prevent="editingCard = ''"
          @blur="editingCard = ''"
        />
        <span
          v-else-if="card.kind !== 'new_opportunity'"
          class="ai-inbox__title"
          :title="'点一下直接改'"
          @click="startEdit(`${item.id}:${index}:title`)"
          >{{ card.title || '（点一下补标题）' }}</span
        >
        <input
          v-if="editingCard === `${item.id}:${index}:amount`"
          :ref="(el) => setEditRef(el, `${item.id}:${index}:amount`)"
          :value="card.amount ?? ''"
          class="ai-inbox__edit is-num"
          inputmode="decimal"
          @keydown.enter.prevent="commitAmount(card, $event)"
          @blur="commitAmount(card, $event)"
        />
        <span v-else-if="amountLocked(item, card)" class="ai-inbox__amount is-locked">—</span>
        <span
          v-else
          class="ai-inbox__amount"
          :class="{ 'is-empty': card.amount == null }"
          @click="card.amount == null || canFinance(item) ? startEdit(`${item.id}:${index}:amount`) : undefined"
          >{{ card.amount == null ? '填金额' : formatWan(card.amount) }}</span
        >
        <InboxCardExtraFields
          v-if="card.kind === 'new_opportunity' || card.kind === 'debt_promise'"
          :card="card"
          :can-adopt-finance="canFinance(item)"
        />
      </div>

      <div class="ai-inbox__foot">
        <OpportunitySelect
          v-model="picked[item.id]"
          :placeholder="item.opportunity_name ? '可改认领项目' : '选一个项目'"
          :fallback-label="item.opportunity_name || undefined"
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
import type { ComponentPublicInstance } from 'vue'
import { InboxApi, InboxItem, INBOX_KIND_LABELS } from '@/api/channel/inbox'
import OpportunitySelect from '../OpportunitySelect.vue'
import { formatDateTime, formatWan } from '../useChannelFormat'
import { uploadChannelFile, serializeFileIds, parseFileIds } from '../useChannelFiles'
import { checkPermi } from '@/utils/permission'
import { useUiEdition } from '@/hooks/web/useUiEdition'
import InboxCardExtraFields from './InboxCardExtraFields.vue'
import InboxTokenPopover from './InboxTokenPopover.vue'
import { normalizeInboxItem, useInboxCardLock } from './useInboxCardLock'

/**
 * 四期：抽屉内的「待确认收件」。
 *
 * 收件菜单从侧栏撤掉、右下悬浮球也删了，这里是 PC 端唯一的入口（顶栏「记一笔」抽屉里）。
 * 和独立页面 index.vue 用同一组接口，视觉按方案 A 收敛到抽屉宽度内。
 */
defineOptions({ name: 'ChannelAgentInboxPanel' })

const emit = defineEmits<{ changed: [] }>()

const message = useMessage()
/** 经典老版严禁渲染快捷指令入口（零污染） */
const { isClassic } = useUiEdition()
/** 有投递权才显示输入区（只看不记的人不该看到「拆成卡片」） */
const canCreate = computed(() => checkPermi(['channel:inbox:create']))
/** 四期（W-10）：与后端 /channel/inbox/adopt、/channel/inbox/ignore 的权限码一致 */
const canAdopt = computed(() => checkPermi(['channel:inbox:adopt']))
const canIgnore = computed(() => checkPermi(['channel:inbox:ignore']))
/**
 * 行级财务许可：后端按「本人与本单关系」算好 canAdoptFinance。
 * 没有该字段（老接口）时退回全局财务权限，避免误锁。
 */
const canFinance = (item: InboxItem): boolean =>
  item.canAdoptFinance === undefined ? checkPermi(['channel:finance:secret']) : item.canAdoptFinance
const { cardLocked, amountLocked, onKindChange } = useInboxCardLock(canFinance, message)
const loading = ref(false)
const text = ref('')
const fileIds = ref('')
const fileNames = ref<string[]>([])
const dragging = ref(false)
const submitting = ref(false)
const items = ref<InboxItem[]>([])
const picked = reactive<Record<number, number | undefined>>({})
const savingId = ref<number>()
const adoptAllLoading = ref(false)

/** 正在原位编辑的格子：`${itemId}:${index}:${field}` */
const editingCard = ref('')
const editRefs = new Map<string, HTMLInputElement>()
const setEditRef = (el: Element | ComponentPublicInstance | null, key: string) => {
  if (el instanceof HTMLInputElement) editRefs.set(key, el)
}
const startEdit = (key: string) => {
  editingCard.value = key
  nextTick(() => editRefs.get(key)?.focus())
}

/** 改金额：允许「1.2万」这种写法，落成元；清空表示没有金额 */
const commitAmount = (card: { amount?: number | null }, event: Event) => {
  const raw = (event.target as HTMLInputElement).value.trim()
  const match = /^(\d+(?:\.\d+)?)\s*(万|w|W)?$/.exec(raw)
  card.amount = match ? Math.round(Number(match[1]) * (match[2] ? 10000 : 1) * 100) / 100 : null
  editingCard.value = ''
}

/** 已认领项目（能一键入库）的件数 */
const claimableCount = computed(
  () =>
    items.value.filter((item) => Number(picked[item.id] ?? item.matched_opportunity_id) > 0).length
)

/**
 * 一键全部入库：按件顺序逐条采纳，每件的勾选卡片各自落库；
 * 单件失败不影响其它件，最后统一报「成功几件、失败几件」。
 */
const adoptAll = async () => {
  if (adoptAllLoading.value) return
  adoptAllLoading.value = true
  let done = 0
  let failed = 0
  try {
    for (const item of items.value) {
      const opportunityId = Number(picked[item.id] ?? item.matched_opportunity_id)
      if (!opportunityId) continue
      const cards = (item.cards ?? []).filter((card) => card.checked)
      if (!cards.length) continue
      try {
        await InboxApi.adopt({ id: item.id, opportunityId, cards })
        done += 1
      } catch {
        failed += 1
      }
    }
    if (done) message.success(`已入库 ${done} 件${failed ? `，${failed} 件没成功` : ''}`)
    else if (failed) message.error(`${failed} 件都没入库，检查一下项目与权限`)
    await load()
    emit('changed')
  } finally {
    adoptAllLoading.value = false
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
    items.value = (list ?? []).map((item) => normalizeInboxItem(item, cardLocked))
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

/* E-19：批量入库条 + 卡片原位改 */
.ai-inbox__bulk {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 6px 2px 10px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.ai-inbox__bulk-text {
  flex: 1;
  min-width: 0;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.ai-inbox__kind-pick {
  width: 114px;
  flex: none;
}

.ai-inbox__edit {
  flex: 1;
  min-width: 0;
  height: 24px;
  padding: 0 6px;
  font-size: 13px;
  color: var(--el-text-color-primary);
  border: 1px solid var(--el-color-primary);
  border-radius: 4px;
  outline: none;

  &.is-num {
    flex: none;
    width: 96px;
    text-align: right;
    font-variant-numeric: tabular-nums;
  }
}

.ai-inbox__quick {
  display: flex;
  justify-content: flex-end;
  margin-top: 6px;
}

.ai-inbox__amount.is-empty {
  color: var(--el-text-color-placeholder);
  border-bottom: 1px dashed var(--el-border-color);
  cursor: text;
}

/* 新版深色下占位字要能看清：只作用于新版（含歷史 apple 别名），经典老版零污染 */
:global(html:is([data-ui-edition='apple'], [data-ui-edition='liquid']).dark)
  .ai-inbox__amount.is-empty {
  color: var(--el-text-color-secondary);
}

/* 金额已被后端抹空的财务卡片：只显示一个占位破折号，点不开也不再冒出「填金额」 */
.ai-inbox__amount.is-locked {
  color: var(--el-text-color-placeholder);
  cursor: default;
  &:hover {
    color: var(--el-text-color-placeholder);
  }
}

.ai-inbox__title {
  cursor: text;
  border-bottom: 1px dashed transparent;

  &:hover {
    border-bottom-color: var(--el-border-color);
  }
}

.ai-inbox__amount {
  cursor: text;

  &:hover {
    color: var(--el-color-primary);
  }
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
  flex-wrap: wrap;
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
