<template>
  <ContentWrap>
    <div class="ledger" :class="{ 'is-single': !hasMultipleChannels }">
      <!-- 左：渠道列表（只有一个渠道时收成标题旁的下拉，把宽度让给账目） -->
      <aside v-if="hasMultipleChannels" class="ledger__side">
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
              <!-- 只有一个渠道时，渠道列表收成这里的一个下拉 -->
              <el-select
                v-if="!hasMultipleChannels"
                :model-value="selectedId"
                size="small"
                class="main-head__picker"
                @change="select"
              >
                <el-option
                  v-for="item in channels"
                  :key="item.channelPartyId ?? 0"
                  :label="item.channelName ?? ''"
                  :value="item.channelPartyId ?? 0"
                />
              </el-select>
              <b v-else>{{ current.channelName }}</b>
              <!-- 健康度说明（为什么是这个等级）收进标签的悬停里，不占正文 -->
              <el-tooltip
                v-if="health"
                :content="healthReason ? `为什么是「${healthLevelLabel}」：${healthReason}` : ''"
                :disabled="!healthReason"
              >
                <el-tag size="small" :type="partyHealthLevel(health.level).type">
                  健康度{{ partyHealthLevel(health.level).label }} {{ health.score }}
                </el-tag>
              </el-tooltip>
              <span v-if="parentName" class="main-head__parent">上级：{{ parentName }}</span>
            </div>
            <div class="main-head__actions">
              <el-dropdown trigger="click" @command="onCollectionCommand">
                <el-button size="small">
                  催款 <Icon icon="ep:arrow-down" class="ml-4px" />
                </el-button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item v-if="canCollectionLog" command="log">
                      <Icon icon="ep:phone" class="mr-4px" /> 记催款
                    </el-dropdown-item>
                    <el-dropdown-item v-if="canCollectionPack" command="pack">
                      生成催款材料包
                    </el-dropdown-item>
                    <el-dropdown-item v-if="canStatement" command="statement">
                      <Icon icon="ep:document" class="mr-4px" /> 生成对账单
                    </el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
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

          <!--
            七期 A-07：净额头 —— 13px 圆角盒内三格 0.5px 竖切线并排
            （还欠净额 / 今年已还 / 三色账龄分布轨），不再是一粉一灰两张内嵌色块卡。
          -->
          <div class="net-band">
            <div class="net-band__cell is-owed">
              <span class="net-band__label">
                <ChIcon name="alert-circle" :size="12" />还欠我们
              </span>
              <b class="net-band__value">{{ formatWan(current.outstandingAmount) }}</b>
              <span v-if="stuckCount > 0" class="net-band__hint is-danger">
                卡住 {{ stuckCount }} 笔<template v-if="maxStuckDays > 0"> · 最长 {{ maxStuckDays }} 天</template>
              </span>
            </div>
            <div class="net-band__cell is-repaid">
              <span class="net-band__label">
                <ChIcon name="check" :size="12" />今年已还
              </span>
              <b class="net-band__value is-success">{{ formatWan(current.repaidAmount) }}</b>
              <span class="net-band__hint">
                现金 {{ formatWan(current.cashRepaidAmount) }} · 项目抵债
                {{ formatWan(current.offsetRepaidAmount) }}
              </span>
            </div>
            <div class="net-band__cell is-aging">
              <span class="net-band__label">
                <ChIcon name="clock" :size="12" />账龄分布
              </span>
              <span class="net-band__aging-text">{{ agingSummary.text }}</span>
              <div class="net-band__rail" :title="agingSummary.title">
                <i class="is-lt30" :style="{ width: `${agingSummary.lt30}%` }"></i>
                <i class="is-mid" :style="{ width: `${agingSummary.mid}%` }"></i>
                <i class="is-old" :style="{ width: `${agingSummary.old}%` }"></i>
              </div>
              <div class="net-band__legend">
                <span><i class="is-lt30"></i>30 天内 {{ agingSummary.lt30 }}%</span>
                <span><i class="is-mid"></i>31-90 天 {{ agingSummary.mid }}%</span>
                <span><i class="is-old"></i>90 天以上 {{ agingSummary.old }}%</span>
              </div>
            </div>
          </div>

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

            <el-table v-if="ledgerTab === 'flow'" :data="ledgerRows" class="ch-table" size="small">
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

            <el-table v-else :data="projects" class="ch-table" size="small">
              <el-table-column label="项目" min-width="200">
                <template #default="{ row }">
                  <span class="proj-link" @click="openProject(row.opportunityId)">
                    {{ row.opportunityName }}
                  </span>
                </template>
              </el-table-column>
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

          <!-- 往来：还款承诺 / 催款 / 对账单 混排，按时间倒序 -->
          <div class="card">
            <div class="card-head">
              <b>往来</b>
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
            <div v-if="timeline.length === 0" class="muted-line">还没有往来记录</div>
            <div v-for="item in timeline" :key="item.key" class="line">
              <span class="line__main">
                <span class="line__date">{{ formatDay(item.date) }}</span>
                <el-tag size="small" :type="item.tagType" class="ml-6px">{{ item.kindLabel }}</el-tag>
                <span class="ml-6px">{{ item.main }}</span>
              </span>
              <span class="line__side" :class="item.sideTone">{{ item.side }}</span>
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
              v-hasPermi="['channel:party-rule:query']"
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
      </aside>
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
import ChIcon from '../components/ChIcon.vue'
import { generateUUID } from '@/utils'
import { DebtApi, DebtOverview, DebtSummary, DebtProject } from '@/api/channel/debt'
import { DebtPromiseApi, DebtPromise, debtPromiseStatusLabel } from '@/api/channel/debtpromise'
import { StatementApi, Statement } from '@/api/channel/statement'
import { PartyApi, Party } from '@/api/channel/party'
import { PartyContactApi, PartyContact } from '@/api/channel/partycontact'
import { PartyRuleApi, PartyRule, PARTY_RULE_TYPES } from '@/api/channel/partyrule'
import { PartyHealthApi, partyHealthLevel, PartyHealth } from '@/api/channel/partyhealth'
import { checkPermi } from '@/utils/permission'
import CollectionLogDialog from '../debt/CollectionLogDialog.vue'
import CollectionPackDrawer from '../debt/CollectionPackDrawer.vue'
import StatementDrawer from '../debt/StatementDrawer.vue'
import PartyContactForm from '../partycontact/PartyContactForm.vue'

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

