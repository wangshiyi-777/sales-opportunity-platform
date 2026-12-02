<template>
  <el-drawer v-model="visible" title="导入确认" size="100%" :close-on-click-modal="false">
    <div v-loading="loading" class="draft">
      <!-- 解析中 -->
      <div v-if="draft?.status === 'parsing'" class="draft__parsing">
        <el-progress :percentage="percent" :stroke-width="12" />
        <p
          >AI 正在逐行理解：已完成 {{ draft.done_rows ?? 0 }}/{{
            draft.total_rows ?? 0
          }}
          行，预计还需 {{ eta }} 分钟</p
        >
      </div>

      <template v-else>
        <!-- 顶部汇总 -->
        <div class="draft__head">
          <span
            >共 {{ rows.length }} 行：待确认 {{ count('pending') }}、已接受
            {{ count('accepted') + count('edited') }}、跳过 {{ count('skipped') }}、有标记
            {{ flaggedCount }}</span
          >
          <el-radio-group v-model="filter" size="small" @change="loadRows">
            <el-radio-button value="">全部</el-radio-button>
            <el-radio-button value="flagged">有标记</el-radio-button>
            <el-radio-button value="pending">待确认</el-radio-button>
            <el-radio-button value="skipped">跳过</el-radio-button>
          </el-radio-group>
          <el-button size="small" @click="acceptClean">接受所有没有标记的行</el-button>
          <el-button size="small" type="primary" :disabled="!!blockers.length" @click="submit"
            >提交</el-button
          >
        </div>
        <el-alert
          v-if="blockers.length"
          :title="blockers.join('；')"
          type="warning"
          :closable="false"
          show-icon
          class="mb-12px"
        />

        <!-- 行卡片 -->
        <div v-for="row in rows" :key="row.id" class="draft-row">
          <div class="draft-row__head" @click="toggle(row)">
            <el-tag size="small" :type="statusTag(row.status)">{{
              statusLabel(row.status)
            }}</el-tag>
            <span class="draft-row__name">{{
              row.final_json?.project || row.final_json?.customer || '（空行）'
            }}</span>
            <span class="draft-row__meta"
              >{{ (row.final_json?.channels || []).join('/') }} ·
              {{ stageLabel(row.final_json?.stage) }}</span
            >
            <span class="draft-row__meta">
              约定 {{ wan(row.final_json?.agreedPrice) }} / 合同
              {{ wan(row.final_json?.contractAmount) }} / 开票 {{ wan(row.final_json?.invoiced) }} /
              已收 {{ wan(row.final_json?.received) }}
            </span>
            <el-tag v-if="row.flags_json?.length" size="small" type="warning"
              >{{ row.flags_json.length }} 个标记</el-tag
            >
            <span class="draft-row__source">{{ sourceLabel(row.source) }}</span>
          </div>

          <div v-if="expanded[row.id]" class="draft-row__body">
            <el-alert
              v-for="(flag, index) in row.flags_json || []"
              :key="index"
              :title="`${flag.field}：${flag.message}`"
              :type="flag.level === 'error' ? 'error' : 'warning'"
              :closable="false"
              show-icon
              class="mb-6px"
            />
            <el-alert
              type="info"
              :closable="false"
              show-icon
              class="mb-6px"
              title="客户 / 项目名 / 归属只读：系统靠这三项认出已有项目，改名请到商机里改，或用别名合并"
            />
            <el-form label-width="110px" class="draft-row__form">
              <el-form-item label="客户">
                <el-input :model-value="row.final_json!.customer" disabled />
              </el-form-item>
              <el-form-item label="项目名">
                <el-input :model-value="row.final_json!.project" disabled />
              </el-form-item>
              <el-form-item label="归属">
                <el-input :model-value="row.final_json!.channelText" disabled />
              </el-form-item>
              <el-form-item label="阶段">
                <el-select v-model="row.final_json!.stage" @change="save(row, 'stage')">
                  <el-option
                    v-for="item in STAGES"
                    :key="item.value"
                    :label="item.label"
                    :value="item.value"
                  />
                </el-select>
              </el-form-item>
              <el-form-item label="公司签约">
                <el-switch
                  v-model="row.final_json!.companySigned"
                  @change="save(row, 'companySigned')"
                />
              </el-form-item>
              <el-form-item label="结算方式">
                <el-select
                  v-model="row.final_json!.settlementMethod"
                  clearable
                  @change="save(row, 'settlementMethod')"
                >
                  <el-option label="招投标" value="bidding" />
                  <el-option label="云公司" value="cloud" />
                  <el-option label="甄选" value="selection" />
                </el-select>
              </el-form-item>
              <el-form-item
                v-for="item in AMOUNT_FIELDS"
                :key="item.field"
                :label="item.label"
              >
                <el-input-number
                  v-model="row.final_json![item.field]"
                  :controls="false"
                  @change="save(row, item.field)"
                />
              </el-form-item>
            </el-form>
            <el-table :data="compare(row)" size="small" class="draft-row__compare">
              <el-table-column prop="label" label="字段" width="120" />
              <el-table-column prop="raw" label="原表" />
              <el-table-column prop="rule" label="规则" />
              <el-table-column prop="ai" label="AI" />
              <el-table-column prop="final" label="最终值" />
            </el-table>
            <div class="draft-row__sub">时间线（{{ row.final_json?.timeline?.length || 0 }}）</div>
            <div
              v-for="(item, index) in row.final_json?.timeline || []"
              :key="index"
              class="draft-row__line"
            >
              <el-tag size="small" effect="plain">{{ item.kind }}</el-tag>
              <span>{{ item.date || item.dateText || '无日期' }}</span>
              <span>{{ item.text }}</span>
            </div>
            <div class="draft-row__sub">线索（{{ row.final_json?.clues?.length || 0 }}）</div>
            <div
              v-for="(item, index) in row.final_json?.clues || []"
              :key="index"
              class="draft-row__line"
            >
              <el-tag size="small" type="warning" effect="plain">{{ item.type }}</el-tag>
              <span>{{ item.text }}</span>
            </div>
            <div class="draft-row__actions">
              <el-button size="small" type="primary" @click="setStatus(row, 'accepted')"
                >接受</el-button
              >
              <el-button size="small" @click="setStatus(row, 'skipped')">跳过本行</el-button>
              <el-button size="small" @click="revert(row)">恢复成 AI 结果</el-button>
            </div>
          </div>
        </div>
      </template>
    </div>

    <template #footer>
      <el-button @click="cancel">取消草稿</el-button>
      <el-button
        type="primary"
        :disabled="!!blockers.length || draft?.status !== 'ready'"
        @click="submit"
        >提交</el-button
      >
    </template>
  </el-drawer>
