<template>
  <ContentWrap v-if="noAccess">
    <el-empty description="你没有查看这一单的权限，或这一单已被删除">
      <el-button type="primary" @click="router.push('/channel/project')">回项目看板</el-button>
    </el-empty>
  </ContentWrap>
  <ContentWrap v-else v-loading="loading">
    <!-- 顶部导航：面包屑已在壳层顶栏统一显示，这里不再重复 -->
    <div class="detail-crumb">
      <ProjectDetailNav
        :position="navPosition"
        :prev-name="navList[navIndex - 1]?.name"
        :next-name="navList[navIndex + 1]?.name"
        :has-prev="hasPrev"
        :has-next="hasNext"
        @prev="goPrev"
        @next="goNext"
      />
    </div>

    <!-- 标题：项目名 + 渠道 · 客户 -->
    <div class="detail-head">
      <div class="detail-head__main">
        <b class="detail-title">{{ opp?.name }}</b>
        <span v-if="canPresales" class="detail-sub">
          {{ channelName }}<template v-if="customerName"> · {{ customerName }}</template>
        </span>
        <!-- E-10：渠道历史合作体质，谈单报价那一刻心里有底 -->
        <ChannelCooperationBody v-if="canPresales && channelPartyId" :channel-id="channelPartyId" />
      </div>
      <!-- P-06：常用动作上移到标题行（内嵌详情的重复按钮行已隐藏），加一枚显性的「拖入拆卡」虚线胶囊 -->
      <div class="detail-head__ops">
        <el-tag v-if="stageLabelText && canPresales" size="small" type="info">{{
          stageLabelText
        }}</el-tag>
        <el-button
          v-if="canWriteCommercial"
          size="small"
          type="primary"
          v-hasPermi="['channel:follow-up:create']"
          @click="openFollowUp"
        >
          <Icon icon="ep:edit-pen" class="mr-4px" /> 记跟进
        </el-button>
        <el-button
          v-if="canRegisterReceipt"
          size="small"
          v-hasPermi="['channel:receipt:create']"
          @click="openReceipt"
        >
          <Icon icon="ep:money" class="mr-4px" /> 登记到账
        </el-button>
        <el-dropdown v-if="canSecret" trigger="click" @command="onHeadAction">
          <el-button size="small">更多<Icon icon="ep:arrow-down" class="ml-4px" /></el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="price">价格与凭证</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
        <button
          v-if="canDropInbox"
          type="button"
          class="detail-drop"
          title="点此处选文件，或把合同 / 水单直接拖进页面"
          @click="pickFiles"
        >
          <Icon icon="ep:upload-filled" :size="13" /> 拖入或点选合同 / 银行回单，自动识别
        </button>
        <input
          ref="fileInputRef"
          type="file"
          multiple
          class="detail-drop__input"
          @change="onFilePicked"
        />
      </div>
    </div>

    <!-- 阶段条：谈 · 签 · 交付 · 收 -->
    <div class="stage-bars">
      <div v-for="step in visibleStages" :key="step.key" class="stage-bar">
        <div class="stage-bar__track" :class="'is-' + step.state"></div>
        <div class="stage-bar__text">
          <b>{{ step.label }}</b>
          <span>· {{ step.text }}</span>
        </div>
      </div>
    </div>

    <!-- 钱：白底细边框一条指标带，格间 1px 竖线分隔；缺约定价 / 成本价时给一枚淡蓝虚线「+ 补齐」 -->
    <div
      v-if="canPresales || canContract || canSecret"
      class="money-strip"
      :class="{ cd: isLiquid }"
      :data-glass="isLiquid ? 'card' : undefined"
    >
      <div v-if="canPresales" class="money-strip__cell">
        <span class="money-strip__label">客户预算</span>
        <b class="money-strip__value">{{ formatWan(amounts?.customerBudget) }}</b>
      </div>
      <div v-if="canSecret" class="money-strip__cell">
        <span class="money-strip__label">约定价</span>
        <MoneyQuickFix
          v-if="opp && opp.agreedPrice == null"
          label="约定价"
          :current="opp.agreedPrice"
          :saving="priceSaving"
          compact
          @save="(value) => savePrice('agreedPrice', value)"
        />
        <b v-else class="money-strip__value">{{ formatWan(opp?.agreedPrice) }}</b>
        <span v-if="evidenceCount > 0" class="money-strip__hint is-success">有凭证</span>
      </div>
      <div v-if="canSecret" class="money-strip__cell">
        <span class="money-strip__label">成本价</span>
        <MoneyQuickFix
          v-if="opp && opp.costPrice == null"
          label="成本价"
          :current="opp.costPrice"
          :saving="priceSaving"
          compact
          @save="(value) => savePrice('costPrice', value)"
        />
        <b v-else class="money-strip__value">{{ formatWan(opp?.costPrice) }}</b>
      </div>
      <!-- F-27：本方合同未签前，金额区不能显示成 0（会让「已收 0」看着像真的收了 0），统一显示「—/未签」 -->
      <div v-if="canContract" class="money-strip__cell">
        <span class="money-strip__label">本方合同</span>
        <template v-if="ownContractSigned && ownContractAmountKnown">
          <b class="money-strip__value">{{ formatWan(amounts?.ownContractAmount) }}</b>
          <span v-if="pendingContractCount > 0" class="money-strip__hint"
            >另待签 {{ pendingContractCount }} 份</span
          >
        </template>
        <template v-else-if="ownContractSigned">
          <b class="money-strip__value">—</b>
          <span class="money-strip__hint is-warning">已签·缺金额</span>
        </template>
        <template v-else>
          <b class="money-strip__value">—</b>
          <span class="money-strip__hint">
            {{ pendingContractCount > 0 ? `待签 ${pendingContractCount} 份` : '未签' }}
          </span>
        </template>
      </div>
      <div v-if="canContract" class="money-strip__cell">
        <span class="money-strip__label">已开票</span>
        <b v-if="ownContractSigned && ownContractAmountKnown" class="money-strip__value">{{
          formatWan(amounts?.invoicedAmount)
        }}</b>
        <b v-else class="money-strip__value">—</b>
      </div>
      <div v-if="canContract" class="money-strip__cell">
        <span class="money-strip__label">已收</span>
        <!-- 合同未签 / 缺金额时不给成功绿；金额为 0 也不给绿，避免「已收 0」被读成真的到了 0 元 -->
        <b
          v-if="ownContractSigned && ownContractAmountKnown"
          class="money-strip__value"
          :class="{ 'is-success': receivedPositive }"
          >{{ formatWan(amounts?.receivedAmount) }}</b
        >
        <b v-else class="money-strip__value">—</b>
      </div>
      <div
        v-if="canContract"
        class="money-strip__cell"
        :class="{
          'is-warn':
            ownContractSigned && ownContractAmountKnown && Number(amounts?.unpaidAmount) > 0
        }"
      >
        <span class="money-strip__label">还欠</span>
        <b v-if="ownContractSigned && ownContractAmountKnown" class="money-strip__value">{{
          formatWan(amounts?.unpaidAmount)
        }}</b>
        <b v-else class="money-strip__value">—</b>
        <span
          v-if="ownContractSigned && ownContractAmountKnown && Number(amounts?.overdueAmount) > 0"
          class="money-strip__hint is-danger"
        >
          逾期 {{ formatWan(amounts?.overdueAmount) }}
        </span>
      </div>
      <div v-if="canContract && Number(amounts?.deductedAmount) > 0" class="money-strip__cell">
        <span class="money-strip__label">已批扣减</span>
        <b class="money-strip__value">{{ formatWan(amounts?.deductedAmount) }}</b>
      </div>
    </div>

    <!--
      E-41：钱对不齐时一句话说清——开票比合同多出来的、已收比开票多出来的、逾期占比过高，
      直接在金额带下面点明「差在哪一类钱」，比让人自己拿计算器比三列数字可信。
    -->
    <div v-if="moneyBalance" class="money-balance" :class="`is-${moneyBalance.tone}`">
      <span class="money-balance__label">{{ moneyBalance.label }}</span>
      <span class="money-balance__text">{{ moneyBalance.text }}</span>
    </div>

    <!-- E-21：金额体检——把这一单钱上的毛病排一排，点一下直接去处理 -->
    <ProjectMoneyAnomalyStrip
      v-if="canContract || canSecret"
      :input="anomalyInput"
      @action="onAnomalyAction"
    />

    <!-- 一页到底：谈 / 签 / 收 / 记录 直接复用商机详情（inline 形态，不弹抽屉） -->
    <!-- 四期：三块常驻面板（拿单卡 / 损益 / 成员产出）已移入详情页签内，不再压在这里 -->
    <div class="detail-body" :class="{ cd: isLiquid }" :data-glass="isLiquid ? 'card' : undefined">
      <OpportunityDetailDrawer
        ref="bodyRef"
        inline
        compact
        :inline-id="opp?.id ? id : undefined"
        :nav-list="navList"
        @changed="reload"
        @close="closeBody"
      />
    </div>

    <!-- E-07：整页拖入文件自动拆卡。松手先上传，再交给收件 API 拆成待确认卡片 -->
    <ProjectDropOverlay :active="dragging" :count="fileCount" :max-files="maxFiles" />
  </ContentWrap>
