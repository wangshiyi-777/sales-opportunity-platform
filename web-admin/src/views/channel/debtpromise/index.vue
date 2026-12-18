<template>
  <ContentWrap>
    <div class="mb-8px flex flex-wrap items-center gap-8px">
      <ChannelPartySelect
        v-if="props.channelPartyId === undefined"
        v-model="query.channelPartyId"
        placeholder="全部渠道"
        style="width: 220px"
      />
      <el-select
        v-model="query.status"
        clearable
        placeholder="全部状态"
        style="width: 140px"
        @change="getList"
      >
        <el-option
          v-for="item in DEBT_PROMISE_STATUSES"
          :key="item.value"
          :label="item.label"
          :value="item.value"
        />
      </el-select>
      <div class="flex-1"></div>
      <el-button type="primary" plain @click="openForm()" v-hasPermi="['channel:debt:create']">
        <Icon icon="ep:plus" class="mr-5px" /> 登记承诺
      </el-button>
    </div>

    <el-row :gutter="12" class="mb-12px">
      <el-col v-for="item in stats" :key="item.channelPartyId ?? 0" :span="6">
        <el-card shadow="never" class="stat-card">
          <div class="stat-title">{{ item.channelName || '未指定渠道' }}</div>
          <div class="stat-rate">
            按时兑现率
            {{
              item.onTimeRate === null || item.onTimeRate === undefined
                ? '—'
                : (item.onTimeRate * 100).toFixed(0) + '%'
            }}
          </div>
          <div class="stat-sub">
            到期 {{ item.dueCount }} · 按时 {{ item.onTimeCount }} · 逾期 {{ item.brokenCount }} ·
            平均延迟 {{ item.averageDelayDays ?? '—' }} 天
          </div>
          <div class="stat-sub"
            >待兑现 {{ item.openCount }} 笔 / {{ formatMoneyExact(item.openAmount) }}</div
          >
        </el-card>
      </el-col>
    </el-row>

    <el-alert
      v-if="reminders.length"
      type="warning"
      :closable="false"
      class="mb-8px"
      :title="`有 ${reminders.length} 条承诺即将到期或已逾期`"
    >
      <div v-for="item in reminders" :key="item.id" class="reminder-line">
        <el-tag size="small" :type="item.remindKind === 'overdue' ? 'danger' : 'warning'">
          {{ reminderLabel(item) }}
        </el-tag>
        {{ item.channelName || '未指定渠道' }} · {{ item.contactName || '未填承诺人' }} ·
        {{ formatMoneyExact(item.amount) }} · 到期 {{ item.promisedDate }}
      </div>
    </el-alert>

    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table v-else v-loading="loading" :data="list" :stripe="true">
      <el-table-column label="渠道" min-width="140">
        <template #default="{ row }">{{ row.channelName || '未指定' }}</template>
      </el-table-column>
      <el-table-column label="承诺人" prop="contactName" min-width="110" />
      <el-table-column label="承诺金额" min-width="130" align="right">
        <template #default="{ row }">{{ formatMoneyExact(row.amount) }}</template>
      </el-table-column>
      <el-table-column label="承诺日期" prop="promisedDate" min-width="120" />
      <el-table-column label="状态" min-width="110">
        <template #default="{ row }">
          <el-tag size="small" :type="statusTagType(row.displayStatus)">
            {{ displayLabel(row.displayStatus) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="已兑现" min-width="120" align="right">
        <template #default="{ row }">{{ formatMoneyExact(row.fulfilledAmount) }}</template>
      </el-table-column>
      <el-table-column label="书面" width="80" align="center">
        <template #default="{ row }">{{ row.written ? '是' : '否' }}</template>
      </el-table-column>
      <el-table-column label="原话/来源" prop="source" min-width="180" show-overflow-tooltip />
      <el-table-column label="操作" width="140" align="center" fixed="right">
        <template #default="{ row }">
          <el-button
            link
            type="primary"
            @click="openForm(row)"
            v-hasPermi="['channel:debt:create']"
          >
            编辑
          </el-button>
          <el-button link type="danger" @click="remove(row)" v-hasPermi="['channel:debt:delete']">
            删除
          </el-button>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty description="还没有还款承诺" :image-size="80" />
      </template>
    </el-table>
  </ContentWrap>

  <Drawer v-model="visible" title="还款承诺" width="520px">
    <el-form :model="form" label-width="90px">
      <el-form-item label="渠道主体">
        <ChannelPartySelect v-model="form.channelPartyId" placeholder="如太仓电信" />
      </el-form-item>
      <el-form-item label="承诺人">
        <el-input v-model="form.contactName" maxlength="100" placeholder="如 王科长" />
      </el-form-item>
      <el-form-item label="承诺金额">
        <el-input v-model="form.amount" placeholder="可为空，如「年底前处理」">
          <template #append>元</template>
        </el-input>
      </el-form-item>
      <el-form-item label="承诺日期" required>
        <el-date-picker
          v-model="form.promisedDate"
          type="date"
          value-format="YYYY-MM-DD"
          class="!w-full"
        />
      </el-form-item>
      <el-form-item label="做出日期">
        <el-date-picker
          v-model="form.madeDate"
          type="date"
          value-format="YYYY-MM-DD"
          class="!w-full"
        />
      </el-form-item>
      <el-form-item label="是否书面">
        <el-switch v-model="form.written" />
      </el-form-item>
      <el-form-item v-if="form.id" label="状态">
        <el-select v-model="form.status" class="!w-full">
          <el-option
            v-for="item in DEBT_PROMISE_STATUSES"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item v-if="form.id" label="已兑现">
        <el-input v-model="form.fulfilledAmount">
          <template #append>元</template>
        </el-input>
      </el-form-item>
      <el-form-item v-if="form.id" label="兑现日期">
        <el-date-picker
          v-model="form.fulfilledDate"
          type="date"
          value-format="YYYY-MM-DD"
          class="!w-full"
        />
      </el-form-item>
      <el-form-item label="原话/来源">
        <el-input v-model="form.source" type="textarea" :rows="2" maxlength="1000" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import {
  DebtPromise,
  DebtPromiseApi,
  DebtPromiseReminder,
  DebtPromiseStats,
  DEBT_PROMISE_STATUSES,
  debtPromiseStatusLabel
} from '@/api/channel/debtpromise'
import { formatMoneyExact } from '@/views/channel/components/useChannelFormat'
import ChannelPartySelect from '../debt/PartySelect.vue'

defineOptions({ name: 'ChannelDebtPromise' })

/** 嵌在电信欠款页时传入当前渠道：只看该渠道，登记时默认该渠道。登记还款会自动按日期兑现承诺。 */
const props = defineProps<{ channelPartyId?: number | null }>()

const message = useMessage()
const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const saving = ref(false)
const list = ref<DebtPromise[]>([])
const stats = ref<DebtPromiseStats[]>([])
const reminders = ref<DebtPromiseReminder[]>([])
const visible = ref(false)
const query = reactive<{ channelPartyId: number | null; status?: string }>({
  channelPartyId: props.channelPartyId ?? null,
  status: undefined
})
const form = reactive<{
  id?: number
  channelPartyId: number | null
  contactName: string
  amount: string
  promisedDate: string
  madeDate: string
  written: boolean
  status?: string
  fulfilledAmount: string
  fulfilledDate: string
  source: string
}>({
  channelPartyId: null,
  contactName: '',
  amount: '',
  promisedDate: '',
  madeDate: '',
  written: false,
  status: 'open',
  fulfilledAmount: '',
  fulfilledDate: '',
  source: ''
})

const displayLabel = (value?: string | null) =>
  value === 'overdue' ? '已逾期' : debtPromiseStatusLabel(value)

const statusTagType = (
  value?: string | null
): 'primary' | 'success' | 'warning' | 'info' | 'danger' => {
  if (value === 'overdue' || value === 'broken') return 'danger'
  if (value === 'fulfilled') return 'success'
  if (value === 'partial') return 'warning'
  if (value === 'cancelled') return 'info'
  return 'primary'
}

const reminderLabel = (item: DebtPromiseReminder) => {
  if (item.remindKind === 'overdue') return `逾期 ${Math.abs(item.daysLeft)} 天`
  if (item.remindKind === 'due_today') return '今天到期'
  return `${item.daysLeft} 天后到期`
}

const getList = async () => {
  loading.value = true
  try {
    const params = { channelPartyId: query.channelPartyId ?? undefined, status: query.status }
    const [items, statList, remindList] = await Promise.all([
      DebtPromiseApi.list(params),
      DebtPromiseApi.stats(query.channelPartyId ?? undefined),
      DebtPromiseApi.dueReminders(query.channelPartyId ?? undefined)
    ])
    list.value = items
    stats.value = statList
    reminders.value = remindList
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

const openForm = (row?: DebtPromise) => {
  Object.assign(form, {
    id: row?.id,
    channelPartyId: row ? (row.channelPartyId ?? null) : query.channelPartyId,
    contactName: row?.contactName ?? '',
    amount: row?.amount != null ? String(row.amount) : '',
    promisedDate: row?.promisedDate ?? '',
    madeDate: row?.madeDate ?? '',
    written: row?.written ?? false,
    status: row?.status ?? 'open',
    fulfilledAmount: row?.fulfilledAmount != null ? String(row.fulfilledAmount) : '',
    fulfilledDate: row?.fulfilledDate ?? '',
    source: row?.source ?? ''
  })
  visible.value = true
}

const submit = async () => {
  if (!form.promisedDate) {
    message.warning('请填写承诺日期')
    return
  }
  const data: DebtPromise = {
    id: form.id,
    channelPartyId: form.channelPartyId,
    contactName: form.contactName,
    amount: form.amount === '' ? null : Number(form.amount),
    promisedDate: form.promisedDate,
    madeDate: form.madeDate || null,
    written: form.written,
    status: form.status as DebtPromise['status'],
    fulfilledAmount: form.fulfilledAmount === '' ? null : Number(form.fulfilledAmount),
    fulfilledDate: form.fulfilledDate || null,
    source: form.source
  }
  saving.value = true
  try {
    if (form.id) await DebtPromiseApi.update(data)
    else await DebtPromiseApi.create(data)
    message.success('已保存')
    visible.value = false
    await getList()
  } finally {
    saving.value = false
  }
}

const remove = async (row: DebtPromise) => {
  await message.dangerConfirm('删除后这条承诺不再计入承诺兑现统计，不可恢复。', {
    title: '删除这条还款承诺？',
    action: '删除'
  })
  await DebtPromiseApi.remove(row.id!)
  message.success('已删除')
  await getList()
}

// 四期（W-16）：原来两个 watch 连环触发——prop 变化改 query、query 变化又调接口，一次变化请求两遍。
// 只监听 prop，改完 query 直接调一次。
watch(
  () => props.channelPartyId,
  (value) => {
    query.channelPartyId = value ?? null
    getList()
  },
  { immediate: false }
)
onMounted(getList)
</script>

<style scoped>
.stat-card {
  margin-bottom: 12px;
}
.stat-title {
  font-weight: 600;
}
.stat-rate {
  margin-top: 4px;
  color: var(--el-color-primary);
}
.stat-sub {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.reminder-line {
  margin-top: 4px;
}
</style>
