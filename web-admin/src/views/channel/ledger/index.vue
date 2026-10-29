<template>
  <ContentWrap>
    <div class="ledger">
      <!-- 左：渠道列表 -->
      <aside class="ledger__side">
        <div class="side-head">
          <b>渠道</b>
          <span class="side-head__total">共欠 {{ formatWan(total?.outstandingAmount) }}</span>
        </div>
        <el-input v-model="keyword" placeholder="搜渠道" clearable size="small" class="side-search">
          <template #prefix><Icon icon="ep:search" /></template>
        </el-input>

        <el-skeleton v-if="firstLoading" :rows="6" animated />
        <div v-else class="side-list">
          <div v-for="group in channelGroups" :key="group.key">
            <div class="side-group">
              <span>{{ group.parentName }}</span>
              <span v-if="group.owed > 0" class="side-group__owed">欠 {{ formatWan(group.owed) }}</span>
            </div>
            <button
              v-for="item in group.items"
              :key="item.channelPartyId ?? 0"
              class="side-item"
              :class="{ 'is-active': selectedId === item.channelPartyId }"
              @click="select(item.channelPartyId ?? undefined)"
            >
              <div class="side-item__row">
                <span class="side-item__name">{{ item.channelName }}</span>
                <b class="side-item__amount">{{ formatWan(item.outstandingAmount) }}</b>
              </div>
              <div class="side-item__row side-item__meta">
                <span>{{ item.projectCount }} 个项目</span>
                <span
                  v-if="healthOf(item.channelPartyId)"
                  :class="'is-' + healthOf(item.channelPartyId)!.type"
                >
                  健康度{{ healthOf(item.channelPartyId)!.label }}
                </span>
              </div>
            </button>
          </div>
          <el-empty v-if="channelGroups.length === 0" description="没有渠道" :image-size="60" />
        </div>
      </aside>

      <!-- 中：选中渠道一本账 -->
      <section class="ledger__main">
        <el-skeleton v-if="firstLoading" :rows="10" animated />
        <template v-else-if="current">
          <!-- 头 -->
          <div class="main-head">
            <div class="main-head__title">
              <b>{{ current.channelName }}</b>
              <el-tag
                v-if="health"
                size="small"
                :type="partyHealthLevel(health.level).type"
              >
                健康度{{ partyHealthLevel(health.level).label }} {{ health.score }}
              </el-tag>
              <span v-if="parentName" class="main-head__parent">上级：{{ parentName }}</span>
            </div>
            <div class="main-head__actions">
              <el-button
                size="small"
                v-hasPermi="['channel:debt:collection-log']"
                @click="logRef?.open({ channelPartyId: current.channelPartyId ?? undefined })"
              >
                <Icon icon="ep:phone" class="mr-4px" /> 记催款
              </el-button>
              <el-button
                size="small"
                v-hasPermi="['channel:debt:collection-pack']"
                @click="packRef?.open(current.channelPartyId ?? undefined)"
              >
                生成催款材料包
              </el-button>
              <el-button
                size="small"
                v-hasPermi="['channel:debt:query']"
                @click="statementRef?.open(current.channelPartyId ?? undefined, current.channelName ?? '')"
              >
                <Icon icon="ep:document" class="mr-4px" /> 生成对账单
              </el-button>
              <el-button
                size="small"
                type="primary"
                v-hasPermi="['channel:debt:create']"
                @click="openRepay"
              >
                <Icon icon="ep:money" class="mr-4px" /> 登记还款
              </el-button>
            </div>
          </div>

          <!-- 四张卡 -->
          <div class="stat-cards">
            <div class="stat-card is-warn">
              <span class="stat-card__label">还欠我们</span>
              <b class="stat-card__value">{{ formatWan(current.outstandingAmount) }}</b>
              <span v-if="stuckCount > 0" class="stat-card__hint is-danger">
                卡住 {{ stuckCount }} 笔<template v-if="maxStuckDays > 0"> · 最长 {{ maxStuckDays }} 天</template>
              </span>
            </div>
            <div class="stat-card">
              <span class="stat-card__label">今年还了</span>
              <b class="stat-card__value is-success">{{ formatWan(current.repaidAmount) }}</b>
              <span class="stat-card__hint">
                现金 {{ formatWan(current.cashRepaidAmount) }} · 项目抵债
                {{ formatWan(current.offsetRepaidAmount) }}
              </span>
            </div>
            <div class="stat-card">
              <span class="stat-card__label">承诺兑现率</span>
              <b class="stat-card__value">{{ promiseRateText }}</b>
              <span class="stat-card__hint">{{ promiseHint }}</span>
            </div>
            <div class="stat-card">
              <span class="stat-card__label">最早一笔诉讼时效</span>
              <b class="stat-card__value">{{ deadlineText }}</b>
              <span class="stat-card__hint">{{ deadlineHint }}</span>
            </div>
          </div>

          <!-- 健康度说明 -->
          <div v-if="healthReason" class="health-note">为什么是「{{ healthLevelLabel }}」：{{ healthReason }}</div>

          <!-- 账目 -->
          <div class="card">
            <div class="card-head">
              <b>账目</b>
              <el-radio-group v-model="ledgerTab" size="small">
                <el-radio-button value="flow">流水</el-radio-button>
                <el-radio-button value="project">按项目</el-radio-button>
              </el-radio-group>
              <span class="card-head__hint">还款只冲总额，不分项目</span>
            </div>

            <el-table v-if="ledgerTab === 'flow'" :data="ledgerRows" :stripe="true" size="small">
              <el-table-column label="日期" width="100" prop="date" />
              <el-table-column label="类型" width="120">
                <template #default="{ row }">
                  <span :class="'flow-type is-' + row.tone">{{ row.type }}</span>
                </template>
              </el-table-column>
              <el-table-column label="说明" min-width="200">
                <template #default="{ row }">
                  <span>{{ row.desc }}</span>
                  <el-tag v-if="row.tag" size="small" type="info" class="ml-6px">{{ row.tag }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="金额" width="130" align="right">
                <template #default="{ row }">
                  <span :class="row.amount < 0 ? 'is-success' : row.amount > 0 ? 'is-danger' : ''">
                    {{ row.amount > 0 ? '+' : '' }}{{ formatWan(row.amount) }}
                  </span>
                </template>
              </el-table-column>
              <el-table-column label="余额" width="110" align="right">
                <template #default="{ row }">
                  {{ row.noBalance ? '—' : formatWan(row.balance) }}
                </template>
              </el-table-column>
              <template #empty>
                <el-empty description="还没有流水：登记还款、通道费、留存利润后会出现在这里" :image-size="70" />
              </template>
            </el-table>

            <el-table v-else :data="projects" :stripe="true" size="small">
              <el-table-column label="项目" min-width="200" prop="opportunityName" />
              <el-table-column label="成本价" width="110" align="right">
                <template #default="{ row }">{{ formatWan(row.costPrice) }}</template>
              </el-table-column>
              <el-table-column label="约定价" width="110" align="right">
                <template #default="{ row }">{{ formatWan(row.agreedPrice) }}</template>
              </el-table-column>
              <el-table-column label="本方合同" width="110" align="right">
                <template #default="{ row }">{{ formatWan(row.contractAmount) }}</template>
              </el-table-column>
              <el-table-column label="已收" width="110" align="right">
                <template #default="{ row }">{{ formatWan(row.receivedAmount) }}</template>
              </el-table-column>
              <el-table-column label="还欠" width="110" align="right">
                <template #default="{ row }">
                  <span :class="{ 'is-danger': owedOf(row) > 0 }">{{ formatWan(owedOf(row)) }}</span>
                </template>
              </el-table-column>
              <el-table-column label="缺价格" width="130">
                <template #default="{ row }">
                  <span v-if="row.missing" class="is-warning">{{ row.missing }}</span>
                  <span v-else>—</span>
                </template>
              </el-table-column>
              <template #empty>
                <el-empty description="这个渠道名下还没有项目" :image-size="70" />
              </template>
            </el-table>
          </div>

          <!-- 还款承诺 / 催款 / 对账 -->
          <div class="triple">
            <div class="card">
              <div class="card-head">
                <b>还款承诺</b>
                <el-button
                  link
                  type="primary"
                  size="small"
                  v-hasPermi="['channel:debt:create']"
                  @click="openPromise"
                >
                  登记承诺
                </el-button>
              </div>
              <div v-if="promises.length === 0" class="muted-line">还没有还款承诺</div>
              <div v-for="item in promises.slice(0, 4)" :key="item.id" class="line">
                <span class="line__main">
                  {{ item.promisedDate }} 承诺 {{ formatWan(item.amount) }}
                </span>
                <span class="line__side" :class="promiseTone(item)">{{ promiseSideText(item) }}</span>
              </div>
            </div>

            <div class="card">
              <div class="card-head"><b>催款</b></div>
              <div v-if="collectionLogs.length === 0" class="muted-line">还没有催款记录</div>
              <div v-for="item in collectionLogs.slice(0, 4)" :key="item.id" class="line">
                <span class="line__main">
                  {{ item.logDate }} {{ wayLabel(item.way) }}<template v-if="item.contactName">
                    · {{ item.contactName }}</template>
                </span>
                <span class="line__side">{{ item.nextAction || resultLabel(item.result) }}</span>
              </div>
            </div>

            <div class="card">
              <div class="card-head">
                <b>对账</b>
                <span v-if="statements.length" class="card-head__hint">共 {{ statements.length }} 份</span>
              </div>
              <div v-if="statements.length === 0" class="muted-line">还没有对账单</div>
              <div v-for="item in statements.slice(0, 4)" :key="item.id" class="line">
                <span class="line__main">
                  {{ item.asOfDate }} 对账单<template v-if="item.totalOwed != null">
                    （{{ formatWan(item.totalOwed) }}）</template>
                </span>
                <span class="line__side">{{ statementStatusText(item.status) }}</span>
              </div>
            </div>
          </div>
        </template>

        <el-empty v-else description="左边选一个渠道，这里就是它的一本账" :image-size="110" />
      </section>

      <!-- 右栏 -->
      <aside class="ledger__rail">
        <div class="card">
          <div class="card-head">
            <b>联系人</b>
            <el-button
              link
              type="primary"
              size="small"
              v-hasPermi="['channel:party-contact:create']"
              @click="contactRef?.open('create', undefined, current?.channelPartyId ?? undefined)"
            >
              加联系人
            </el-button>
          </div>
          <div v-if="contacts.length === 0" class="muted-line">还没有联系人</div>
          <div v-for="item in contacts.slice(0, 5)" :key="item.id" class="line">
            <span class="line__main">{{ item.name }}</span>
            <span class="line__side">{{ item.position || item.phone || '' }}</span>
          </div>
        </div>

        <div class="card">
          <div class="card-head">
            <b>合作底线</b>
            <el-button
              link
              type="primary"
              size="small"
              v-hasPermi="['channel:party-rule:create']"
              @click="openRule"
            >
              改规则
            </el-button>
          </div>
          <div v-if="rules.length === 0" class="muted-line">还没有设底线</div>
          <div v-for="item in rules" :key="item.id" class="line">
            <span class="line__main">{{ item.ruleLabel || ruleLabel(item.ruleType) }}</span>
            <span class="line__side">{{ ruleValueText(item) }}</span>
          </div>
        </div>

        <div class="card">
          <div class="card-head"><b>按项目</b></div>
          <div v-if="topProjects.length === 0" class="muted-line">没有欠款项目</div>
          <div v-for="item in topProjects" :key="item.opportunityId" class="line">
            <span class="line__main proj-link" @click="openProject(item.opportunityId)">
              {{ item.opportunityName }}
            </span>
            <span class="line__side" :class="{ 'is-danger': owedOf(item) > 0 }">
              {{ formatWan(owedOf(item)) }}
            </span>
          </div>
          <div v-if="restProjectCount > 0" class="muted-line">其余 {{ restProjectCount }} 个</div>
        </div>
      </aside>
    </div>

    <!-- 工具与表单 -->
    <CollectionLogDialog ref="logRef" @success="reload" />
    <CollectionPackDrawer ref="packRef" />
    <StatementDrawer ref="statementRef" @success="reload" />
    <PartyContactForm ref="contactRef" @success="reload" />

    <el-dialog v-model="promiseVisible" title="登记还款承诺" width="440px">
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
        <el-button type="primary" :loading="promiseSaving" @click="submitPromise">确定</el-button>
      </template>
    </el-dialog>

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

    <el-dialog v-model="repayVisible" title="登记还款" width="460px">
      <el-form :model="repayForm" label-width="90px">
        <el-form-item label="还款金额">
          <el-input v-model="repayForm.amount" placeholder="如 200000">
            <template #append>元</template>
          </el-input>
        </el-form-item>
        <el-form-item label="还款方式">
          <el-radio-group v-model="repayForm.repayKind">
            <el-radio-button value="cash">现金</el-radio-button>
            <el-radio-button value="offset">项目抵债</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="repayForm.repayKind === 'offset'" label="抵债项目">
          <el-select v-model="repayForm.offsetOpportunityId" filterable placeholder="选一个项目">
            <el-option
              v-for="item in projects"
              :key="item.opportunityId"
              :label="item.opportunityName"
              :value="item.opportunityId"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="还款日期">
          <el-date-picker
            v-model="repayForm.repaidDate"
            type="date"
            value-format="YYYY-MM-DD"
            class="!w-full"
          />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="repayForm.remark" maxlength="500" placeholder="如：补 XX 项目差额" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="repayVisible = false">取消</el-button>
        <el-button type="primary" :loading="repaySaving" @click="submitRepay">确定</el-button>
      </template>
    </el-dialog>
  </ContentWrap>
</template>

<script setup lang="ts">
import { formatWan } from '../components/useChannelFormat'
import { DebtApi, DebtOverview, DebtSummary, DebtProject } from '@/api/channel/debt'
import { DebtPromiseApi, DebtPromise } from '@/api/channel/debtpromise'
import { StatementApi, Statement } from '@/api/channel/statement'
import { PartyApi, Party } from '@/api/channel/party'
import { PartyContactApi, PartyContact } from '@/api/channel/partycontact'
import { PartyRuleApi, PartyRule, PARTY_RULE_TYPES } from '@/api/channel/partyrule'
import { PartyHealthApi, partyHealthLevel, PartyHealth } from '@/api/channel/partyhealth'
import CollectionLogDialog from '../debt/CollectionLogDialog.vue'
import CollectionPackDrawer from '../debt/CollectionPackDrawer.vue'
import StatementDrawer from '../debt/StatementDrawer.vue'
import PartyContactForm from '../partycontact/PartyContactForm.vue'

/**
 * 渠道账：每个渠道一本账。
 *
 * 左边是渠道（按上级分组，带还欠与健康度），右边是选中渠道的一本账：
 * 还欠 / 今年还了 / 承诺兑现率 / 诉讼时效 + 账目流水 + 还款承诺 · 催款 · 对账 + 联系人 · 合作底线 · 按项目。
 *
 * 数据基本来自 {@code /channel/debt/overview}（一次请求把欠款明细、还款、通道费、催款、账龄、
 * 健康度、合作画像都取回来），对账单 / 联系人 / 合作底线另取。
 */
defineOptions({ name: 'ChannelLedger' })

const router = useRouter()
const message = useMessage()

const firstLoading = ref(true)
const overview = ref<DebtOverview>()
const selectedId = ref<number>()
const keyword = ref('')
const ledgerTab = ref<'flow' | 'project'>('flow')

const parties = ref<Party[]>([])
const healthList = ref<PartyHealth[]>([])
const promises = ref<DebtPromise[]>([])
const statements = ref<Statement[]>([])
const contacts = ref<PartyContact[]>([])
const rules = ref<PartyRule[]>([])
const retained = ref<any>()

const logRef = ref()
const packRef = ref()
const statementRef = ref()
const contactRef = ref()

const total = computed(() => overview.value?.total)
const channels = computed(() => overview.value?.channels ?? [])
const projects = computed(() => overview.value?.projects ?? [])
const collectionLogs = computed(() => overview.value?.collectionLogs ?? [])
const current = computed<DebtSummary | undefined>(() =>
  channels.value.find((item) => item.channelPartyId === selectedId.value)
)
const health = computed(() => healthList.value.find((item) => item.channelPartyId === selectedId.value))
const healthLevelLabel = computed(() => (health.value ? partyHealthLevel(health.value.level).label : ''))

const partyById = computed(() => {
  const map = new Map<number, Party>()
  parties.value.forEach((item) => item.id != null && map.set(item.id, item))
  return map
})
const parentName = computed(() => {
  const party = selectedId.value != null ? partyById.value.get(selectedId.value) : undefined
  const parentId = party?.parentId
  return parentId != null ? partyById.value.get(parentId)?.name ?? '' : ''
})

/** 左边按上级分组；没有上级的放「其他」 */
const channelGroups = computed(() => {
  const groups = new Map<string, { key: string; parentName: string; owed: number; items: DebtSummary[] }>()
  for (const item of channels.value) {
    if (keyword.value && !(item.channelName ?? '').includes(keyword.value)) {
      continue
    }
    const party = item.channelPartyId != null ? partyById.value.get(item.channelPartyId) : undefined
    const parentId = party?.parentId
    const parent = parentId != null ? partyById.value.get(parentId) : undefined
    const key = parent ? String(parent.id) : '__other__'
    const label = parent ? parent.name ?? '' : '其他'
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

/** 承诺兑现率：已兑现 / 总承诺 */
const promiseStats = computed(() => {
  const all = promises.value
  const done = all.filter((item) => item.status === 'fulfilled').length
  return { done, total: all.length }
})
const promiseRateText = computed(() => {
  const { done, total } = promiseStats.value
  return total === 0 ? '—' : `${Math.round((done / total) * 100)}%`
})
const promiseHint = computed(() => {
  const { done, total } = promiseStats.value
  return total === 0 ? '还没有承诺记录' : `${total} 次承诺兑现 ${done} 次`
})

/** 诉讼时效：最早一笔欠款起算日 + 3 年 */
const deadline = computed(() => {
  const dates = (projects.value ?? [])
    .map((item) => item.debtSinceDate)
    .filter((item): item is string => !!item)
    .sort()
  if (dates.length === 0) {
    return undefined
  }
  const start = new Date(dates[0])
  return { start: dates[0], end: new Date(start.getFullYear() + 3, start.getMonth(), start.getDate()) }
})
const deadlineText = computed(() => {
  if (!deadline.value) {
    return '—'
  }
  const end = deadline.value.end
  return `${end.getFullYear()}-${String(end.getMonth() + 1).padStart(2, '0')}`
})
const deadlineHint = computed(() => {
  if (!deadline.value) {
    return '缺欠款起算日，补上就能算'
  }
  const months = Math.max(
    0,
    Math.round((deadline.value.end.getTime() - Date.now()) / (30 * 24 * 3600 * 1000))
  )
  return months > 0 ? `还有 ${months} 个月` : '已过时效，尽快处理'
})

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

/** 账目流水：形成欠款 / 还款 / 通道费 / 留存利润 / 核销减免，按时间排，带余额 */
const ledgerRows = computed(() => {
  const rows: {
    date: string
    type: string
    tone: string
    desc: string
    tag?: string
    amount: number
    balance: number
    noBalance?: boolean
  }[] = []

  for (const project of projects.value) {
    const owed = owedOf(project)
    if (owed > 0 && project.debtSinceDate) {
      rows.push({
        date: project.debtSinceDate,
        type: '形成欠款',
        tone: 'danger',
        desc: project.opportunityName,
        tag: '欠款起算',
        amount: owed,
        balance: 0
      })
    }
  }
  for (const item of overview.value?.repayments ?? []) {
    rows.push({
      date: item.repaidDate,
      type: `还款 · ${item.repayKind === 'offset' ? '项目抵债' : '现金'}`,
      tone: 'success',
      desc: item.remark || item.offsetOpportunityName || '—',
      amount: -Number(item.amount ?? 0),
      balance: 0
    })
  }
  for (const item of overview.value?.fees ?? []) {
    rows.push({
      date: item.occurredDate,
      type: '通道费',
      tone: 'warning',
      desc: item.remark || `${item.collectionPartyName ?? ''}${item.rate ? ` 扣 ${(Number(item.rate) * 100).toFixed(1)}%` : ''}`,
      tag: '单独记，不算进欠款',
      amount: Number(item.amount ?? 0),
      balance: 0,
      noBalance: true
    })
  }
  for (const item of retained.value?.entries ?? []) {
    rows.push({
      date: item.occurredDate,
      type: '留存利润',
      tone: 'primary',
      desc: item.purpose || '项目留存自动计入（不抵扣欠款）',
      amount: item.direction === 'out' ? -Number(item.amount ?? 0) : Number(item.amount ?? 0),
      balance: 0,
      noBalance: true
    })
  }
  for (const item of overview.value?.writeoffs ?? []) {
    rows.push({
      date: item.writeoffDate,
      type: '核销减免',
      tone: 'success',
      desc: item.reason,
      amount: -Number(item.amount ?? 0),
      balance: 0
    })
  }

  rows.sort((a, b) => (a.date < b.date ? -1 : a.date > b.date ? 1 : 0))
  let balance = 0
  for (const row of rows) {
    if (!row.noBalance) {
      balance += row.amount
      row.balance = balance
    }
  }
  return rows.reverse()
})

const topProjects = computed(() =>
  [...projects.value]
    .filter((item) => owedOf(item) > 0)
    .sort((a, b) => owedOf(b) - owedOf(a))
    .slice(0, 3)
)
const restProjectCount = computed(
  () => projects.value.filter((item) => owedOf(item) > 0).length - topProjects.value.length
)

const wayLabel = (way?: string) =>
  ({ call: '电话', wechat: '微信', visit: '上门', letter: '函件', email: '邮件', other: '其他' })[way ?? ''] ??
  way ??
  ''
const resultLabel = (result?: string) =>
  ({ promised: '答应还', paid: '已还', refused: '不认', no_contact: '联系不上', other: '其他' })[
    result ?? ''
  ] ?? ''
const statementStatusText = (status?: string) =>
  ({ draft: '草稿', sent: '已发出', confirmed: '对方已确认', disputed: '有异议' })[status ?? ''] ?? status ?? '—'
const promiseTone = (item: DebtPromise) => {
  if (item.status === 'fulfilled') return 'is-success'
  if (item.status === 'broken') return 'is-danger'
  return ''
}
const promiseSideText = (item: DebtPromise) => {
  if (item.status === 'fulfilled') return `${item.fulfilledDate ?? ''} 已兑现`
  if (item.daysLeft != null) return item.daysLeft >= 0 ? `还有 ${item.daysLeft} 天` : `逾期 ${-item.daysLeft} 天`
  return item.displayStatus ?? ''
}
const ruleLabel = (type?: string) =>
  PARTY_RULE_TYPES.find((item) => item.value === type)?.label ?? type ?? ''
const ruleValueText = (item: PartyRule) => {
  const type = PARTY_RULE_TYPES.find((row) => row.value === item.ruleType)
  if (type?.unit === 'ratio') {
    return `不低于 ${(Number(item.threshold) * 100).toFixed(0)}%`
  }
  return `${formatWan(item.threshold)}`
}

const openProject = (opportunityId: number) => {
  router.push({ path: '/channel/project/detail', query: { id: opportunityId } })
}

// ---------------------------------------------------------------- 还款承诺 / 合作底线

const promiseVisible = ref(false)
const promiseSaving = ref(false)
const promiseForm = reactive({ amount: '', promisedDate: '', contactName: '', remark: '' })

const openPromise = () => {
  promiseForm.amount = ''
  promiseForm.promisedDate = today()
  promiseForm.contactName = ''
  promiseForm.remark = ''
  promiseVisible.value = true
}

const submitPromise = async () => {
  const amount = Number(String(promiseForm.amount).replace(/,/g, ''))
  if (!amount || amount <= 0) {
    message.warning('请填承诺金额')
    return
  }
  promiseSaving.value = true
  try {
    await DebtPromiseApi.create({
      channelPartyId: selectedId.value,
      amount,
      promisedDate: promiseForm.promisedDate,
      contactName: promiseForm.contactName,
      remark: promiseForm.remark
    } as DebtPromise)
    message.success('已登记承诺')
    promiseVisible.value = false
    await reload()
  } finally {
    promiseSaving.value = false
  }
}

const ruleVisible = ref(false)
const ruleSaving = ref(false)
const ruleForm = reactive({
  ruleType: 'agreed_cost_floor' as PartyRule['ruleType'],
  threshold: '',
  remark: ''
})
const ruleUnit = computed(
  () => PARTY_RULE_TYPES.find((item) => item.value === ruleForm.ruleType)?.unit ?? 'amount'
)

const openRule = () => {
  ruleForm.ruleType = 'agreed_cost_floor'
  ruleForm.threshold = ''
  ruleForm.remark = ''
  ruleVisible.value = true
}

const submitRule = async () => {
  const raw = Number(String(ruleForm.threshold).replace(/,/g, ''))
  if (!raw || raw < 0) {
    message.warning('请填大于等于 0 的阈值')
    return
  }
  ruleSaving.value = true
  try {
    await PartyRuleApi.create({
      channelPartyId: selectedId.value,
      ruleType: ruleForm.ruleType,
      threshold: ruleUnit.value === 'ratio' ? raw / 100 : raw,
      enabled: true,
      remark: ruleForm.remark
    })
    message.success('已保存底线规则')
    ruleVisible.value = false
    await reload()
  } finally {
    ruleSaving.value = false
  }
}

// ---------------------------------------------------------------- 还款

const repayVisible = ref(false)
const repaySaving = ref(false)
const repayForm = reactive({
  amount: '',
  repayKind: 'cash' as 'cash' | 'offset',
  offsetOpportunityId: undefined as number | undefined,
  repaidDate: '',
  remark: ''
})

const today = () => {
  const date = new Date()
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

const openRepay = () => {
  repayForm.amount = ''
  repayForm.repayKind = 'cash'
  repayForm.offsetOpportunityId = undefined
  repayForm.repaidDate = today()
  repayForm.remark = ''
  repayVisible.value = true
}

const submitRepay = async () => {
  const amount = Number(String(repayForm.amount).replace(/,/g, ''))
  if (!amount || amount <= 0) {
    message.warning('请填还款金额')
    return
  }
  if (repayForm.repayKind === 'offset' && !repayForm.offsetOpportunityId) {
    message.warning('项目抵债要选抵哪个项目')
    return
  }
  repaySaving.value = true
  try {
    await DebtApi.createRepayment({
      channelPartyId: selectedId.value,
      amount,
      repaidDate: repayForm.repaidDate,
      repayKind: repayForm.repayKind,
      offsetOpportunityId:
        repayForm.repayKind === 'offset' ? repayForm.offsetOpportunityId : undefined,
      remark: repayForm.remark
    })
    message.success('已登记还款')
    repayVisible.value = false
    await reload()
  } finally {
    repaySaving.value = false
  }
}

// ---------------------------------------------------------------- 取数

const load = async () => {
  const channelPartyId = selectedId.value
  const [detail, promiseList, statementList, contactPage, ruleList, retainedLedger] = await Promise.all([
    DebtApi.overview(channelPartyId),
    DebtPromiseApi.list({ channelPartyId }).catch(() => []),
    channelPartyId
      ? StatementApi.list(channelPartyId).catch(() => [])
      : Promise.resolve([] as Statement[]),
    channelPartyId
      ? PartyContactApi.getPartyContactPage({ pageNo: 1, pageSize: 50, partyId: channelPartyId }).catch(() => ({
          list: []
        }))
      : Promise.resolve({ list: [] }),
    channelPartyId ? PartyRuleApi.list(channelPartyId).catch(() => []) : Promise.resolve([]),
    channelPartyId ? DebtApi.retained(channelPartyId).catch(() => undefined) : Promise.resolve(undefined)
  ])
  overview.value = detail
  promises.value = promiseList ?? []
  statements.value = statementList ?? []
  contacts.value = contactPage?.list ?? []
  rules.value = ruleList ?? []
  retained.value = retainedLedger
}

const reload = async () => {
  await load()
}

const select = async (channelPartyId?: number) => {
  selectedId.value = channelPartyId
  await load()
}

const loadStatic = async () => {
  const [partyPage, health] = await Promise.all([
    PartyApi.getPartyPage({ pageNo: 1, pageSize: 200 }).catch(() => ({ list: [] })),
    PartyHealthApi.list().catch(() => [])
  ])
  parties.value = partyPage?.list ?? []
  healthList.value = health ?? []
}

onMounted(async () => {
  try {
    await loadStatic()
    const detail = await DebtApi.overview()
    overview.value = detail
    const first = detail?.channels?.[0]?.channelPartyId
    if (first != null) {
      selectedId.value = first
      await load()
    }
  } finally {
    firstLoading.value = false
  }
})
</script>

<style scoped lang="scss">
.ledger {
  display: grid;
  grid-template-columns: 260px minmax(0, 1fr) 230px;
  gap: 12px;
  align-items: start;
}

@media (max-width: 1280px) {
  .ledger {
    grid-template-columns: 1fr;
  }
}

.ledger__side,
.ledger__rail {
  position: sticky;
  top: 0;
}

.side-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 8px;

  &__total {
    font-size: 12px;
    color: var(--el-color-danger);
  }
}

.side-search {
  margin-bottom: 8px;
}

.side-list {
  max-height: 620px;
  overflow-y: auto;
}

.side-group {
  display: flex;
  justify-content: space-between;
  padding: 8px 4px 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);

  &__owed {
    color: var(--el-color-danger);
  }
}

.side-item {
  display: block;
  width: 100%;
  padding: 8px 10px;
  margin-bottom: 4px;
  text-align: left;
  background: var(--el-fill-color-lighter);
  border: 1px solid transparent;
  border-radius: 8px;
  cursor: pointer;

  &:hover {
    border-color: var(--el-color-primary-light-7);
  }

  &.is-active {
    background: var(--el-color-primary-light-9);
    border-color: var(--el-color-primary-light-5);
  }

  &__row {
    display: flex;
    align-items: baseline;
    justify-content: space-between;
    gap: 8px;
  }

  &__name {
    font-weight: 600;
  }

  &__amount {
    font-variant-numeric: tabular-nums;
    color: var(--el-color-danger);
  }

  &__meta {
    margin-top: 2px;
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }
}

.main-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;

  &__title {
    display: flex;
    align-items: center;
    gap: 10px;

    b {
      font-size: 18px;
    }
  }

  &__parent {
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }

  &__actions {
    display: flex;
    gap: 8px;
  }
}

.stat-cards {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px;
  margin-bottom: 12px;
}

@media (max-width: 900px) {
  .stat-cards {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

.stat-card {
  padding: 10px 12px;
  background: var(--el-fill-color-lighter);
  border-radius: 8px;

  &.is-warn {
    background: var(--el-color-danger-light-9);
  }

  &__label {
    display: block;
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }

  &__value {
    display: block;
    margin-top: 4px;
    font-size: 19px;
    font-variant-numeric: tabular-nums;

    &.is-success {
      color: var(--el-color-success);
    }
  }

  &__hint {
    display: block;
    margin-top: 3px;
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }
}

.health-note {
  padding: 8px 12px;
  margin-bottom: 12px;
  font-size: 13px;
  color: var(--el-text-color-regular);
  background: var(--el-fill-color-lighter);
  border-radius: 8px;
}

.card {
  padding: 12px;
  margin-bottom: 12px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
}

.card-head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 8px;

  &__hint {
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }
}

.triple {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;

  .card {
    margin-bottom: 0;
  }
}

@media (max-width: 900px) {
  .triple {
    grid-template-columns: 1fr;
  }
}

.line {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
  padding: 4px 0;
  font-size: 13px;

  &__main {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &__side {
    flex-shrink: 0;
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }
}

.proj-link {
  color: var(--el-color-primary);
  cursor: pointer;
}

.flow-type {
  &.is-danger {
    color: var(--el-color-danger);
  }

  &.is-success {
    color: var(--el-color-success);
  }

  &.is-warning {
    color: var(--el-color-warning-dark-2);
  }

  &.is-primary {
    color: var(--el-color-primary);
  }
}

.is-primary {
  color: var(--el-color-primary);
}

.muted-line {
  padding: 6px 0;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.is-danger {
  color: var(--el-color-danger);
}

.is-success {
  color: var(--el-color-success);
}

.is-warning {
  color: var(--el-color-warning-dark-2);
}
</style>