</template>

<script setup lang="ts">
import { checkPermi } from '@/utils/permission'
import { useChannelPerm } from '../components/useChannelPerm'
import { useUiEdition } from '@/hooks/web/useUiEdition'
import { useAgentContext } from '../components/agent/useAgentContext'
import { ElMessage } from 'element-plus'
import { formatWan } from '../components/useChannelFormat'
import { DICT_TYPE, getStrDictOptions } from '@/utils/dict'
import OpportunityDetailDrawer from '../opportunity/OpportunityDetailDrawer.vue'
import ProjectDropOverlay from './ProjectDropOverlay.vue'
import ProjectMoneyAnomalyStrip from './ProjectMoneyAnomalyStrip.vue'
import ChannelCooperationBody from '../components/ChannelCooperationBody.vue'
import ProjectDetailNav from './ProjectDetailNav.vue'
import MoneyQuickFix from './MoneyQuickFix.vue'
import { useProjectStages, STAGE_FALLBACK_LABELS } from './useProjectStages'
import { useProjectMoneyStrip } from './useProjectMoneyStrip'
import { useGlobalDropzone } from './useGlobalDropzone'
import { uploadChannelFile, serializeFileIds, parseFileIds } from '../components/useChannelFiles'
import { OpportunityApi } from '@/api/channel/opportunity'
import { useProjectDetailData } from './useProjectDetailData'
import { InboxApi } from '@/api/channel/inbox'

