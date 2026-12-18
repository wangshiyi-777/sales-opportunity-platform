<template>
  <FormDrawer
    v-model="dialogVisible"
    :title="dialogTitle"
    :subtitle="formType === 'create' ? readinessText : ''"
    width="600"
    :loading="formLoading"
    footer-hint="记不清的可以留空，后面随时补"
    confirm-text="保存"
    @confirm="submitForm"
    @closed="onClosed"
  >
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="formLoading"
      class="opp-form"
    >
      <!-- ① 项目归属与合作主渠道（新建时选渠道；编辑时阶段只读展示） -->
      <section
        class="ap-form-group"
        :class="{ 'is-focused-group': focusKey === 'channel', 'ap-inset-mode': isApple }"
      >
        <div class="ap-form-group__title">
          <ChIcon name="building" :size="13" />
          <span>项目归属与合作主渠道</span>
          <span v-if="formType === 'create'" class="ap-form-group__hint">
            <ChBadge
              tone="cobalt"
              icon="ring"
              :progress="formData.primaryChannelPartyId ? 100 : 40"
            >
              就绪度 {{ readyCount }}/4
            </ChBadge>
          </span>
        </div>
        <div class="opp-row opp-row--name">
          <span class="opp-row__label"><ChIcon name="folder" :size="14" />商机名称<span class="text-[var(--el-color-danger)]">*</span></span>
          <div class="opp-row__value">
            <el-form-item label="" prop="name" class="opp-item">
              <el-input v-model="formData.name" aria-label="商机名称" placeholder="例如：太仓港务 — 闸口预约二期" />
            </el-form-item>
          </div>
        </div>
        <div v-if="formType === 'create'" class="opp-row opp-field-channel">
          <span class="opp-row__label"><ChIcon name="users" :size="14" />主渠道</span>
          <div class="opp-row__value">
            <el-form-item label="" prop="primaryChannelPartyId" class="opp-item">
              <el-select
                v-model="formData.primaryChannelPartyId"
                filterable
                remote
                clearable
                :remote-method="searchParties"
                :loading="partyLoading"
                placeholder="搜索渠道主体名称"
                class="!w-full"
              >
                <el-option
                  v-for="party in parties"
                  :key="party.id"
                  :label="party.name"
                  :value="party.id!"
                />
              </el-select>
            </el-form-item>
          </div>
        </div>
        <div class="opp-row">
          <span class="opp-row__label"><ChIcon name="layers" :size="14" />当前阶段</span>
          <div class="opp-row__value opp-row__static">
            <dict-tag
              :type="DICT_TYPE.CHANNEL_OPPORTUNITY_STAGE"
              :value="formData.stage ?? 'new'"
            />
          </div>
        </div>
        <div class="opp-row">
          <span class="opp-row__label"><ChIcon name="inbox" :size="14" />来源</span>
          <div class="opp-row__value">
            <el-form-item label="" prop="source" class="opp-item">
              <el-input v-model="formData.source" placeholder="例如：老客户转介绍" />
            </el-form-item>
          </div>
        </div>
        <!-- 渠道历史体质：只在选了渠道后出现，一行蓝底微提示 -->
        <div v-if="formData.primaryChannelPartyId" class="opp-history">
          <ChannelCooperationBody :channel-id="formData.primaryChannelPartyId" />
        </div>
      </section>

      <!-- ② 价格预期：三格 0.5px 竖切线并排，一屏看完免滚 -->
      <section v-if="canPresales" class="ap-form-group" :class="{ 'ap-inset-mode': isApple }">
        <div class="ap-form-group__title">
          <ChIcon name="coin" :size="13" />
          <span>价格预期</span>
          <span class="ap-form-group__hint">未知可留空，最多两位小数</span>
        </div>
        <div class="ap-form-grid-3 opp-money">
          <div class="opp-money__cell opp-field-budget">
            <div class="opp-money__label">客户预算</div>
            <el-form-item label="" prop="customerBudget" class="opp-item">
              <el-input v-model="formData.customerBudget" aria-label="客户预算" placeholder="0.00"
                ><template #append>元</template></el-input
              >
            </el-form-item>
          </div>
          <div class="opp-money__cell">
            <div class="opp-money__label">渠道约定价</div>
            <el-form-item label="" prop="awardedAmount" class="opp-item">
              <el-input v-model="formData.awardedAmount" aria-label="渠道约定价" placeholder="0.00"
                ><template #append>元</template></el-input
              >
            </el-form-item>
          </div>
          <div class="opp-money__cell">
            <div class="opp-money__label">预计本方合同</div>
            <el-form-item label="" prop="expectedContractAmount" class="opp-item">
              <el-input v-model="formData.expectedContractAmount" aria-label="预计本方合同" placeholder="0.00"
                ><template #append>元</template></el-input
              >
            </el-form-item>
          </div>
        </div>
        <div class="ap-form-grid-2">
          <div class="opp-row opp-row--flat opp-field-date">
            <span class="opp-row__label"><ChIcon name="calendar" :size="14" />预计签约日</span>
            <div class="opp-row__value">
              <el-form-item label="" prop="expectedSignDate" class="opp-item">
                <el-date-picker
                  v-model="formData.expectedSignDate"
                  value-format="YYYY-MM-DD"
                  type="date"
                  class="!w-full"
                />
              </el-form-item>
            </div>
          </div>
          <div class="opp-row opp-row--flat opp-row--plain">
            <span class="opp-row__label"><ChIcon name="alert-circle" :size="14" />接这单后的变化</span>
            <div class="opp-row__value opp-row__static">
              {{ estimate ? '按当前价格已算出' : '填了价格自动估算' }}
            </div>
          </div>
        </div>
        <div v-if="canSecret && estimate" class="opp-estimate">
          <div class="opp-estimate__row">
            <span>本项目开发成本差额</span><b>{{ formatMoneyExact(estimate.costGap) }}</b>
          </div>
          <div class="opp-estimate__row">
            <span>本项目实际收款差额</span><b>{{ formatMoneyExact(estimate.collectionGap) }}</b>
          </div>
          <div class="opp-estimate__row">
            <span>该渠道欠款</span>
            <b>
              {{ formatMoneyExact(estimate.currentDebt) }} →
              {{ formatMoneyExact(estimate.afterDebt) }}
            </b>
          </div>
          <div v-if="estimate.avgPriceCutRate != null" class="opp-estimate__row">
            <span>该渠道历史平均压价</span>
            <b>{{ (Number(estimate.avgPriceCutRate) * 100).toFixed(1) }}%</b>
          </div>
          <div v-if="estimate.suggestedContractAmount != null" class="opp-estimate__row">
            <span>按历史推算预计合同价</span>
            <b>{{ formatMoneyExact(estimate.suggestedContractAmount) }}</b>
          </div>
          <div v-for="(warn, index) in estimate.warnings" :key="index" class="opp-estimate__warn">
            {{ warn }}
          </div>
        </div>
      </section>

      <!-- ③ 备注：只有这一格，收在最下面一屏可见处 -->
      <section class="ap-form-group" :class="{ 'ap-inset-mode': isApple }">
        <div class="ap-form-group__title">
          <ChIcon name="file-text" :size="13" />
          <span>补充说明</span>
        </div>
        <el-form-item label="" prop="remark" class="opp-item opp-item--remark">
          <el-input
            v-model="formData.remark"
            type="textarea"
            :rows="3"
            placeholder="客户现场情况、关键人偏好、报价底线等"
          />
        </el-form-item>
      </section>
    </el-form>
  </FormDrawer>
