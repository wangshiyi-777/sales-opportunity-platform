<template>
  <el-drawer v-model="visible" title="补价格" size="860px" :destroy-on-close="false">
    <div v-loading="loading" class="missing">
      <div class="missing-intro">
        下面的项目已赢单或已签合同，但缺成本价或约定价，差额算不了，欠款会少算。直接在表里填写，填完点「保存」。
        不经电信的直签项目可以标记「不计欠款」；约定价就等于成本价的，点「约定价 = 成本价」。
      </div>
      <el-table :data="rows" size="small" :max-height="tableHeight">
        <template #empty>
          <el-empty description="没有缺价格的项目" :image-size="60" />
        </template>
        <el-table-column label="项目" min-width="170" show-overflow-tooltip>
          <template #default="{ row }">
            <div class="missing-name">{{ row.opportunityName }}</div>
            <div class="missing-sub">
              {{ row.channelName || '未指定渠道' }} · 合同
              {{ formatMoneyExact(row.contractAmount, '未签') }}
              <span v-if="row.contractAbnormal" class="missing-warn">· 合同额为 0</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="成本价（元）" min-width="150">
          <template #default="{ row }">
            <el-input
              v-model="edits[row.opportunityId].costPrice"
              size="small"
              :placeholder="row.quoteCost != null ? '报价参考 ' + row.quoteCost : '未填'"
              :class="{ 'is-missing': row.missingCost && !edits[row.opportunityId].costPrice }"
            />
          </template>
        </el-table-column>
        <el-table-column label="约定价（元）" min-width="150">
          <template #default="{ row }">
            <el-input
              v-model="edits[row.opportunityId].agreedPrice"
              size="small"
              :placeholder="row.quoteAgreed != null ? '报价参考 ' + row.quoteAgreed : '未填'"
              :class="{ 'is-missing': row.missingAgreed && !edits[row.opportunityId].agreedPrice }"
            />
          </template>
        </el-table-column>
        <el-table-column label="" width="190" align="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="sameAsCost(row)">
              约定价 = 成本价
            </el-button>
            <el-button link type="warning" size="small" @click="exempt(row)">不计欠款</el-button>
          </template>
        </el-table-column>
      </el-table>

      <template v-if="exemptRows.length">
        <div class="missing-section">已标记不计欠款（{{ exemptRows.length }}）</div>
        <div v-for="row in exemptRows" :key="row.opportunityId" class="missing-exempt">
          <span class="missing-name">{{ row.opportunityName }}</span>
          <span class="missing-sub">{{ row.exemptReason }}</span>
          <el-button link type="primary" size="small" @click="restore(row)">恢复计入</el-button>
        </div>
      </template>
    </div>
    <template #footer>
      <span class="missing-count">已改 {{ changed.length }} 个项目</span>
      <el-button @click="visible = false">关闭</el-button>
      <el-button type="primary" :loading="saving" :disabled="!changed.length" @click="save">
        保存
      </el-button>
    </template>
  </el-drawer>
</template>

<script setup lang="ts">
import { ElMessageBox } from 'element-plus'
import { DebtApi, MissingPrice } from '@/api/channel/debt'
import { formatMoneyExact } from '../components/useChannelFormat'

/** 批量补成本价 / 约定价；标记或恢复「不计欠款」 */
defineOptions({ name: 'ChannelMissingPriceDrawer' })

const emit = defineEmits<{ success: [] }>()
const message = useMessage()
const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const all = ref<MissingPrice[]>([])
const edits = reactive<Record<number, { costPrice: string; agreedPrice: string }>>({})
const channel = ref<number>()
const tableHeight = computed(() => Math.max(320, window.innerHeight - 280))

const rows = computed(() => all.value.filter((row) => !row.exempt))
const exemptRows = computed(() => all.value.filter((row) => row.exempt))

const text = (value?: number | null) => (value === null || value === undefined ? '' : String(value))
const parse = (value: string) => {
  const raw = String(value ?? '')
    .replace(/,/g, '')
    .trim()
  if (!raw) return null
  const n = Number(raw)
  return Number.isNaN(n) || n < 0 ? undefined : n
}