/**
 * 项目详情：从线索到收完钱一页到底。
 *
 * 顶上把「谈 / 签 / 交付 / 收」四步的状态和六项关键金额摊开，下面直接复用商机详情的内容
 * （inline 形态，不弹抽屉），所以商机、合同、交付、应收的明细都在同一页里。
 */
defineOptions({ name: 'ChannelProjectDetail' })

const { openAgent, setActiveRecord } = useAgentContext()

const { canSecret, canPresales, canContract } = useChannelPerm()
const { isLiquid } = useUiEdition()

const route = useRoute()
const router = useRouter()

/** 内嵌的商机详情（用来从别的页面跳进来时直接落到某个页签 / 弹某个表单） */
const bodyRef = ref()

const id = computed(() => Number(route.query.id))
const {
  loading,
  noAccess,
  opp,
  amounts,
  chain,
  chainFailed,
  projectStatus,
  channelName,
  channelPartyId,
  customerName,
  evidenceCount,
  navList,
  milestones,
  load,
  loadNav,
  reload,
  applyJump
} = useProjectDetailData({ id, route, bodyRef })

/**
 * F-14：标题行「记跟进 / 登记到账」要看本单行级可写许可位，而不是只看全局权限——
 * 商务兼实施被派到同事的单（DELIVERY_ONLY）或只是 read 协作者时，点下去会被后端写守卫 403。
 * 字段优先用后端下发的 canEditCommercial（已按本单写权限计算），取不到时退回关系判定。
 */