</template>

<script setup lang="ts">
import { DICT_TYPE } from '@/utils/dict'
import dayjs from 'dayjs'
import { useUserStore } from '@/store/modules/user'
import { OpportunityApi, Opportunity } from '@/api/channel/opportunity'
import { PartyApi, Party } from '@/api/channel/party'
import ChannelCooperationBody from '../components/ChannelCooperationBody.vue'
import FormDrawer from '../components/FormDrawer.vue'
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'
import { getSimpleUserList, UserVO } from '@/api/system/user'
import { DebtApi, DebtSimulate } from '@/api/channel/debt'
import { formatMoneyExact } from '../components/useChannelFormat'
import { useChannelPerm } from '../components/useChannelPerm'
import { useUiEdition } from '@/hooks/web/useUiEdition'

defineOptions({ name: 'ChannelOpportunityForm' })
const { t } = useI18n()
const { canPresales, canSecret } = useChannelPerm()
const { isApple } = useUiEdition()
const message = useMessage()
const dialogVisible = ref(false)
const dialogTitle = ref('')
const formLoading = ref(false)
const formType = ref<'create' | 'update'>('create')
const formRef = ref()
const users = ref<UserVO[]>([])
const parties = ref<Party[]>([])
const partyLoading = ref(false)
const moneyRule = {
  pattern: /^\d{1,16}(\.\d{1,2})?$/,
  message: '请输入非负金额，最多两位小数',
  trigger: 'blur'
}
const formData = ref<Opportunity>({
  currency: 'CNY',
  stage: 'new',
  ownerUserId: useUserStore().getUser.id
})
/** 新单里已经登记的最终客户联系人（没有就是 0） */
const hasCustomerContact = ref(false)

/**
 * 就绪度 4 项（主渠道 / 客户预算 / 预计签约日 / 最终客户联系人）：
 * 顶上那枚「就绪度 X/4」微环胶囊就靠它算，替掉原来占 180px 的大橙色警告框。
 */
