<template>
  <ContentWrap v-loading="loading && !firstLoading">
    <div class="mb-8px flex flex-wrap items-center gap-12px">
      <ChannelPartySelect
        v-if="props.channelPartyId === undefined"
        v-model="channelPartyId"
        class="!w-320px"
        placeholder="留空即全部渠道"
      />
      <el-button
        type="success"
        :loading="exporting"
        v-hasPermi="['channel:handover:export']"
        @click="handleExport"
      >
        <Icon icon="ep:download" class="mr-5px" /> 导出交接包
      </el-button>
    </div>

    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <template v-else-if="pack">
      <el-descriptions :column="4" border class="mb-12px">
        <el-descriptions-item label="渠道">{{
          pack.channelName || '全部渠道'
        }}</el-descriptions-item>
        <el-descriptions-item label="统计日期">{{ pack.asOfDate || '-' }}</el-descriptions-item>
        <el-descriptions-item label="项目数">{{
          pack.status?.projectCount ?? 0
        }}</el-descriptions-item>
        <el-descriptions-item label="未兑现承诺">{{
          pack.status?.openPromiseCount ?? 0
        }}</el-descriptions-item>
        <el-descriptions-item label="欠款合计">{{
          formatAmount(pack.status?.owedAmount, '')
        }}</el-descriptions-item>
        <el-descriptions-item label="已还">{{
          formatAmount(pack.status?.repaidAmount, '')
        }}</el-descriptions-item>
        <el-descriptions-item label="尚欠">
          <b>{{ formatAmount(pack.status?.outstandingAmount, '') }}</b>
        </el-descriptions-item>
        <el-descriptions-item label="未收">{{
          formatAmount(pack.status?.unreceivedAmount, '')
        }}</el-descriptions-item>
      </el-descriptions>

      <el-tabs>
        <el-tab-pane :label="`欠款（${pack.debts.length}）`">
          <el-table :data="pack.debts" :stripe="true" max-height="360">
            <el-table-column
              label="项目"
              prop="opportunityName"
              min-width="180"
              show-overflow-tooltip
            />
            <el-table-column label="成本价" min-width="110" align="right">
              <template #default="{ row }">{{ formatAmount(row.costPrice, '') }}</template>
            </el-table-column>
            <el-table-column label="约定价" min-width="110" align="right">
              <template #default="{ row }">{{ formatAmount(row.agreedPrice, '') }}</template>
            </el-table-column>
            <el-table-column label="合同价" min-width="110" align="right">
              <template #default="{ row }">{{ formatAmount(row.contractAmount, '') }}</template>
            </el-table-column>
            <el-table-column label="开发成本差额" min-width="120" align="right">
              <template #default="{ row }">{{ formatAmount(row.costGap, '') }}</template>
            </el-table-column>
            <el-table-column label="实际收款差额" min-width="120" align="right">
              <template #default="{ row }">{{ formatAmount(row.collectionGap, '') }}</template>
            </el-table-column>
            <el-table-column label="已收" min-width="110" align="right">
              <template #default="{ row }">{{ formatAmount(row.receivedAmount, '') }}</template>
            </el-table-column>
            <el-table-column label="留存利润" min-width="110" align="right">
              <template #default="{ row }">{{ formatAmount(row.retainedProfit, '') }}</template>
            </el-table-column>
            <el-table-column label="缺失项" prop="missing" min-width="120" show-overflow-tooltip />
          </el-table>
        </el-tab-pane>

        <el-tab-pane :label="`承诺（${pack.promises.length}）`">
          <el-table :data="pack.promises" :stripe="true" max-height="360">
            <el-table-column label="承诺人" prop="contactName" min-width="120" />
            <el-table-column label="承诺金额" min-width="120" align="right">
              <template #default="{ row }">{{ formatAmount(row.amount, '') }}</template>
            </el-table-column>
            <el-table-column label="已兑现" min-width="120" align="right">
              <template #default="{ row }">{{ formatAmount(row.fulfilledAmount, '') }}</template>
            </el-table-column>
            <el-table-column label="未兑现" min-width="120" align="right">
              <template #default="{ row }">{{ formatAmount(row.outstandingAmount, '') }}</template>
            </el-table-column>
            <el-table-column label="承诺日期" prop="promisedDate" min-width="120" />
            <!-- 接手的人第一眼要知道「这几条已经拖了几天」，而不是自己去拿日期减 -->
            <el-table-column label="到期情况" min-width="110">
              <template #default="{ row }">
                <span v-if="promiseDueTone(row.promisedDate)" :class="promiseDueTone(row.promisedDate)!.cls">
                  {{ promiseDueTone(row.promisedDate)!.text }}
                </span>
                <span v-else>—</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" prop="status" width="100" />
          </el-table>
        </el-tab-pane>

        <el-tab-pane :label="`对接人（${pack.contacts.length}）`">
          <el-table :data="pack.contacts" :stripe="true" max-height="360">
            <el-table-column label="姓名" prop="name" min-width="120" />
            <el-table-column label="职务" prop="position" min-width="140" />
            <el-table-column label="电话" prop="phone" min-width="140" />
            <el-table-column label="邮箱" prop="email" min-width="180" show-overflow-tooltip />
            <el-table-column label="主要" width="80" align="center">
              <template #default="{ row }">
                <el-tag v-if="row.primary" type="success" size="small">主要</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="备注" prop="remark" min-width="160" show-overflow-tooltip />
          </el-table>
        </el-tab-pane>

        <el-tab-pane :label="`近期催款（${pack.recentLogs.length}）`">
          <el-table :data="pack.recentLogs" :stripe="true" max-height="360">
            <el-table-column label="日期" prop="logDate" width="120" />
            <el-table-column
              label="项目"
              prop="opportunityName"
              min-width="160"
              show-overflow-tooltip
            />
            <el-table-column label="对接人" prop="contactName" min-width="110" />
            <el-table-column label="方式" width="90">
              <template #default="{ row }">{{ wayLabel(row.way) }}</template>
            </el-table-column>
            <el-table-column label="结果" width="90">
              <template #default="{ row }">{{ resultLabel(row.result) }}</template>
            </el-table-column>
            <el-table-column
              label="下一步"
              prop="nextAction"
              min-width="160"
              show-overflow-tooltip
            />
            <el-table-column label="内容" prop="content" min-width="200" show-overflow-tooltip />
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </template>
    <el-empty v-else description="暂无交接内容" :image-size="80" />
  </ContentWrap>