const canWriteCommercial = computed(() => {
  const backend = (opp.value as any)?.canWriteCommercial
  if (typeof backend === 'boolean') {
    return backend
  }
  if (typeof opp.value?.canEditCommercial === 'boolean') {
    return opp.value.canEditCommercial
  }
  return opp.value?.relation !== 'DELIVERY_ONLY' && opp.value?.relation !== 'FINANCE'
})
/**
 * F-14：把纯财务的「登记到账」入口恢复回来——财务关系（FINANCE）登记到账是本职，
 * 后端 lockOpportunity 对 FINANCE 放行。纯交付协助 / read 协作者仍不亮。
 */
const canRegisterReceipt = computed(
  () =>
    (canWriteCommercial.value || (opp.value as any)?.canWriteFinance === true) &&
    checkPermi(['channel:receipt:create'])
)

const navIndex = computed(() => navList.value.findIndex((item) => item.id === id.value))
const hasPrev = computed(() => navIndex.value > 0)
const hasNext = computed(() => navIndex.value >= 0 && navIndex.value < navList.value.length - 1)

/** 第 i / N 单：只在看板带过来的列表上下文里显示 */
const navPosition = computed(() =>
  navList.value.length > 1 && navIndex.value >= 0
    ? { index: navIndex.value, total: navList.value.length }
    : null
)

// ---------------------------------------------------------------- E-18 顶栏快切 + 金额就地补