const firstLoading = ref(true)
const overview = ref<DebtOverview>()
const selectedId = ref<number>()
const keyword = ref('')
const ledgerTab = ref<'flow' | 'project'>('project')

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

/**
 * 七期 A-07：账龄分布轨（30 天内 / 31-90 天 / 90 天以上）。
 *
 * 数据来源用后端已经算好的 projects[].debtSinceDate（欠款起算日）：
 *   - 起算日为空的项目归到「90 天以上」的最老一档（钱早就该还了，一直没登记起算日，
 *     账龄只会更老不会更新，放最老档对催款最安全，也不会让它凭空消失）；
 *   - 三档权重按「还欠金额」算，同一渠道里相加是 100%。
 * 全部为 0 时三档都取 0，轨道留浅槽，不出现 NaN 宽度。
 */
const agingSummary = computed(() => {
  const DAY = 24 * 3600 * 1000
  let lt30 = 0
  let mid = 0
  let old = 0
  for (const project of projects.value) {
    const owed = owedOf(project)
    if (owed <= 0) continue
    const since = project.debtSinceDate ? new Date(project.debtSinceDate).getTime() : NaN
    const days = Number.isFinite(since) ? Math.max(0, Math.floor((Date.now() - since) / DAY)) : 999
    if (days <= 30) lt30 += owed
    else if (days <= 90) mid += owed
    else old += owed
  }
  const total = lt30 + mid + old
  const pctOf = (value: number) => (total > 0 ? Math.round((value / total) * 100) : 0)
  const lt30Pct = pctOf(lt30)
  const midPct = pctOf(mid)
  // 尾差给最老一档，三段加起来必定 100%
  const oldPct = total > 0 ? 100 - lt30Pct - midPct : 0
  return {
    lt30: lt30Pct,
    mid: midPct,
    old: oldPct,
    text: total > 0 ? `最久 ${oldPct}% 已超 90 天` : '暂无可分档欠款',
    title: `30 天内 ${formatWan(lt30)} · 31-90 天 ${formatWan(mid)} · 90 天以上 ${formatWan(old)}`
  }
})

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