</template>

<script setup lang="ts">
import { ImportDraftApi, type DraftRow, type ImportDraft } from '@/api/channel/importdraft'
import { ElMessageBox } from 'element-plus'
import { CHANNEL_DATA_CHANGED } from '../components/agent/useAgentContext'

defineOptions({ name: 'ImportDraftDrawer' })

const emit = defineEmits(['success'])
const message = useMessage()

const STAGES = [
  { value: 'new', label: '新建' },
  { value: 'discovery', label: '需求沟通' },
  { value: 'proposal', label: '方案' },
  { value: 'quotation', label: '报价' },
  { value: 'negotiation', label: '招标/谈判' },
  { value: 'won', label: '赢单' },
  { value: 'lost', label: '丢单' }
]

const visible = ref(false)
const loading = ref(false)
const draft = ref<ImportDraft>()
const rows = ref<DraftRow[]>([])
const filter = ref('')
const expanded = reactive<Record<number, boolean>>({})
const blockers = ref<string[]>([])
let timer: number | undefined

const percent = computed(() => {
  const total = draft.value?.total_rows ?? 0
  return total ? Math.round(((draft.value?.done_rows ?? 0) / total) * 100) : 0
})
const eta = computed(() => {
  const total = draft.value?.total_rows ?? 0
  const done = draft.value?.done_rows ?? 0
  if (!done || !total) return '—'
  return Math.max(1, Math.round((total - done) / (done / 1)))
})
const flaggedCount = computed(() => rows.value.filter((row) => row.flags_json?.length).length)
const count = (status: string) => rows.value.filter((row) => row.status === status).length