const readyCount = computed(() => {
  let n = 0
  if (formData.value.primaryChannelPartyId) n += 1
  if (formData.value.customerBudget != null && String(formData.value.customerBudget).trim() !== '')
    n += 1
  if (formData.value.expectedSignDate) n += 1
  if (hasCustomerContact.value) n += 1
  return n
})
const readinessText = computed(() =>
  readyCount.value >= 4 ? '四项都齐了，可以直接建单' : '缺的可以留空，后面随时补'
)

/**
 * 点「主渠道 / 客户预算 / 预计签约日」那几格时给所在分组盒淡淡描一层钴蓝引导，
 * 不做滚动跳转（抽屉本身一屏就能看完，滚反而乱）。
 */
const focusKey = ref<'' | 'channel'>('')

const formRules = {
  name: [{ required: true, message: '商机名称不能为空', trigger: 'blur' }],
  customerBudget: [moneyRule],
  awardedAmount: [moneyRule],
  expectedContractAmount: [moneyRule]
}
const searchParties = async (name: string) => {
  partyLoading.value = true
  try {
    parties.value = (await PartyApi.getPartyPage({ pageNo: 1, pageSize: 30, name, status: 0 })).list
  } finally {
    partyLoading.value = false
  }
}
const resetForm = () => {
  formData.value = { currency: 'CNY', stage: 'new', ownerUserId: useUserStore().getUser.id }
  estimate.value = undefined
  // 复位时丢弃在途预估：清定时器并递增序号，避免旧请求迟到写回
  if (estimateTimer) clearTimeout(estimateTimer)
  estimateSeq++
  focusKey.value = ''
  formRef.value?.resetFields()
}
const open = async (type: 'create' | 'update', id?: number) => {
  dialogVisible.value = true
  dialogTitle.value = type === 'create' ? '新建项目' : '编辑项目'
  formType.value = type
  resetForm()
  users.value = await getSimpleUserList()
  if (type === 'update' && id) {
    formLoading.value = true
    try {
      formData.value = await OpportunityApi.getOpportunity(id)
    } finally {
      formLoading.value = false
    }
  }
}
const emit = defineEmits<{ success: [] }>()

const onClosed = () => {
  focusKey.value = ''
}

/** 接单影响预估 */
const estimate = ref<DebtSimulate>()
let estimateTimer: ReturnType<typeof setTimeout> | undefined
/** R7-10：请求序号防迟到覆盖——后发的模拟结果回来前，早先那条即使晚到也丢弃 */
let estimateSeq = 0
const toNum = (value: unknown) => {
  const raw = String(value ?? '')
    .replace(/,/g, '')
    .trim()
  return raw ? Number(raw) : null
}
const refreshEstimate = () => {
  if (!canSecret.value) return
  const cost = toNum(formData.value.costPrice)
  const agreed = toNum(formData.value.agreedPrice)
  const expected = toNum(formData.value.expectedContractAmount)
  if (cost === null && agreed === null && expected === null) {
    // 金额全清空：丢弃在途预估，清定时器并递增序号防迟到覆盖
    if (estimateTimer) clearTimeout(estimateTimer)
    estimateSeq++
    estimate.value = undefined
    return
  }
  if (estimateTimer) clearTimeout(estimateTimer)
  estimateTimer = setTimeout(async () => {
    const seq = ++estimateSeq
    try {
      const data = await DebtApi.simulate({
        channelPartyId: formData.value.primaryChannelPartyId || undefined,
        opportunityId: formType.value === 'update' ? formData.value.id : undefined,
        costPrice: cost,
        agreedPrice: agreed,
        expectedContractAmount: expected
      })
      if (seq === estimateSeq) estimate.value = data
    } catch {
      if (seq === estimateSeq) estimate.value = undefined
    }
  }, 300)
}
// R7-10：组件卸载时清掉待触发的防抖定时器，避免延迟回调落在已卸载组件上
onUnmounted(() => {
  if (estimateTimer) clearTimeout(estimateTimer)
})
watch(
  () => [
    formData.value.costPrice,
    formData.value.agreedPrice,
    formData.value.expectedContractAmount,
    formData.value.primaryChannelPartyId
  ],
  refreshEstimate
)