const changed = computed(() =>
  rows.value.filter((row) => {
    const edit = edits[row.opportunityId]
    return (
      edit &&
      (parse(edit.costPrice) !== (row.costPrice ?? null) ||
        parse(edit.agreedPrice) !== (row.agreedPrice ?? null))
    )
  })
)

const load = async () => {
  loading.value = true
  try {
    all.value = await DebtApi.missingPrices(channel.value)
    for (const row of all.value) {
      edits[row.opportunityId] = {
        costPrice: text(row.costPrice),
        agreedPrice: text(row.agreedPrice)
      }
    }
  } finally {
    loading.value = false
  }
}

const open = async (channelPartyId?: number) => {
  channel.value = channelPartyId
  visible.value = true
  await load()
}
defineExpose({ open })

const sameAsCost = (row: MissingPrice) => {
  const edit = edits[row.opportunityId]
  const cost = edit.costPrice || text(row.quoteCost)
  if (!cost) {
    message.warning('先填成本价')
    return
  }
  edit.costPrice = cost
  edit.agreedPrice = cost
}

const exempt = async (row: MissingPrice) => {
  const { value } = await ElMessageBox.prompt(
    `「${row.opportunityName}」不计入电信欠款，也不再提示缺价格。请写明原因：`,
    '不计欠款',
    {
      inputPlaceholder: '如：直签项目，不经电信',
      inputValidator: (v) => !!v?.trim() || '请填写原因'
    }
  )
  await DebtApi.setExempt({ opportunityId: row.opportunityId, exempt: true, reason: value.trim() })
  message.success('已标记不计欠款')
  await load()
  emit('success')
}

const restore = async (row: MissingPrice) => {
  await DebtApi.setExempt({ opportunityId: row.opportunityId, exempt: false })
  message.success('已恢复计入欠款')
  await load()
  emit('success')
}

const save = async () => {
  const items: {
    id: number
    lockVersion: number
    costPrice: number | null
    agreedPrice: number | null
  }[] = []
  for (const row of changed.value) {
    const edit = edits[row.opportunityId]
    const costPrice = parse(edit.costPrice)
    const agreedPrice = parse(edit.agreedPrice)
    if (costPrice === undefined || agreedPrice === undefined) {
      message.warning(`「${row.opportunityName}」的价格需为不小于 0 的数字`)
      return
    }
    items.push({ id: row.opportunityId, lockVersion: row.lockVersion, costPrice, agreedPrice })
  }
  saving.value = true
  try {
    const results = await DebtApi.updatePricesBatch(items)
    const failed = results.filter((item) => !item.success)
    if (failed.length) {
      const names = failed
        .map(
          (item) =>
            all.value.find((row) => row.opportunityId === item.opportunityId)?.opportunityName
        )
        .join('、')
      message.warning(
        `保存了 ${results.length - failed.length} 个，${failed.length} 个失败：${names}（${failed[0].error}）`
      )
    } else {
      message.success(`已保存 ${results.length} 个项目的价格`)
    }
    await load()
    emit('success')
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.missing-intro {
  margin-bottom: 10px;
  font-size: 13px;
  line-height: 1.6;
  color: var(--el-text-color-secondary);
}

.missing-name {
  font-size: 13px;
  color: var(--el-text-color-primary);
}

.missing-sub {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.missing-warn {
  color: var(--el-color-warning-dark-2);
}

.is-missing :deep(.el-input__wrapper) {
  box-shadow: 0 0 0 1px var(--el-color-warning) inset;
}

.missing-section {
  margin: 16px 0 6px;
  font-size: 13px;
  font-weight: 600;
}

.missing-exempt {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 6px 0;
  border-top: 1px solid var(--el-border-color-extra-light);
}

.missing-exempt .missing-sub {
  flex: 1;
}

.missing-count {
  margin-right: 12px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