const statusLabel = (status: string) =>
  (
    ({ pending: '待确认', accepted: '已接受', edited: '已修改', skipped: '跳过' }) as Record<
      string,
      string
    >
  )[status] ?? status
const statusTag = (status: string) =>
  status === 'accepted' || status === 'edited'
    ? 'success'
    : status === 'skipped'
      ? 'info'
      : 'warning'
const stageLabel = (stage?: string) => STAGES.find((item) => item.value === stage)?.label ?? '—'
const sourceLabel = (source?: string) =>
  (({ ai: 'AI', rule: '规则', cache: '缓存' }) as Record<string, string>)[source ?? ''] ?? ''
const wan = (value?: number | null) =>
  value == null ? '—' : `${(Number(value) / 10000).toFixed(2)} 万`

/** 可改的金额字段 */
const AMOUNT_FIELDS = [
  { field: 'telecomAmount', label: '电信签约金额' },
  { field: 'costPrice', label: '成本价' },
  { field: 'agreedPrice', label: '约定价' },
  { field: 'contractAmount', label: '公司签约金额' },
  { field: 'invoiced', label: '开票金额' },
  { field: 'received', label: '收款金额' },
  { field: 'retained', label: '留存利润' }
]
/** 原表列名（用于对照表取原表值） */
const RAW_COLUMNS: Record<string, string[]> = {
  customer: ['客户名称'],
  project: ['项目名称'],
  stage: ['商机状态', '电信商机状态'],
  telecomAmount: ['电信签约金额（万元）', '电信签约金额'],
  costPrice: ['报价金额（万元）', '成本报价（万元）', '成本价'],
  agreedPrice: ['约定金额（万元）', '约定价'],
  contractAmount: ['公司签约金额（万元）', '公司签约金额'],
  invoiced: ['开票金额'],
  received: ['收款金额'],
  retained: ['留存利润（万元）', '留存利润']
}
const COMPARE_FIELDS = [
  { key: 'customer', label: '客户', amount: false },
  { key: 'project', label: '项目名', amount: false },
  { key: 'stage', label: '阶段', amount: false },
  ...AMOUNT_FIELDS.map((item) => ({ key: item.field, label: item.label, amount: true }))
]
const rawOf = (row: DraftRow, field: string) => {
  const cells = row.raw_json ?? {}
  for (const name of RAW_COLUMNS[field] ?? []) {
    if (cells[name] != null && cells[name] !== '') return cells[name]
  }
  return '—'
}
const compare = (row: DraftRow) =>
  COMPARE_FIELDS.map((item) => {
    const show = (value: any) => {
      if (item.key === 'stage') return value ? stageLabel(String(value)) : '—'
      return item.amount ? wan(value) : String(value ?? '—')
    }
    return {
      label: item.label,
      raw: rawOf(row, item.key),
      rule: show(row.rule_json?.[item.key]),
      ai: show(row.ai_json?.[item.key]),
      final: show(row.final_json?.[item.key])
    }
  })

const open = async (draftId: number) => {
  visible.value = true
  await load(draftId)
}
const load = async (draftId?: number) => {
  const id = draftId ?? draft.value?.id
  if (!id) return
  loading.value = true
  try {
    draft.value = await ImportDraftApi.get(id)
    if (draft.value.status === 'parsing') {
      startPolling(id)
      return
    }
    stopPolling()
    await loadRows()
    blockers.value = (await ImportDraftApi.submitBlockers(id)) ?? []
  } finally {
    loading.value = false
  }
}
/**
 * 四期（W-1）：轮询要跟着当前草稿走。
 *
 * <p>原来 `if (timer) return`——换一个草稿还在轮询旧的；关掉抽屉也不停；
 * setInterval 遇到慢请求还会叠加。现在：每次启动先停旧的；用一个「进行中」标记防止叠加；
 * 卸载 / 关闭时统一清理。
 */