/** 往来时间线：还款承诺 / 催款 / 对账单混排，按时间倒序 */
const timeline = computed(() => {
  const rows: {
    key: string
    date: string
    kindLabel: string
    tagType: 'primary' | 'warning' | 'info'
    main: string
    side: string
    sideTone?: string
  }[] = []
  for (const item of promises.value) {
    rows.push({
      key: `promise-${item.id}`,
      date: item.promisedDate ?? '',
      kindLabel: '承诺',
      tagType: 'primary',
      main: `承诺 ${formatWan(item.amount)}`,
      side: promiseSideText(item),
      sideTone: promiseTone(item)
    })
  }
  for (const item of collectionLogs.value) {
    rows.push({
      key: `log-${item.id}`,
      date: item.logDate ?? '',
      kindLabel: '催款',
      tagType: 'warning',
      main: `${wayLabel(item.way)}${item.contactName ? ' · ' + item.contactName : ''}`,
      side: item.nextAction || resultLabel(item.result)
    })
  }
  for (const item of statements.value) {
    rows.push({
      key: `statement-${item.id}`,
      date: item.asOfDate ?? '',
      kindLabel: '对账单',
      tagType: 'info',
      main: item.totalOwed != null ? `对账单（${formatWan(item.totalOwed)}）` : '对账单',
      side: statementStatusText(item.status)
    })
  }
  return rows.sort((a, b) => (a.date < b.date ? 1 : a.date > b.date ? -1 : 0))
})