</template>

<script setup lang="ts">
import download from '@/utils/download'
import { HandoverApi, HandoverPackage } from '@/api/channel/handover'
import { formatAmount } from '@/views/channel/components/useChannelFormat'
import ChannelPartySelect from '../debt/PartySelect.vue'

defineOptions({ name: 'ChannelHandover' })

/** 从欠款页打开时传入当前渠道 */
const props = defineProps<{ channelPartyId?: number | null }>()

const message = useMessage()
const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const exporting = ref(false)
const channelPartyId = ref<number | null>(props.channelPartyId ?? null)
// 催款日志里的 way / result 是英文码（phone、promised…），交接包别露给接手的人
const WAY_LABELS: Record<string, string> = {
  phone: '电话',
  wechat: '微信',
  visit: '拜访',
  letter: '函件',
  email: '邮件',
  other: '其他'
}
const RESULT_LABELS: Record<string, string> = {
  promised: '答应还',
  paid: '已还',
  rejected: '不认',
  no_answer: '未接',
  pushed: '推诿',
  other: '其他'
}
const wayLabel = (value?: string | null) => (value ? (WAY_LABELS[value] ?? value) : '—')
const resultLabel = (value?: string | null) => (value ? (RESULT_LABELS[value] ?? value) : '—')


/**
 * 承诺到期情况：接手的人要一眼看出「已经拖了几天」还是「还有几天」。
 * 口径与提醒里的到期日一致（承诺日期当天算今天到期），解析不出日期就不显示。
 */
const promiseDueTone = (
  promisedDate?: string | null
): { text: string; cls: string } | null => {
  if (!promisedDate) return null
  const target = new Date(`${String(promisedDate).slice(0, 10)}T00:00:00`)
  if (Number.isNaN(target.getTime())) return null
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  const days = Math.round((target.getTime() - today.getTime()) / 86_400_000)
  if (days < 0) return { text: `已拖 ${-days} 天`, cls: 'promise-due is-late' }
  if (days === 0) return { text: '今天到期', cls: 'promise-due is-late' }
  return { text: `${days} 天后到期`, cls: 'promise-due' }
}
const pack = ref<HandoverPackage | null>(null)

const load = async () => {
  loading.value = true
  try {
    pack.value = await HandoverApi.getPackage(channelPartyId.value ?? undefined)
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

const handleExport = async () => {
  try {
    await message.exportConfirm()
  } catch {
    return
  }
  exporting.value = true
  try {
    const data = await HandoverApi.exportExcel(channelPartyId.value ?? undefined)
    download.excel(data, '交接包.xls')
  } catch {
    message.error('导出失败，请稍后重试')
  } finally {
    exporting.value = false
  }
}

// 打开即加载，换渠道自动刷新
watch(channelPartyId, () => load())
onMounted(load)
</script>

<style lang="scss" scoped>
.promise-due {
  color: var(--el-text-color-secondary);
}

.promise-due.is-late {
  color: var(--el-color-danger);
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}
</style>