const submitForm = async () => {
  // 先上锁再校验：校验是异步的，旧写法在校验期间连点两次「保存」会建出两条重复商机
  if (formLoading.value) return
  formLoading.value = true
  try {
    await formRef.value.validate()
  } catch (error) {
    formLoading.value = false
    throw error
  }
  try {
    const data: Opportunity = {
      id: formData.value.id,
      lockVersion: formData.value.lockVersion,
      code: formData.value.code,
      name: formData.value.name,
      ownerUserId: formData.value.ownerUserId,
      source: formData.value.source,
      primaryChannelPartyId: formData.value.primaryChannelPartyId,
      customerBudget: formData.value.customerBudget === '' ? null : formData.value.customerBudget,
      awardedAmount: formData.value.awardedAmount === '' ? null : formData.value.awardedAmount,
      expectedContractAmount:
        formData.value.expectedContractAmount === '' ? null : formData.value.expectedContractAmount,
      currency: 'CNY',
      expectedSignDate: formData.value.expectedSignDate,
      remark: formData.value.remark
    }
    if (formType.value === 'create') {
      // 编码由系统生成，不让人填
      data.code =
        data.code || `OPP${dayjs().format('YYYYMMDDHHmmss')}${Math.floor(Math.random() * 90 + 10)}`
      await OpportunityApi.createOpportunity(data)
      message.success(t('common.createSuccess'))
    } else {
      await OpportunityApi.updateOpportunity(data)
      message.success(t('common.updateSuccess'))
    }
    dialogVisible.value = false
    emit('success')
  } finally {
    formLoading.value = false
  }
}
defineExpose({ open })
</script>

<style scoped>
/* 表单项在「分组白盒 + 行内对齐」布局里去掉 Element 自带的下边距与错误行占位 */
.opp-form :deep(.opp-item) {
  margin-bottom: 0;
}

.opp-form :deep(.opp-item .el-form-item__content) {
  line-height: 1;
}

.opp-form :deep(.el-form-item__error) {
  position: static;
  padding-top: 2px;
}

/* 盒内一行：左字段名（带线图标）+ 右控件 */
.opp-row {
  display: flex;
  gap: 12px;
  align-items: center;
  min-height: 46px;
  border-top: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));
}

.opp-row--name {
  border-top: 0;
}

.opp-row--flat {
  min-height: 44px;
}

.opp-row__label {
  display: flex;
  flex: none;
  gap: 7px;
  align-items: center;
  width: 104px;
  font-size: 12.5px;
  color: var(--ap-ink-2, var(--el-text-color-regular));
  white-space: nowrap;
}

.opp-row--name .opp-row__label {
  width: 104px;
}

.opp-row__value {
  flex: 1;
  min-width: 0;
}

.opp-row__static {
  display: flex;
  align-items: center;
  justify-content: flex-start;
  font-size: 13px;
  color: var(--ap-ink-1, var(--el-text-color-primary));
}

html:is([data-ui-edition='apple'], [data-ui-edition='liquid']) .opp-row__static {
  justify-content: flex-end;
  font-weight: 500;
}

.opp-form :deep(.el-input-group__append) {
  padding: 0 10px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
  background: var(--ap-bg-subtle, var(--el-fill-color-light));
  box-shadow: none;
}

/* 三格价格：竖切线并排，一屏看完 */
.opp-money__cell {
  padding-top: 4px;
  padding-bottom: 10px;
}

html:is([data-ui-edition='apple'], [data-ui-edition='liquid']) .opp-money :deep(.el-input__inner) {
  font-family: var(--ap-font-num);
  font-size: 14.5px;
  font-weight: 500;
  text-align: left;
  font-variant-numeric: tabular-nums;
}

html:is([data-ui-edition='apple'], [data-ui-edition='liquid']) .ap-inset-mode .opp-item--remark {
  padding: 6px 0 8px;
  border-top: 0.5px solid var(--ap-line-soft);
}

.opp-money__label {
  margin-bottom: 6px;
  font-size: 12px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
}

.opp-history {
  padding: 8px 0 10px;
  border-top: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));
}

/* 接单影响预估：盒内的细分割行，不另起卡片 */
.opp-estimate {
  padding: 8px 0 10px;
  margin-top: 4px;
  font-size: 12.5px;
  border-top: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));
}

.opp-estimate__row {
  display: flex;
  justify-content: space-between;
  padding: 3px 0;
  color: var(--ap-ink-2, var(--el-text-color-secondary));
  font-variant-numeric: tabular-nums;
}

.opp-estimate__row b {
  font-weight: 500;
  color: var(--ap-ink-1, var(--el-text-color-primary));
}

.opp-estimate__warn {
  margin-top: 4px;
  color: var(--ap-amber, var(--el-color-warning-dark-2));
}

.opp-item--remark {
  padding: 2px 0 8px;
}

/* 点「主渠道」缺项时整盒淡淡描一层钴蓝引导，不刺眼 */
.opp-form :deep(.is-focused-group) {
  border-color: var(--ap-cobalt-bd, var(--el-color-primary-light-5));
}

/* 老版视图里这层分组盒退成普通白底，不改变老版观感 */
html[data-ui-edition='classic'] .opp-row,
html[data-ui-edition='classic'] .opp-history,
html[data-ui-edition='classic'] .opp-estimate {
  border-top-color: var(--el-border-color-lighter);
}
</style>