/** 业务日期只到天：今年 MM-DD、跨年 YYYY-MM-DD（同 formatDateTime 的年份口径，不带无意义的 00:00） */
const formatDay = (value?: string | null) => {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  const pad = (n: number) => String(n).padStart(2, '0')
  const md = `${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
  return date.getFullYear() === new Date().getFullYear() ? md : `${date.getFullYear()}-${md}`
}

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
  // 没有剩余天数（承诺日都填了但算不出、或后端只给了状态）时，别再露出 open / partial 这类英文码
  if (item.displayStatus === 'overdue') return '已逾期'
  return debtPromiseStatusLabel(item.displayStatus ?? item.status)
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
  remark: '',
  // 四期（B-4）：还款登记必须带幂等键，打开表单时生成一次，重试复用
  requestKey: ''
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
  repayForm.requestKey = 'debt-' + generateUUID()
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
      remark: repayForm.remark,
      requestKey: repayForm.requestKey
    })
    message.success('已登记还款')
    repayVisible.value = false
    await reload()
  } finally {
    repaySaving.value = false
  }
}

// ---------------------------------------------------------------- 取数

/**
 * 四期（W-5）：请求序号。
 *
 * <p>快速切渠道时，先发的请求可能后返回，把新渠道的账目覆盖成旧渠道的——
 * 侧栏高亮是 B，右边却是 A 的账。每次 load 递增序号，返回时不是最新一次就直接丢弃。
 */
let loadSeq = 0

const load = async () => {
  const seq = ++loadSeq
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
  // 不是最后一次请求的结果就丢掉（切渠道 / 刷新时都会走到这里）
  if (seq !== loadSeq) return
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

/* 只有一个渠道：左侧列表收成标题旁的下拉，把宽度让给账目 */
.ledger.is-single {
  grid-template-columns: minmax(0, 1fr) 230px;
}

@media (max-width: 1280px) {
  .ledger,
  .ledger.is-single {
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

  &__picker {
    width: 220px;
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

/* 七期 A-07：净额头（三格 0.5px 竖切线） */
.net-band {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  margin-bottom: 12px;
  background: var(--ap-bg-card, var(--el-bg-color));
  border: 0.5px solid var(--ap-line, var(--el-border-color-lighter));
  border-radius: var(--ap-r-group, 13px);
}

.net-band__cell {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
  padding: 12px 16px;
}

.net-band__cell + .net-band__cell::before {
  position: absolute;
  top: 10px;
  bottom: 10px;
  left: 0;
  width: 0.5px;
  content: '';
  background: var(--ap-line-soft, var(--el-border-color-lighter));
}

.net-band__label {
  display: inline-flex;
  gap: 5px;
  align-items: center;
  font-size: 12px;
  color: var(--ap-ink-2, var(--el-text-color-secondary));
}

.net-band__cell.is-owed .net-band__label {
  color: var(--ap-ruby, var(--el-color-danger));
}

.net-band__value {
  overflow: hidden;
  font-family: var(--ap-font-num, inherit);
  font-size: 22px;
  font-weight: 500;
  line-height: 1.2;
  color: var(--ap-ink-1, var(--el-text-color-primary));
  font-variant-numeric: tabular-nums;
  text-overflow: ellipsis;
  white-space: nowrap;

  &.is-success {
    color: var(--ap-emerald, var(--el-color-success));
  }
}

.net-band__cell.is-owed .net-band__value {
  color: var(--ap-ruby, var(--el-color-danger));
}

.net-band__hint {
  overflow: hidden;
  font-size: 11.5px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
  text-overflow: ellipsis;
  white-space: nowrap;

  &.is-danger {
    color: var(--ap-ruby, var(--el-color-danger));
  }
}

.net-band__aging-text {
  font-family: var(--ap-font-num, inherit);
  font-size: 15px;
  font-weight: 500;
  color: var(--ap-ink-1, var(--el-text-color-primary));
}

/* 三色圆角账龄分布轨：30 天内绿 / 31-90 天琥珀 / 90 天以上红 */
.net-band__rail {
  display: flex;
  gap: 1.5px;
  height: 6px;
  margin-top: 4px;
  overflow: hidden;
  border-radius: 3px;
}

.net-band__rail i,
.net-band__legend i {
  display: block;
  height: 100%;
}

.net-band__rail i {
  border-radius: 3px;
}

.net-band__rail .is-lt30,
.net-band__legend .is-lt30,
.net-band__legend i.is-lt30 {
  background: var(--ap-emerald, var(--el-color-success));
}

.net-band__rail .is-mid,
.net-band__legend i.is-mid {
  background: var(--ap-amber, var(--el-color-warning));
}

.net-band__rail .is-old,
.net-band__legend i.is-old {
  background: var(--ap-ruby, var(--el-color-danger));
}

.net-band__legend {
  display: flex;
  gap: 10px;
  font-size: 10.5px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
}

.net-band__legend span {
  display: inline-flex;
  gap: 4px;
  align-items: center;
}

.net-band__legend i {
  width: 6px;
  height: 6px;
  border-radius: 2px;
}

@media (max-width: 900px) {
  .net-band {
    grid-template-columns: 1fr;
  }

  .net-band__cell + .net-band__cell::before {
    top: 0;
    right: 12px;
    bottom: auto;
    left: 12px;
    width: auto;
    height: 0.5px;
  }
}

/* 缺欠款起算日等黄色提示 */
.tip-warn {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px 12px;
  margin-bottom: 12px;
  font-size: 13px;
  color: var(--el-color-warning-dark-2);
  background: var(--el-color-warning-light-9);
  border-radius: 8px;
}

.tip-warn__icon {
  color: var(--el-color-warning);
}

.tip-warn__list {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  max-height: 260px;
  overflow-y: auto;
}

.tip-warn__item {
  justify-content: flex-start;
  margin-left: 0;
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

  &__date {
    font-variant-numeric: tabular-nums;
    color: var(--el-text-color-secondary);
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
