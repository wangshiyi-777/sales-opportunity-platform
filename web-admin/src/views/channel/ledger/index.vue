<template>
  <ContentWrap>
    <div class="ledger" :class="{ 'is-single': !hasMultipleChannels }">
      <!-- 左：渠道列表（只有一个渠道时收成标题旁的下拉，把宽度让给账目） -->
      <LedgerChannelSide
        v-model="sideModel"
        :has-multiple-channels="hasMultipleChannels"
        :is-liquid="isLiquid"
        :total="total"
        :first-loading="firstLoading"
        :selected-id="selectedId"
        :channel-groups="channelGroups"
        :health-of="healthOf"
        @select="select"
      />

      <!-- 中：选中渠道一本账 -->
      <section
        class="ledger__main"
        :class="{ cd: isLiquid }"
        :data-glass="isLiquid ? 'card' : undefined"
      >
        <el-skeleton v-if="firstLoading" :rows="10" animated />
        <template v-else-if="current">
          <!-- 头 -->
          <LedgerMainHead
            :has-multiple-channels="hasMultipleChannels"
            :selected-id="selectedId"
            :channels="channels"
            :current="current"
            :health="health"
            :health-reason="healthReason"
            :health-level-label="healthLevelLabel"
            :parent-name="parentName"
            :can-collection-log="canCollectionLog"
            :can-collection-pack="canCollectionPack"
            :can-statement="canStatement"
            @select="select"
            @collection-command="onCollectionCommand"
            @open-repay="openRepay"
          />

          <!-- 七期 A-07：净额头（还欠净额 / 今年已还 / 三色账龄分布轨） -->
          <NetBand
            :current="current"
            :current-repayment-only="currentRepaymentOnly"
            :stuck-count="stuckCount"
            :max-stuck-days="maxStuckDays"
            :aging-summary="agingSummary"
          />

          <!-- 原「承诺兑现率 / 诉讼时效」两卡没数时合并成一条黄色提示 -->
          <div v-if="missingDebtSinceCount > 0" class="tip-warn">
            <Icon icon="ep:warning-filled" class="tip-warn__icon" />
            <span>还缺：欠款起算日</span>
            <el-popover
              v-if="missingDebtSinceProjects.length > 1"
              placement="bottom-start"
              trigger="click"
              :width="240"
            >
              <template #reference>
                <el-button link type="primary" size="small">
                  去补（{{ missingDebtSinceCount }} 个）
                </el-button>
              </template>
              <div class="tip-warn__list">
                <el-button
                  v-for="item in missingDebtSinceProjects"
                  :key="item.opportunityId"
                  link
                  type="primary"
                  size="small"
                  class="tip-warn__item"
                  @click="openProject(item.opportunityId)"
                >
                  {{ item.opportunityName }}
                </el-button>
              </div>
            </el-popover>
            <el-button
              v-else
              link
              type="primary"
              size="small"
              @click="openProject(missingDebtSinceProjects[0].opportunityId)"
            >
              去补
            </el-button>
          </div>

          <!-- 账目（位于 ledger__main 玻璃卡内部，用标题 + 细分割线，不套第二层玻璃卡） -->
          <LedgerBooks
            v-model="booksModel"
            :is-liquid="isLiquid"
            :ledger-rows="ledgerRows"
            :projects="projects"
            :has-gap="hasGap"
            :gap-hint="gapHint"
            :owed-of="owedOf"
            @open-project="openProject"
          />

          <!-- 往来：还款承诺 / 催款 / 对账单 混排，按时间倒序 -->
          <LedgerTimelineCard :timeline="timeline" @open-promise="openPromise" />
        </template>

        <el-empty v-else description="左边选一个渠道，这里就是它的一本账" :image-size="110" />
      </section>

      <!-- 右栏 -->
      <ChannelRail
        :is-liquid="isLiquid"
        :contacts="contacts"
        :rules="rules"
        @add-contact="contactRef?.open('create', undefined, current?.channelPartyId ?? undefined)"
        @open-rule="openRule"
      />
    </div>

    <!-- 工具与表单 -->
    <CollectionLogDialog ref="logRef" @success="reload" />
    <CollectionPackDrawer ref="packRef" />
    <StatementDrawer ref="statementRef" @success="reload" />
    <PartyContactForm ref="contactRef" @success="reload" />

    <Drawer
      v-model="promiseVisible"
      :title="'登记还款承诺' + (current?.channelName ? ' · ' + current.channelName : '')"
      width="440px"
    >
      <el-form :model="promiseForm" label-width="90px">
        <el-form-item label="承诺金额">
          <el-input v-model="promiseForm.amount" placeholder="如 300000">
            <template #append>元</template>
          </el-input>
        </el-form-item>
        <el-form-item label="承诺日期">
          <el-date-picker
            v-model="promiseForm.promisedDate"
            type="date"
            value-format="YYYY-MM-DD"
            class="!w-full"
          />
        </el-form-item>
        <el-form-item label="经手人">
          <el-input v-model="promiseForm.contactName" maxlength="64" placeholder="如 老王" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="promiseForm.remark" maxlength="500" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="promiseVisible = false">取消</el-button>
        <el-button type="primary" :loading="promiseSaving" @click="submitPromise">保存</el-button>
      </template>
    </Drawer>

    <el-dialog v-model="ruleVisible" title="合作底线规则" width="440px">
      <el-form :model="ruleForm" label-width="110px">
        <el-form-item label="规则">
          <el-select v-model="ruleForm.ruleType" class="!w-full">
            <el-option
              v-for="item in PARTY_RULE_TYPES"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="阈值">
          <el-input v-model="ruleForm.threshold">
            <template #append>{{ ruleUnit === 'ratio' ? '%' : '元' }}</template>
          </el-input>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="ruleForm.remark" maxlength="200" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="ruleVisible = false">取消</el-button>
        <el-button type="primary" :loading="ruleSaving" @click="submitRule">确定</el-button>
      </template>
    </el-dialog>

    <RepayDialog
      v-model:visible="repayVisible"
      :saving="repaySaving"
      :projects="projects"
      v-model:form="repayForm"
      @submit="submitRepay"
    />
  </ContentWrap>
