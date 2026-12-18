<template>
  <ContentWrap>
    <el-alert
      v-if="dueList.length"
      :title="`有 ${dueList.length} 笔应付对应项目回款已到，可安排付款`"
      type="success"
      :closable="false"
      show-icon
      class="mb-8px"
    />
    <div class="mb-8px flex items-center justify-between">
      <el-radio-group v-model="status" @change="load">
        <el-radio-button value="open">待付</el-radio-button>
        <el-radio-button value="paid">已付</el-radio-button>
      </el-radio-group>
      <el-button
        type="primary"
        plain
        class="payable-new-btn"
        @click="openForm()"
        v-hasPermi="['channel:payable:create']"
      >
        <Icon icon="ep:plus" class="mr-5px" />新增应付
      </el-button>
    </div>

    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <div
      v-else
      class="payable-table-wrap"
      :class="{ cd: isLiquid }"
      :data-glass="isLiquid ? 'table' : undefined"
    >
      <el-table v-loading="loading" :data="list" :stripe="true">
        <el-table-column
          v-bind="
            isLiquid
              ? { minWidth: 116, showOverflowTooltip: true }
              : { minWidth: 180, showOverflowTooltip: true }
          "
          label="项目"
        >
          <template #default="{ row }">{{ row.opportunityName || row.opportunityId }}</template>
        </el-table-column>
        <el-table-column
          v-bind="
            isLiquid
              ? { minWidth: 78, showOverflowTooltip: true }
              : { minWidth: 150, showOverflowTooltip: true }
          "
          label="收款方"
          prop="payee"
        />
        <el-table-column
          v-bind="isLiquid ? { width: 88, showOverflowTooltip: true } : { minWidth: 90 }"
          label="成本类别"
          align="center"
        >
          <template #default="{ row }">{{
            COST_CATEGORY_LABELS[row.costCategory ?? 'outsource']
          }}</template>
        </el-table-column>
        <el-table-column
          v-bind="isLiquid ? { minWidth: 120, showOverflowTooltip: true } : { minWidth: 130 }"
          label="应付金额"
          align="right"
        >
          <template #default="{ row }">{{ formatMoneyExact(row.amount) }}</template>
        </el-table-column>
        <el-table-column
          v-bind="isLiquid ? { minWidth: 120, showOverflowTooltip: true } : { minWidth: 130 }"
          label="项目已回款"
          align="right"
        >
          <template #default="{ row }">{{ formatMoneyExact(row.receivedAmount) }}</template>
        </el-table-column>
        <el-table-column
          v-bind="isLiquid ? { minWidth: 110 } : { minWidth: 120 }"
          label="约定付款日"
          prop="dueDate"
        >
          <template #default="{ row }">{{ row.dueDate || '—' }}</template>
        </el-table-column>
        <el-table-column
          v-bind="isLiquid ? { width: 78 } : { minWidth: 90 }"
          label="进项票"
          align="center"
        >
          <template #default="{ row }">
            <el-tag
              :type="INPUT_INVOICE_STATUS_TAGS[row.inputInvoiceStatus ?? 'none']"
              size="small"
            >
              {{ INPUT_INVOICE_STATUS_LABELS[row.inputInvoiceStatus ?? 'none'] }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column
          v-bind="isLiquid ? { minWidth: 126 } : { minWidth: 120 }"
          label="状态"
          align="center"
        >
          <template #default="{ row }">
            <el-tag v-if="row.status === 'paid'" type="success" size="small">已付</el-tag>
            <el-tag v-else-if="row.cashSufficient" type="warning" size="small">可付款</el-tag>
            <el-tag v-else-if="row.conditionMet === false" type="info" size="small"
              >等待关联期次核销</el-tag
            >
            <!-- 期次早就收清了、这笔还没付：提醒一句，付款按钮本来就会校验资金，不拦人 -->
            <el-tooltip v-else-if="row.linkWarning" :content="row.linkWarning" placement="top">
              <el-tag type="warning" size="small">条件已成立，待付款</el-tag>
            </el-tooltip>
            <el-tag v-else type="info" size="small"
              >可用资金差 {{ formatMoneyExact(row.cashShortfall) }}</el-tag
            >
          </template>
        </el-table-column>
        <!-- 约定了付款日却迟迟没付：最该先处理的，单独一列，不抢「资金够不够」这列的位置 -->
        <el-table-column
          v-bind="isLiquid ? { width: 80 } : { minWidth: 110 }"
          label="还有几天"
          align="center"
        >
          <template #default="{ row }">
            <el-tooltip
              v-if="row.status === 'open' && overdueDays(row.dueDate) > 0"
              :content="`约定 ${row.dueDate} 付款，已过 ${overdueDays(row.dueDate)} 天还没付`"
            >
              <el-tag type="danger" size="small">逾期 {{ overdueDays(row.dueDate) }} 天</el-tag>
            </el-tooltip>
            <el-button
              v-else-if="row.status === 'open' && !row.dueDate"
              link
              type="warning"
              size="small"
              v-hasPermi="['channel:payable:update']"
              @click="openForm(row)"
              >未约付款日</el-button
            >
            <!-- 已付 / 没有约期的待付：这里原本是一片空白，把「还有几天到期」补上，不用自己去数 -->
            <span v-else-if="row.status === 'open'" class="payable-due-soon">
              {{ dueSoonText(row.dueDate) }}
            </span>
            <span v-else class="payable-due-muted">已付</span>
          </template>
        </el-table-column>
        <el-table-column width="120" label="操作" align="center" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="row.status === 'open' && row.cashSufficient"
              v-hasPermi="['channel:payable:update']"
              link
              type="success"
              @click="confirmPay(row)"
              >确认付款</el-button
            >
            <el-button
              link
              type="primary"
              v-hasPermi="['channel:payable:update']"
              @click="openForm(row)"
              >编辑</el-button
            >
            <el-button
              link
              type="danger"
              v-hasPermi="['channel:payable:delete']"
              @click="remove(row)"
              >删除</el-button
            >
            <el-button
              v-if="row.status === 'open' && !row.cashSufficient && canSecret"
              v-hasPermi="['channel:payable:update']"
              link
              type="warning"
              @click="confirmPay(row, true)"
            >
              特批垫付
            </el-button>
          </template>
        </el-table-column>
        <template #empty><el-empty description="暂无应付记录" :image-size="80" /></template>
      </el-table>
    </div>
  </ContentWrap>

  <Drawer v-model="visible" title="收到钱再付的款" width="480px">
    <el-form :model="form" label-position="top" class="payable-form">
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="file-text" :size="13" />
          <span>付给谁、因为哪一单</span>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="folder" :size="13" />关联商机</div>
            <el-form-item required>
              <OpportunitySelect
                v-model="form.opportunityId"
                placeholder="搜索商机"
                @update:model-value="onOpportunityChange"
              />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="file-text" :size="13" />关联合同</div>
            <el-form-item>
              <ContractSelect
                v-model="form.contractId"
                kind="own"
                :opportunity-id="form.opportunityId ?? undefined"
                placeholder="先选商机，再选本方合同"
                @update:model-value="form.linkedReceivablePlanId = null"
              />
            </el-form-item>
          </div>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="building" :size="13" />收款方</div>
            <el-form-item required>
              <el-input v-model="form.payee" maxlength="200" />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="layers" :size="13" />成本类别</div>
            <div class="af-cell__body">
              <el-form-item required>
                <el-radio-group v-model="form.costCategory">
                  <el-radio-button
                    v-for="(label, key) in COST_CATEGORY_LABELS"
                    :key="key"
                    :value="key"
                  >
                    {{ label }}
                  </el-radio-button>
                </el-radio-group>
              </el-form-item>
            </div>
          </div>
        </div>
      </section>

      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="coin" :size="13" />
          <span>付多少、什么时候付</span>
          <span class="ap-form-group__hint">
            <ChBadge v-if="amountWan" tone="amber" icon="coin">{{ amountWan }}</ChBadge>
          </span>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="coin" :size="13" />应付金额</div>
            <el-form-item required>
              <el-input v-model="form.amount"><template #append>元</template></el-input>
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="calendar" :size="13" />约定付款日</div>
            <el-form-item>
              <el-date-picker
                v-model="form.dueDate"
                type="date"
                value-format="YYYY-MM-DD"
                class="!w-full"
              />
            </el-form-item>
          </div>
        </div>
        <div class="af-cell__body">
          <div class="af-cell__head"><ChIcon name="layers" :size="13" />上游收款期次</div>
          <el-form-item>
            <ReceivablePlanSelect
              v-if="form.contractId"
              v-model="form.linkedReceivablePlanId"
              :contract-id="form.contractId"
              placeholder="可选，绑定后该期核销到账才允许付款"
            />
            <div v-else-if="form.linkedReceivablePlanId" class="payable-form__muted is-warn">
              已绑定第
              {{ form.linkedReceivablePlanId }} 号期次，但缺关联合同；补选合同后可重新绑定。
            </div>
            <div v-else class="payable-form__muted">先选关联合同，才能绑定上游收款期次。</div>
          </el-form-item>
        </div>
      </section>

      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="inbox" :size="13" />
          <span>进项发票与水单</span>
          <span class="ap-form-group__hint">收到票再登记，没收到先留空</span>
        </div>
        <div class="af-cell__body">
          <div class="af-cell__head"><ChIcon name="file-text" :size="13" />进项票状态</div>
          <el-form-item>
            <el-radio-group v-model="form.inputInvoiceStatus">
              <el-radio v-for="(label, key) in INPUT_INVOICE_STATUS_LABELS" :key="key" :value="key">
                {{ label }}
              </el-radio>
            </el-radio-group>
          </el-form-item>
        </div>
        <div v-if="form.inputInvoiceStatus !== 'none'" class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="coin" :size="13" />进项税率</div>
            <el-form-item>
              <el-input v-model="form.inputTaxRate"><template #append>%</template></el-input>
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="file-text" :size="13" />进项票号</div>
            <el-form-item>
              <el-input v-model="form.inputInvoiceNo" maxlength="64" placeholder="选填" />
            </el-form-item>
          </div>
        </div>
        <div class="af-cell__body">
          <div class="af-cell__head"><ChIcon name="inbox" :size="13" />付款水单</div>
          <ChannelUploadFile v-model="form.fileIds" :limit="10" />
        </div>
      </section>

      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="check" :size="13" />
          <span>付了没有</span>
        </div>
        <div class="af-cell__body">
          <div class="af-cell__head"><ChIcon name="layers" :size="13" />状态</div>
          <el-form-item>
            <el-radio-group v-model="form.status">
              <el-radio value="open">待付</el-radio>
              <el-radio value="paid">已付</el-radio>
            </el-radio-group>
          </el-form-item>
        </div>
        <div class="ap-form-grid-2">
          <div v-if="form.status === 'paid'" class="af-cell">
            <div class="af-cell__head"><ChIcon name="calendar" :size="13" />付款日</div>
            <el-form-item>
              <el-date-picker
                v-model="form.paidDate"
                type="date"
                value-format="YYYY-MM-DD"
                class="!w-full"
              />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="file-text" :size="13" />备注</div>
            <el-form-item>
              <el-input v-model="form.remark" maxlength="500" placeholder="可留空" />
            </el-form-item>
          </div>
        </div>
        <div class="af-foot-note"
          >绑定上游收款期次后，该期核销到账才允许付款；没绑定的按约定付款日提醒。</div
        >
      </section>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { Payable, PayableApi } from '@/api/channel/payable'
import OpportunitySelect from '../components/OpportunitySelect.vue'
import ContractSelect from '../components/ContractSelect.vue'
import ReceivablePlanSelect from '../components/ReceivablePlanSelect.vue'
import ChannelUploadFile from '../components/ChannelUploadFile.vue'
import { formatMoneyExact, formatWan } from '../components/useChannelFormat'
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'
import { useChannelPerm } from '../components/useChannelPerm'
import { useUiEdition } from '@/hooks/web/useUiEdition'

defineOptions({ name: 'ChannelPayable' })

/**
 * 九期 Phase 3：新版去掉会叠字的固定列操作单元格（探针 fixedColOverlap 必须为 0），
 * classic 老版保持原 fixed="right" 零污染。
 */
const { isLiquid } = useUiEdition()

/** 扩展字段的展示口径：与后端 PayableSaveReqVO 校验的白名单一致 */
const COST_CATEGORY_LABELS: Record<NonNullable<Payable['costCategory']>, string> = {
  outsource: '外包',
  purchase: '采购',
  other: '其它'
}
const INPUT_INVOICE_STATUS_LABELS: Record<NonNullable<Payable['inputInvoiceStatus']>, string> = {
  none: '未收票',
  pending: '待开票',
  received: '已收票'
}
const INPUT_INVOICE_STATUS_TAGS: Record<NonNullable<Payable['inputInvoiceStatus']>, string> = {
  none: 'info',
  pending: 'warning',
  received: 'success'
}

const { canSecret } = useChannelPerm()
const message = useMessage()
const status = ref<'open' | 'paid'>('open')
const list = ref<Payable[]>([])
const dueList = ref<Payable[]>([])
const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const visible = ref(false)
const saving = ref(false)
const form = reactive<Payable>({
  opportunityId: null,
  contractId: null,
  payee: '',
  amount: '',
  dueDate: null,
  status: 'open',
  paidDate: null,
  remark: '',
  // R5-07：打开编辑时记下当时的版本号，保存时回传，后端据此防止后写覆盖
  lockVersion: undefined
})

/** 已过约定付款日几天：只对未付且有约定付款日的算，避免把已付的单标红 */
const overdueDays = (dueDate?: string | null) => {
  if (!dueDate) return 0
  const due = new Date(String(dueDate).slice(0, 10) + 'T00:00:00')
  if (Number.isNaN(due.getTime())) return 0
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return Math.max(0, Math.floor((today.getTime() - due.getTime()) / 86400000))
}

/** 金额实时换算成「万」，避免用户数位数（25 的表单规范） */
const amountWan = computed(() => {
  const raw = form.amount
  const num = Number(raw)
  if (!raw || Number.isNaN(num)) return ''
  return formatWan(num)
})

const load = async () => {
  loading.value = true
  try {
    list.value = await PayableApi.list(status.value)
    dueList.value = status.value === 'open' ? await PayableApi.due() : []
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

/** 待付且已约付款日、还没到期：还剩几天 / 就是今天；解析不出日期就不显示 */
const dueSoonText = (dueDate?: string | null): string => {
  if (!dueDate) return ''
  const due = new Date(`${String(dueDate).slice(0, 10)}T00:00:00`)
  if (Number.isNaN(due.getTime())) return ''
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  const days = Math.round((due.getTime() - today.getTime()) / 86_400_000)
  if (days === 0) return '今天到期'
  return `${days} 天后到期`
}

const openForm = (row?: Payable) => {
  Object.assign(form, {
    id: row?.id,
    opportunityId: row?.opportunityId ?? null,
    contractId: row?.contractId ?? null,
    payee: row?.payee ?? '',
    amount: row?.amount ?? '',
    dueDate: row?.dueDate ?? null,
    status: row?.status ?? 'open',
    paidDate: row?.paidDate ?? null,
    remark: row?.remark ?? '',
    linkedReceivablePlanId: row?.linkedReceivablePlanId ?? null,
    costCategory: row?.costCategory ?? 'outsource',
    inputInvoiceStatus: row?.inputInvoiceStatus ?? 'none',
    inputTaxRate: row?.inputTaxRate ?? undefined,
    inputInvoiceNo: row?.inputInvoiceNo ?? '',
    fileIds: row?.fileIds ?? '',
    lockVersion: row?.lockVersion
  })
  visible.value = true
}

/** 台账页新建/编辑：切换商机时清掉旧商机选的合同与上游期次，避免串单 */
const onOpportunityChange = () => {
  form.contractId = null
  form.linkedReceivablePlanId = null
}

const submit = async () => {
  if (!form.opportunityId) {
    message.warning('请选择关联商机')
    return
  }
  if (!form.payee.trim()) {
    message.warning('请填写收款方')
    return
  }
  const amount = Number(String(form.amount).replace(/,/g, ''))
  if (Number.isNaN(amount) || amount < 0) {
    message.warning('请填写不小于 0 的应付金额')
    return
  }
  const taxRate = form.inputTaxRate == null ? undefined : Number(form.inputTaxRate)
  if (taxRate != null && (Number.isNaN(taxRate) || taxRate < 0 || taxRate > 100)) {
    message.warning('进项税率应为 0 到 100 之间的数字')
    return
  }
  saving.value = true
  try {
    const data: Payable = {
      ...form,
      amount,
      inputTaxRate: taxRate,
      inputInvoiceNo: form.inputInvoiceNo?.trim() || undefined
    }
    if (form.id) await PayableApi.update(data)
    else await PayableApi.create(data)
    message.success('已保存')
    visible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

const confirmPay = async (row: Payable, allowAdvanceFunding = false) => {
  if (!row.id) return
  await message.confirm(
    allowAdvanceFunding
      ? '特批垫资付款：本次付款将超过项目已核销回款的可用资金，确认由公司垫资支付？'
      : '确认已向供应商付款？'
  )
  await PayableApi.confirmPay(row.id, allowAdvanceFunding)
  message.success(allowAdvanceFunding ? '已按特批垫资确认付款' : '付款已确认')
  await load()
}

const remove = async (row: Payable) => {
  await message.dangerConfirm('删除后这笔应付不可恢复。', {
    title: `删除对「${row.payee}」的应付？`,
    action: '删除'
  })
  await PayableApi.remove(row.id!)
  message.success('已删除')
  await load()
}

onMounted(load)
</script>

<style lang="scss" scoped>
.payable-form__muted {
  padding: 6px 0;
  font-size: 12px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));

  &.is-warn {
    color: var(--ap-amber, var(--el-color-warning-dark-2));
  }
}

.payable-due-soon {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}

.payable-due-muted {
  font-size: 12px;
  color: var(--el-text-color-placeholder);
}
</style>

<style lang="scss" scoped>
/* ------------------------------------------------------------------ */
/* 九期 Phase 3：应付台账 LiquidGlass 令牌体系（classic 老版零污染）    */
/* ------------------------------------------------------------------ */
html[data-ui-edition='liquid'] .payable-due-soon {
  color: var(--tx2);
  font-variant-numeric: tabular-nums;
  font-feature-settings: 'tnum' 1;
}

html[data-ui-edition='liquid'] .payable-due-muted {
  color: var(--tx3);
}

/* 金额列：等宽数字 + 右对齐（口径唯一入口仍是 useChannelFormat） */
html[data-ui-edition='liquid'] :deep(.el-table .is-right .cell) {
  font-variant-numeric: tabular-nums;
  font-feature-settings: 'tnum' 1;
}

/* 应付台账表格容器：透明底 + 圆角 --r（classic 固定列实底规则不动） */
html[data-ui-edition='liquid'] .payable-table-wrap {
  padding: 6px 8px;
  background: transparent;
  border-radius: var(--r);
}

/* 暗黑极光下 plain 浅蓝字对比不足：「新增应付」按主操作实底高对比呈现 */
html[data-ui-edition='liquid'] .payable-new-btn.el-button.is-plain {
  color: var(--ink-ctl-tx);
  background: var(--ink-ctl);
  border-color: transparent;
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.18);
}

html[data-ui-edition='liquid'] .payable-new-btn.el-button.is-plain:hover,
html[data-ui-edition='liquid'] .payable-new-btn.el-button.is-plain:focus {
  color: var(--ink-ctl-tx);
  background: var(--ink-ctl);
  border-color: transparent;
  opacity: 0.88;
}
</style>