/** Alt + ← / → 切上下单：在输入框里不响应，避免和选择文字冲突 */
const onDetailKeydown = (event: KeyboardEvent) => {
  if (!event.altKey || (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight')) return
  const target = event.target as HTMLElement | null
  if (target && ['INPUT', 'TEXTAREA'].includes(target.tagName)) return
  event.preventDefault()
  if (event.key === 'ArrowLeft') goPrev()
  else goNext()
}

/** 就地补底价：只提交这两格，不把整张商机表单回传（避免旧值覆盖别处刚改的字段） */
const priceSaving = ref(false)
const savePrice = async (field: 'agreedPrice' | 'costPrice', value: number) => {
  const current = opp.value
  if (!current?.id || current.lockVersion == null) {
    ElMessage.warning('商机还没加载好，请稍后再试')
    return
  }
  priceSaving.value = true
  try {
    await OpportunityApi.updatePrices({
      id: current.id,
      lockVersion: current.lockVersion,
      costPrice: field === 'costPrice' ? value : Number(current.costPrice ?? 0) || null,
      agreedPrice: field === 'agreedPrice' ? value : Number(current.agreedPrice ?? 0) || null
    })
    ElMessage.success(`已补${field === 'costPrice' ? '成本价' : '约定价'}`)
    await load()
  } catch {
    ElMessage.error('没保存上，可能是别处刚改过这一单，刷新后再试')
  } finally {
    priceSaving.value = false
  }
}

const goPrev = () => {
  const target = navList.value[navIndex.value - 1]
  if (target) {
    router.push({ path: '/channel/project/detail', query: { id: target.id } })
  }
}
const goNext = () => {
  const target = navList.value[navIndex.value + 1]
  if (target) {
    router.push({ path: '/channel/project/detail', query: { id: target.id } })
  }
}

const stageLabel = computed(
  () =>
    getStrDictOptions(DICT_TYPE.CHANNEL_OPPORTUNITY_STAGE).find(
      (item) => item.value === opp.value?.stage
    )?.label ?? ''
)

const stageLabelText = computed(
  () => stageLabel.value || STAGE_FALLBACK_LABELS[String(opp.value?.stage ?? '')] || '推进中'
)

const pendingContractCount = computed(() => Number(chain.value?.pendingContractCount ?? 0))
/** 本方合同是否已签（按已签合同份数判断，不看金额是否填了） */
const ownContractSigned = computed(() => Number(chain.value?.signedContractCount ?? 0) > 0)
/** 已签本方合同是否已填金额：已签但金额为空 → 显示「已签·缺金额」，不把缺金额当 0 */
const ownContractAmountKnown = computed(() => amounts.value?.ownContractAmount != null)
/** 已收是否为正：只有真的收到了钱才给成功绿，0 元不给绿 */
const receivedPositive = computed(() => Number(amounts.value?.receivedAmount ?? 0) > 0)

const { visibleStages } = useProjectStages({
  opp,
  chain,
  chainFailed,
  amounts,
  projectStatus,
  milestones,
  pendingContractCount,
  stageLabelText,
  canPresales,
  canContract
})

// ---------------------------------------------------------------- E-07 整页拖入拆卡

const canDropInbox = computed(() => checkPermi(['channel:inbox:create']))

/**
 * 拖进来之后：逐个上传 → 拼成 fileIds → 调收件 submit。
 * 后端会按内容拆出「跟进 / 交付修改 / 查账 / 开票」四类卡片，写账本仍要人工点「确认入库」。
 * 拆完自动打开助手抽屉的待确认列表，让用户当场核对；这里不替他点确认。
 */
const handleDroppedFiles = async (files: File[]) => {
  const loadingRef = ElMessage({
    message: `正在读取 ${files.length} 个文件…`,
    type: 'info',
    duration: 0,
    showClose: false
  })
  try {
    const ids: number[] = []
    const failed: string[] = []
    for (const file of files) {
      try {
        const item = await uploadChannelFile(file)
        if (item) ids.push(item.id)
        else failed.push(file.name)
      } catch {
        failed.push(file.name)
      }
    }
    if (!ids.length) {
      ElMessage.error('文件都没能上传，可能是格式或网络问题')
      return
    }
    const result = await InboxApi.submit({
      fileIds: serializeFileIds([...parseFileIds(null), ...ids].slice(0, maxFiles)),
      rawText: `来自项目「${opp.value?.name ?? ''}」拖入的 ${files.length} 个文件`,
      sourceChannel: 'web'
    })
    const cardCount = result?.cards?.length ?? 0
    if (result?.degraded && cardCount <= 1) {
      ElMessage.warning('没认出具体事项，已按原文收下，可在待确认里手工核对')
    } else {
      ElMessage.success(`拆出 ${cardCount} 件事，请在待确认卡片里核对后入库`)
    }
    if (failed.length) {
      ElMessage.warning(`有 ${failed.length} 个文件没上传成功：${failed.join('、')}`)
    }
    // 打开助手，用户当场确认；不自动入库是铁律
    openAgent('我刚把文件拖进了这个项目，帮我把拆出来的事项列出来')
  } catch {
    ElMessage.error('读取文件失败，稍后再试')
  } finally {
    loadingRef.close()
  }
}

/** 拆完卡片后助手抽屉会盖在商机详情上，关掉抽屉时回到项目详情本身 */
// ---------------------------------------------------------------- E-41 钱对不齐说明

/**
 * 三列钱（合同 / 已开票 / 已收）之间最常见的三种对不齐：
 *  ① 已开票 > 合同：多开的票要么退，要么补合同；
 *  ② 已收 > 已开票：有到账没开票（先收后票），报税与对账时要有说明；
 *  ③ 逾期占比 > 30%：这单回款结构偏坏，催收优先级要提上来。
 * 都正常时不出这一行（不占版面）。
 */
const { moneyBalance, anomalyInput } = useProjectMoneyStrip({
  amounts,
  opp,
  ownContractSigned,
  ownContractAmountKnown
})

/** 点体检胶囊：财务类去回款台账对应筛选，价格类就地补 */
const onAnomalyAction = (
  action:
    | 'ledger-overdue'
    | 'ledger-invoiced'
    | 'collect'
    | 'fix-agreed'
    | 'fix-cost'
    | 'plan-receivable'
) => {
  if (action === 'ledger-overdue') {
    router.push({ path: '/channel/finance', query: { tab: 'receivable-ledger', focus: 'overdue' } })
  } else if (action === 'ledger-invoiced') {
    router.push({
      path: '/channel/finance',
      query: { tab: 'receivable-ledger', focus: 'invoiced_not_received' }
    })
  } else if (action === 'plan-receivable' || action === 'collect') {
    // 打开商机详情的「收」分组（内嵌详情自己的 open 会按 tab 落到收/合同）
    bodyRef.value?.open?.({ id: id.value, name: opp.value?.name }, 'receivable')
  } else if (action === 'fix-agreed' || action === 'fix-cost') {
    // 价格类：与商机详情里「补齐」同一个入口（价格与凭证抽屉），保存后回来自动刷新
    bodyRef.value?.openPriceEvidence?.()
  }
}

// ---------------------------------------------------------------- P-06 抬头动作

const fileInputRef = ref<HTMLInputElement>()

/** 记跟进 / 登记到账：转给内嵌的商机详情（它持有表单与校验）；跨单无写权限时静默不发 */
const openFollowUp = () => canWriteCommercial.value && bodyRef.value?.openFollowUp?.()
const openReceipt = () => canRegisterReceipt.value && bodyRef.value?.openReceipt?.()
/** 更多 → 价格与凭证 */
const onHeadAction = (command: string) => {
  if (command === 'price') bodyRef.value?.openPriceEvidence?.()
}

/** 显性拆卡入口：点选文件走与拖拽完全同一条链路（上传 → 收件拆卡 → 打开待确认） */
const pickFiles = () => fileInputRef.value?.click()
const onFilePicked = async (event: Event) => {
  const input = event.target as HTMLInputElement
  const files = Array.from(input.files ?? []).slice(0, maxFiles)
  input.value = ''
  if (files.length) await handleDroppedFiles(files)
}

const closeBody = () => {
  bodyRef.value?.close?.()
}

const { dragging, fileCount, maxFiles, onDragEnter, onDragOver, onDragLeave, onDrop } =
  useGlobalDropzone({
    enabled: () => canDropInbox.value && !!id.value,
    maxFiles: 5,
    onDrop: handleDroppedFiles
  })

onMounted(async () => {
  // 没带 ?id= 直接打开（旧书签、菜单直链）时不渲染一张全是「—」的空壳，回到项目看板
  if (!id.value) {
    router.replace('/channel/project')
    return
  }
  window.addEventListener('keydown', onDetailKeydown)
  await load()
  loadNav()
  await applyJump()
  if (canDropInbox.value) {
    window.addEventListener('dragenter', onDragEnter)
    window.addEventListener('dragover', onDragOver)
    window.addEventListener('dragleave', onDragLeave)
    window.addEventListener('drop', onDrop)
  }
})
onBeforeUnmount(() => {
  window.removeEventListener('keydown', onDetailKeydown)
  window.removeEventListener('dragenter', onDragEnter)
  window.removeEventListener('dragover', onDragOver)
  window.removeEventListener('dragleave', onDragLeave)
  window.removeEventListener('drop', onDrop)
  // E-33：离开这一单就清掉「当前页」，命令台不再给出这一单的上下文动作
  setActiveRecord(null)
})

// E-33：告诉命令台「现在在看哪一单」
watch(
  () => opp.value?.id,
  (value) => setActiveRecord(value ? { id: value, name: opp.value?.name } : null)
)
</script>

<style scoped lang="scss" src="./detail.scss"></style>