</template>

<script setup lang="ts">
import { formatWan } from '../components/useChannelFormat'
import { DebtSummary, DebtProject } from '@/api/channel/debt'
import type { Party } from '@/api/channel/party'
import { PARTY_RULE_TYPES } from '@/api/channel/partyrule'
import { partyHealthLevel } from '@/api/channel/partyhealth'
import { checkPermi } from '@/utils/permission'
import { useUiEdition } from '@/hooks/web/useUiEdition'
import CollectionLogDialog from '../debt/CollectionLogDialog.vue'
import CollectionPackDrawer from '../debt/CollectionPackDrawer.vue'
import StatementDrawer from '../debt/StatementDrawer.vue'
import PartyContactForm from '../partycontact/PartyContactForm.vue'
import RepayDialog from './RepayDialog.vue'
import ChannelRail from './ChannelRail.vue'
import LedgerChannelSide from './LedgerChannelSide.vue'
import NetBand from './NetBand.vue'
import { useLedgerData } from './useLedgerData'
import { useLedgerActions } from './useLedgerActions'
import { useLedgerDerived } from './useLedgerDerived'
import LedgerBooks from './LedgerBooks.vue'
import LedgerTimelineCard from './LedgerTimelineCard.vue'
import LedgerMainHead from './LedgerMainHead.vue'

/**
 * 渠道账：每个渠道一本账。
 *
 * 左边是渠道（按上级分组，带还欠与健康度），右边是选中渠道的一本账：
 * 还欠 / 今年还了 + 账目（流水 / 按项目）+ 往来（承诺 · 催款 · 对账单）+ 联系人 · 合作底线。
 *
 * 数据基本来自 {@code /channel/debt/overview}（一次请求把欠款明细、还款、通道费、催款、账龄、
 * 健康度、合作画像都取回来），对账单 / 联系人 / 合作底线另取。
 */