let polling = false
const startPolling = (id: number) => {
  stopPolling()
  timer = window.setInterval(async () => {
    // 上一次还没回来就跳过这一轮，避免请求叠加
    if (polling) return
    polling = true
    try {
      await load(id)
    } finally {
      polling = false
    }
  }, 3000)
}
const stopPolling = () => {
  if (timer) {
    window.clearInterval(timer)
    timer = undefined
  }
}
const loadRows = async () => {
  if (!draft.value) return
  rows.value = (await ImportDraftApi.rows(draft.value.id, filter.value || undefined)) ?? []
}
const toggle = (row: DraftRow) => (expanded[row.id] = !expanded[row.id])
const save = async (row: DraftRow, field: string) => {
  await ImportDraftApi.updateRow({
    rowId: row.id,
    finalJson: row.final_json ?? {},
    field,
    finalValue: (row.final_json ?? {})[field],
    rawText: JSON.stringify(row.raw_json ?? {})
  })
  row.status = 'edited'
}
const setStatus = async (row: DraftRow, status: string) => {
  await ImportDraftApi.updateRowStatus([row.id], status)
  row.status = status as DraftRow['status']
  blockers.value = (await ImportDraftApi.submitBlockers(draft.value!.id)) ?? []
}
const revert = async (row: DraftRow) => {
  if (row.ai_json) {
    row.final_json = JSON.parse(JSON.stringify(row.ai_json))
    await ImportDraftApi.updateRow({ rowId: row.id, finalJson: row.final_json ?? {} })
  }
  await setStatus(row, 'accepted')
}
const acceptClean = async () => {
  await ImportDraftApi.acceptClean(draft.value!.id)
  await loadRows()
  blockers.value = (await ImportDraftApi.submitBlockers(draft.value!.id)) ?? []
}
const submit = async () => {
  const preview = await ImportDraftApi.preview(draft.value!.id)
  try {
    await ElMessageBox.confirm(
      `将新建 ${preview.created}、更新 ${preview.updated}、补登开票/到账若干；确认提交？`,
      '提交前预演',
      { type: 'warning' }
    )
  } catch {
    return
  }
  const result = await ImportDraftApi.apply(draft.value!.id)
  message.success(`已提交：新建 ${result.created}、更新 ${result.updated}`)
  window.dispatchEvent(new CustomEvent(CHANNEL_DATA_CHANGED))
  emit('success')
  // 原表标已完成/已上线但系统里没有终验的项目：列出来，由用户确认后补验收
  const needAcceptance = (result.rows ?? []).filter((row: any) =>
    (row.changes ?? []).some((item: string) => item.startsWith('需补验收'))
  )
  if (needAcceptance.length) {
    try {
      await ElMessageBox.confirm(
        `有 ${needAcceptance.length} 个项目原表标记已完成/已上线，但系统里还没有终验记录：\n` +
          needAcceptance.map((row: any) => `· ${row.name}`).join('\n') +
          '\n\n是否现在补验收记录（来源注明 Excel）并推到「已验收」？',
        '这些项目需要补验收',
        { type: 'warning', confirmButtonText: '补验收', cancelButtonText: '以后再说' }
      )
    } catch {
      visible.value = false
      return
    }
    const count = await ImportDraftApi.supplementAcceptance(draft.value!.id)
    message.success(`已补验收 ${count} 个项目`)
    window.dispatchEvent(new CustomEvent(CHANNEL_DATA_CHANGED))
  }
  visible.value = false
}
const cancel = async () => {
  await ImportDraftApi.cancel(draft.value!.id)
  visible.value = false
}

// 四期（W-1）：关掉抽屉也停掉轮询（原来只有组件卸载才停，抽屉是复用的，卸载很少发生）
watch(visible, (open) => {
  if (!open) stopPolling()
})

onUnmounted(stopPolling)
defineExpose({ open })
</script>

<style lang="scss" scoped>
.draft__parsing {
  padding: 60px 0;
  text-align: center;
  color: var(--el-text-color-secondary);
}

.draft__head {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
}

.draft-row {
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.draft-row__head {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 0;
  cursor: pointer;
}

.draft-row__name {
  font-weight: 500;
}

.draft-row__meta,
.draft-row__source {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.draft-row__body {
  padding: 8px 0 16px 24px;
}

.draft-row__form {
  max-width: 720px;
}

.draft-row__sub {
  margin: 10px 0 4px;
  font-weight: 500;
}

.draft-row__compare {
  margin-top: 8px;
  max-width: 900px;
}

.draft-row__line {
  display: flex;
  gap: 8px;
  font-size: 13px;
  padding: 2px 0;
}

.draft-row__actions {
  margin-top: 12px;
}
</style>