defineOptions({ name: 'ChannelLedger' })

const router = useRouter()
const message = useMessage()
const { isLiquid } = useUiEdition()

const selectedId = ref<number>()
const keyword = ref('')
const ledgerTab = ref<'flow' | 'project'>('project')
const booksModel = computed({
  get: () => ({ ledgerTab: ledgerTab.value }),
  set: (v: { ledgerTab: 'flow' | 'project' }) => (ledgerTab.value = v.ledgerTab)
})
const sideModel = computed({
  get: () => ({ keyword: keyword.value }),
  set: (v: { keyword: string }) => (keyword.value = v.keyword)
})
const {
  firstLoading,
  overview,
  parties,
  healthList,
  promises,
  statements,
  contacts,
  rules,
  retained,
  load,
  reload
} = useLedgerData(selectedId)

const logRef = ref()
const packRef = ref()
const statementRef = ref()
const contactRef = ref()

const total = computed(() => overview.value?.total)
const channels = computed(() => overview.value?.channels ?? [])
/** 只有一个渠道时，左侧列表收成标题旁的下拉 */
const hasMultipleChannels = computed(() => channels.value.length > 1)
const canCollectionLog = checkPermi(['channel:debt:collection-log'])
const canCollectionPack = checkPermi(['channel:debt:collection-pack'])
const canStatement = checkPermi(['channel:debt:query'])
const projects = computed(() => overview.value?.projects ?? [])
const collectionLogs = computed(() => overview.value?.collectionLogs ?? [])
const current = computed<DebtSummary | undefined>(() =>
  channels.value.find((item) => item.channelPartyId === selectedId.value)
)
/** 只有还款、没有在账项目的渠道：还欠显示「—」，旁说明「已还未分配」，不显示负值 */
const currentRepaymentOnly = computed(
  () =>
    !!current.value &&
    Number(current.value.projectCount ?? 0) === 0 &&
    Number(current.value.repaidAmount ?? 0) > 0
)
const health = computed(() =>
  healthList.value.find((item) => item.channelPartyId === selectedId.value)
)
const healthLevelLabel = computed(() =>
  health.value ? partyHealthLevel(health.value.level).label : ''
)

const partyById = computed(() => {
  const map = new Map<number, Party>()
  parties.value.forEach((item) => item.id != null && map.set(item.id, item))
  return map
})
const parentName = computed(() => {
  const party = selectedId.value != null ? partyById.value.get(selectedId.value) : undefined
  const parentId = party?.parentId
  return parentId != null ? (partyById.value.get(parentId)?.name ?? '') : ''
})

/** 左边按上级分组；没有上级的放「其他」 */
const channelGroups = computed(() => {
  const groups = new Map<
    string,
    { key: string; parentName: string; owed: number; items: DebtSummary[] }
  >()
  for (const item of channels.value) {
    if (keyword.value && !(item.channelName ?? '').includes(keyword.value)) {
      continue
    }
    const party = item.channelPartyId != null ? partyById.value.get(item.channelPartyId) : undefined
    const parentId = party?.parentId
    const parent = parentId != null ? partyById.value.get(parentId) : undefined
    const key = parent ? String(parent.id) : '__other__'
    const label = parent ? (parent.name ?? '') : '其他'
    if (!groups.has(key)) {
      groups.set(key, { key, parentName: label, owed: 0, items: [] })
    }
    const group = groups.get(key)!
    group.owed += Number(item.outstandingAmount ?? 0)
    group.items.push(item)
  }
  return Array.from(groups.values())
})

const healthOf = (channelPartyId?: number | null) => {
  const item = healthList.value.find((row) => row.channelPartyId === channelPartyId)
  return item ? { ...partyHealthLevel(item.level), score: item.score } : undefined
}

/** 两项差额是否都已算出：任一为 null 都算「待算」（缺价会让还欠少算，不能当 0） */
const hasGap = (project: DebtProject) => project.costGap != null && project.collectionGap != null
/** 「待算」提示：说清缺的是哪一项，方便一点去补价 */
const gapHint = (project: DebtProject) => {
  const missing: string[] = []
  if (project.costGap == null) missing.push('成本差额')
  if (project.collectionGap == null) missing.push('实际收款差额')
  return missing.length
    ? `缺 ${missing.join('、')}，补齐价格后自动算出`
    : '成本价或约定价还没补齐，还算不出欠款'
}

const owedOf = (project: DebtProject) => {
  const cost = Math.max(Number(project.costGap ?? 0), 0)
  const collection = Math.max(Number(project.collectionGap ?? 0), 0)
  return cost + collection
}

const stuckCount = computed(() => (overview.value?.stuckDeals ?? []).length)
const maxStuckDays = computed(() =>
  (overview.value?.stuckDeals ?? []).reduce(
    (max, item) => Math.max(max, Number(item.stuckDays ?? 0)),
    0
  )
)

const { agingSummary, ledgerRows, timeline } = useLedgerDerived({
  overview,
  retained,
  projects,
  collectionLogs,
  promises,
  statements,
  owedOf
})
const {
  promiseVisible,
  promiseSaving,
  promiseForm,
  openPromise,
  submitPromise,
  ruleVisible,
  ruleSaving,
  ruleForm,
  ruleUnit,
  openRule,
  submitRule,
  repayVisible,
  repaySaving,
  repayForm,
  openRepay,
  submitRepay
} = useLedgerActions({ message, selectedId, reload })

const openProject = (opportunityId: number) => {
  router.push({ path: '/channel/project/detail', query: { id: opportunityId } })
}

/** 顶部「催款 ▾」下拉：记催款 / 生成催款材料包 / 生成对账单，都按当前渠道打开 */
const onCollectionCommand = (command: string) => {
  const channelPartyId = current.value?.channelPartyId ?? undefined
  if (command === 'log') {
    logRef.value?.open({ channelPartyId })
  } else if (command === 'pack') {
    packRef.value?.open(channelPartyId)
  } else if (command === 'statement') {
    statementRef.value?.open(channelPartyId, current.value?.channelName ?? '')
  }
}

/** 有欠款却没登记欠款起算日的项目：诉讼时效、账龄都算不了，可直接点进去补 */
const missingDebtSinceProjects = computed(() =>
  projects.value.filter((item) => owedOf(item) > 0 && !item.debtSinceDate)
)
const missingDebtSinceCount = computed(() => missingDebtSinceProjects.value.length)

/** 健康度说明：后端把各项扣分/加分放在 detail JSON 里 */
const healthReason = computed(() => {
  const raw = health.value?.detail
  if (!raw) {
    return ''
  }
  try {
    const data = JSON.parse(raw)
    const parts: string[] = []
    if (data.avgPriceCut != null) {
      parts.push(`平均压价 ${(Number(data.avgPriceCut) * 100).toFixed(0)}%`)
    }
    if (data.avgCollectionDays != null) {
      parts.push(`回款平均拖 ${data.avgCollectionDays} 天`)
    }
    if (data.currentDebt != null) {
      parts.push(`当前欠款 ${formatWan(data.currentDebt)}`)
    }
    if (data.promiseFulfillRate != null) {
      parts.push(`承诺兑现率 ${(Number(data.promiseFulfillRate) * 100).toFixed(0)}%`)
    }
    return parts.join('；')
  } catch {
    return ''
  }
})

const select = async (channelPartyId?: number) => {
  selectedId.value = channelPartyId
  await load()
}
</script>

<style scoped lang="scss" src="./index.scss"></style>
