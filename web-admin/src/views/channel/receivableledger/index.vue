<template>
  <ContentWrap>
    <!--
      V-02：台账页头。原来一进页就是裸排的指标数字，和看板 / 工作台的「标题 + 副文案」断裂；
      这里补一行标题，复制清单与导出挪到右端同排（原来塞在指标带里把可点指标挤花）。
    -->
    <div class="ledger-head">
      <div class="ledger-head__text">
        <h2>回款台账</h2>
        <span>每行一份已签本方合同，点上方指标直接筛</span>
      </div>
      <div class="ledger-head__actions">
        <el-button
          link
          type="primary"
          :loading="copying"
          :disabled="!copyMeta || count(focus) === 0"
          @click="copyFocusList"
        >
          复制清单{{ copyMeta && count(focus) > 0 ? `（${count(focus)} 单）` : '' }}
        </el-button>
        <el-button link :loading="copying" :disabled="!list.length" @click="exportFocusCsv"
          >导出表格</el-button
        >
      </div>
    </div>

    <!--
      七期 A-08：回款台账资金横梁 —— 0.5px 半截悬空竖切线分格（不再是散排一行），
      每格左上语义线性图标井 + 底部 3.5px 圆角资金微轨（已收 / 合同额）；
      可点的格激活时底缘一道 2px 主色短线，替掉原来「斜体小字 + 下划线」两套并存。
    -->
    <div
      class="ledger-summary"
      :class="{ cd: isLiquid }"
      :data-glass="isLiquid ? 'card' : undefined"
    >
      <div class="fund-cell">
        <span class="fund-cell__label"><ChIcon name="file-text" :size="12" />合同额</span>
        <b class="fund-cell__value">{{ formatWan(summary?.contractAmount) }}</b>
        <span class="fund-cell__hint">签了才排期 · 排期才催收</span>
      </div>
      <div class="fund-cell is-emerald">
        <span class="fund-cell__label"><ChIcon name="check" :size="12" />已收</span>
        <b class="fund-cell__value">{{ formatWan(summary?.received) }}</b>
        <span class="fund-cell__hint">已收占比 {{ collectRate }}%</span>
        <div class="fund-cell__rail"><i :style="{ width: `${collectRate}%` }"></i></div>
      </div>
      <div
        class="fund-cell is-amber is-clickable"
        :class="{ 'is-active': focus === 'invoiced_not_received' }"
        title="点这里只看开票未收的单"
        @click="pickFocus('invoiced_not_received')"
      >
        <span class="fund-cell__label"><ChIcon name="coin" :size="12" />开票未收</span>
        <b class="fund-cell__value">{{ formatWan(summary?.invoicedUnreceived) }}</b>
        <span class="fund-cell__hint">开票占比 {{ invoicedRate }}%</span>
        <div class="fund-cell__rail"><i :style="{ width: `${invoicedRate}%` }"></i></div>
      </div>
      <div
        class="fund-cell is-clickable"
        :class="{ 'is-active': focus === 'signed_not_invoiced' }"
        title="点这里只看签了还没开票的单"
        @click="pickFocus('signed_not_invoiced')"
      >
        <span class="fund-cell__label"><ChIcon name="layers" :size="12" />交付中</span>
        <b class="fund-cell__value">{{ formatWan(summary?.delivering) }}</b>
        <span v-if="summary?.deliveringProjects" class="fund-cell__hint">
          {{ summary.deliveringProjects }} 个项目待验收
        </span>
      </div>
      <div
        class="fund-cell is-ruby is-clickable"
        :class="{ 'is-active': focus === 'overdue' }"
        title="点这里只看逾期未收的单"
        @click="pickFocus('overdue')"
      >
        <span class="fund-cell__label"><ChIcon name="clock" :size="12" />逾期</span>
        <b class="fund-cell__value">{{ formatWan(summary?.overdue) }}</b>
        <span
          v-if="Number(summary?.overdueOver90 ?? 0) > 0"
          class="fund-cell__hint is-clickable is-danger"
          title="只列 90 天前就已到期还没收清的单"
          @click.stop="over90 = true; handleQuery()"
        >
          其中 90 天以上 {{ formatWan(summary?.overdueOver90) }}
        </span>
        <span
          v-if="!summary?.overdueOver90 && Number(planStats?.noDueCount ?? 0) > 0"
          class="fund-cell__hint"
        >
          只算有约定日的计划 · {{ planStats?.noDueCount }} 期没定收款日
        </span>
        <span v-else-if="summary && Number(summary.overdue ?? 0) === 0" class="fund-cell__hint"
          >只算有约定日的计划，暂无逾期</span
        >
        <span v-else-if="!summary?.overdueOver90" class="fund-cell__hint"
          >只算有约定日的计划，最久没超过 90 天</span
        >
      </div>
    </div>

    <!-- 逾期集中在这几个渠道：点一下筛到该渠道 -->
    <div v-if="summary?.overdueByChannel?.length" class="ledger-by-channel">
      <span class="ledger-muted">逾期最多的渠道：</span>
      <el-button
        v-for="item in summary.overdueByChannel"
        :key="String(item.channelPartyId ?? item.channelName)"
        link
        type="primary"
        size="small"
        @click="pickChannel(item.channelPartyId ?? undefined)"
      >
        {{ item.channelName || '未指定渠道' }} {{ formatWan(item.overdue) }}（{{
          item.contractCount
        }}
        份）
      </el-button>
    </div>

    <!-- 快捷筛选 -->
    <el-radio-group v-model="focus" class="ledger-focus" @change="handleQuery">
      <el-radio-button v-for="item in FOCUS" :key="item.value" :value="item.value">
        {{ item.label }}（{{ count(item.value) }}）
      </el-radio-button>
    </el-radio-group>

    <div class="ledger-filter">
      <PartySelect
        v-model="channelPartyId"
        placeholder="全部渠道"
        clearable
        class="!w-220px"
        @change="handleQuery"
      />
      <el-input
        v-model="keyword"
        placeholder="商机名称 / 合同编号"
        clearable
        class="!w-240px"
        @keyup.enter="handleQuery"
      />
      <!-- P1-13：不常用筛选收进「更多筛选」，首屏只留渠道 / 关键字 / 搜索 -->
      <el-button link type="primary" class="ledger-more-btn" @click="moreFilters = !moreFilters">
        {{ moreFilters ? '收起更多筛选' : '更多筛选' }}
        <span v-if="!moreFilters && (neverTouched || over90)" class="ledger-muted">（已启用）</span>
      </el-button>
      <div v-show="moreFilters" class="ledger-more">
        <el-checkbox v-model="neverTouched" class="ledger-never" @change="handleQuery">
          只看从没催过<span v-if="neverTouched" class="ledger-muted">（{{ total }}）</span>
        </el-checkbox>
        <!-- 汇总里说「其中 90 天以上」多少，这里一点就筛出来，不用在列表里找哪几笔是老账 -->
        <el-checkbox v-model="over90" class="ledger-never" @change="handleQuery">
          只看 90 天以上的老逾期<span v-if="over90" class="ledger-muted">（{{ total }}）</span>
        </el-checkbox>
      </div>
      <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
      <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
    </div>

    <!-- 到账未核销 / 发票号待补：按记录列出 -->
    <LedgerUnallocatedTable
      v-if="focus === 'unallocated'"
      :rows="unallocated"
      :total="unallocatedTotal"
      :oldest-days="oldestUnallocatedDays"
      :record-limit="RECORD_LIMIT"
      :days-ago="daysAgo"
      @copy="copyUnallocated"
      @export="exportUnallocated"
      @allocate="allocate"
    />

    <LedgerInvoiceNoMissingTable
      v-else-if="focus === 'invoice_no_missing'"
      :rows="invoiceNoMissing"
      :total="invoiceNoTotal"
      :record-limit="RECORD_LIMIT"
      :can-update-invoice-no="canUpdateInvoiceNo"
      :days-ago="daysAgo"
      @copy="copyInvoiceNoMissing"
      @export="exportInvoiceNoMissing"
      @fill="fillInvoiceNo"
    />

    <!-- 台账：每行一份已签本方合同 -->
    <!-- 当前筛选下的合计：逐行看金额、合计要自己加，这里直接给（与逐行同一批数据） -->
    <div v-if="!firstLoading && list.length" class="ledger-totals">
      <!-- E-55：列表 / 按到期周 切换（默认列表，切换只影响展示，不影响筛选） -->
      <div class="ledger-view-toggle">
        <button
          type="button"
          :class="{ 'is-active': ledgerView === 'list' }"
          @click="ledgerView = 'list'"
          >列表</button
        >
        <button
          type="button"
          :class="{ 'is-active': ledgerView === 'week' }"
          @click="ledgerView = 'week'"
          >按到期周</button
        >
      </div>
      <!-- E-66：按金额 / 按优先级（催收先后） -->
      <div class="ledger-sort-toggle">
        <button
          type="button"
          :class="{ 'is-active': ledgerSort === 'amount' }"
          @click="ledgerSort = 'amount'"
          >按金额</button
        >
        <button
          type="button"
          :class="{ 'is-active': ledgerSort === 'priority' }"
          title="综合逾期天数、金额与上次催款时间，分高的先打"
          @click="ledgerSort = 'priority'"
          >按优先级</button
        >
      </div>
      <span>共 {{ total }} 份合同 · 本页 {{ ledgerTotals.count }} 笔</span>
      <span
        >合同额 <b>{{ formatWan(ledgerTotals.contract) }}</b></span
      >
      <span
        >已收 <b>{{ formatWan(ledgerTotals.received) }}</b></span
      >
      <span
        >逾期
        <b :class="{ 'ledger-danger': ledgerTotals.overdue > 0 }">{{
          formatWan(ledgerTotals.overdue)
        }}</b></span
      >
    </div>
    <!-- E-81：渠道承诺本周到期（含已逾期）——到点没兑现的一键记没兑现 -->
    <LedgerPromiseDueBar
      v-if="!firstLoading && promiseDue.length"
      :rows="promiseDue"
      :show-amount="canSeeAmount"
      :can-promise="checkPermi(['channel:debt:query'])"
      @changed="loadPromiseDue"
    />
    <el-skeleton v-else-if="firstLoading" :rows="8" animated />
    <!-- E-55：按到期周分组（逾期 → 本周 → 以后 → 日期未定） -->
    <LedgerDueWeekGroups
      v-else-if="ledgerView === 'week'"
      :rows="displayRows"
      @open="(row) => openOpportunity(row)"
      @chase="(row) => chaseRow(row)"
    />
    <div
      v-else-if="ledgerView === 'list'"
      class="ledger-table-wrap"
      :class="{ cd: isLiquid }"
      :data-glass="isLiquid ? 'table' : undefined"
    >
      <el-table
        v-loading="loading"
        :data="displayRows"
        class="ch-table"
        row-key="contractId"
        @selection-change="onSelectionChange"
        @expand-change="onExpandPlans"
      >
        <el-table-column type="selection" :width="isLiquid ? 36 : 42" reserve-selection />
        <!-- E-71：展开看这一单排了几期、每期到哪一步（只读，点一期去收） -->
        <el-table-column type="expand" :width="isLiquid ? 28 : 32">
          <template #default="{ row }">
            <div class="ledger-expand">
              <LedgerPlanPuzzle
                :plans="plansOf(row.contractId)"
                :show-amount="canSeeAmount"
                @open="openPlanReceipt"
              />
              <!-- V-02：原来独占两列的「未开票 / 开票未收」挪到这里，数据一眼找得到但不占列宽 -->
              <div class="ledger-expand__foot">
                未开票 <b class="ch-num">{{ formatMoneyExact(row.uninvoiced) }}</b>
                <span class="ledger-expand__sep">·</span>
                开票未收 <b class="ch-num">{{ formatMoneyExact(row.invoicedUnreceived) }}</b>
                <span class="ledger-expand__sep">·</span>
                起算 {{ row.stuckSince || '—' }}
              </div>
            </div>
          </template>
        </el-table-column>
        <template #empty>
          <div v-if="neverTouched" class="ledger-empty">
            这些条件下每一单都催过了。
            <el-button
              link
              type="primary"
              size="small"
              @click="neverTouched = false; handleQuery()"
              >看全部</el-button
            >
          </div>
          <div v-else class="ledger-empty">当前筛选没有合同。换个筛选或清空关键字试试。</div>
        </template>
        <el-table-column
          v-bind="isLiquid ? { minWidth: 138 } : { minWidth: 194 }"
          label="项目 / 渠道"
        >
          <template #default="{ row }">
            <el-button link type="primary" class="ledger-name" @click="openOpportunity(row)">{{
              row.opportunityName
            }}</el-button>
            <span
              v-if="touchedThisWeek(row.contractId)"
              class="ledger-touched"
              title="本周已标为催过"
              >本周已催</span
            >
            <div class="ledger-muted">
              {{ row.channelName || '—'
              }}<span v-if="row.contractCode"> · 合同 {{ row.contractCode }}</span>
            </div>
          </template>
        </el-table-column>
        <!-- V-02：表格里的金额一律精确到分、等宽右对齐（「万」只留顶部汇总带），同一列不再混排两种单位 -->
        <el-table-column
          v-bind="isLiquid ? { width: 92, showOverflowTooltip: true } : { width: 96 }"
          label="合同额"
          align="right"
          class-name="ch-num"
        >
          <!-- 台账行很密：单元格用「万」口径，精确金额放悬停里；带「元」的精确值会把列撑爆成省略号 -->
          <template #default="{ row }"><span class="ch-num" :title="formatMoneyExact(row.contractAmount)">{{ formatWan(row.contractAmount) }}</span></template>
        </el-table-column>
        <el-table-column
          v-bind="isLiquid ? { width: 142 } : { width: 140 }"
          label="已开票 / 已收"
          align="right"
        >
          <template #default="{ row }">
            <!-- V-02：格内只两层——金额一行 + 微刻度一条；回收率挪进悬停提示，不再挤第三层 -->
            <div
              class="ledger-money"
              :title="`已开票 ${formatMoneyExact(row.invoiced)} · 已收 ${formatMoneyExact(row.received)} · 回收 ${percent(row.received, row.contractAmount)}%`"
            >
              <span class="ch-num">{{ formatWan(row.invoiced) }}</span>
              <span class="ledger-money__sep">/</span>
              <span class="ch-num">{{ formatWan(row.received) }}</span>
            </div>
            <!-- P-07：与项目看板同一套 5px 三段微刻度（合同 / 已开票 / 已收 + 逾期尾段） -->
            <ContractMicroBar
              :row="{
                opportunityId: row.opportunityId ?? row.contractId,
                contractAmount: Number(row.contractAmount ?? 0),
                invoicedAmount: Number(row.invoiced ?? 0),
                receivedAmount: Number(row.received ?? 0),
                overdueAmount: Number(row.overdue ?? 0)
              }"
            />
          </template>
        </el-table-column>
        <el-table-column
          v-bind="isLiquid ? { width: 78, showOverflowTooltip: true } : { width: 88 }"
          label="逾期"
          align="right"
          class-name="ch-num"
        >
          <template #default="{ row }">
            <span v-if="Number(row.overdue) > 0" class="ledger-danger">{{
              formatMoneyExact(row.overdue)
            }}</span>
            <span v-else class="ledger-muted">—</span>
          </template>
        </el-table-column>
        <!-- V-02：催收优先级并进「卡在哪」的悬停提示，不再单占一列 -->
        <el-table-column
          v-bind="isLiquid ? { width: 108 } : { width: 100 }"
          label="卡在哪"
          align="center"
        >
          <template #default="{ row }">
            <el-tooltip placement="top" :show-after="120">
              <template #content>
                <div class="ledger-pri-tip">
                  <div class="ledger-pri-tip__head">催收优先 {{ priorityOf(row).score }} 分</div>
                  <div v-for="reason in priorityOf(row).reasons" :key="reason">{{ reason }}</div>
                </div>
              </template>
              <span class="ledger-stuck">
                <el-tag size="small" :type="stuckTagType(row.stuckWhere)">{{
                  stuckLabel(row.stuckWhere)
                }}</el-tag>
                <span
                  v-if="row.primaryAction && row.primaryAction !== row.stuckWhere"
                  class="ledger-muted ledger-stuck__sub"
                  >先催{{ stuckLabel(row.primaryAction) }}</span
                >
              </span>
            </el-tooltip>
          </template>
        </el-table-column>
        <!-- 三种状态各有起算口径，列头写清，避免和对方对不上 -->
        <el-table-column
          v-bind="isLiquid ? { width: 104 } : { width: 88 }"
          label="天数"
          align="center"
        >
          <template #header>
            <!-- 老版表头保持「天数」；只有 liquid 换成更准确的「距到期/开票/签约天」 -->
            <span
              class="ledger-help__label"
              :title="
                isLiquid
                  ? '距到期 / 距开票 / 距签约的天数，不是逾期标记。逾期单以「卡在哪」列为准；这里标琥珀色只代表拖得久。逾期：从最早到期日算；开票未收：从最早一张发票的日期算；签了未开票：从合同签署日算'
                  : '逾期：从最早到期日算；开票未收：从最早一张发票的日期算；签了未开票：从合同签署日算'
              "
              >{{ isLiquid ? '距到期/开票/签约天' : '天数' }}</span
            >
          </template>
          <template #default="{ row }">
            <!-- 老版保持原 60/30 危险/警示色；只有 liquid 换成琥珀「距开票/签约天」语义色 -->
            <span
              v-if="row.stuckDays"
              :class="
                isLiquid
                  ? row.stuckDays >= 30
                    ? 'ledger-aging'
                    : ''
                  : row.stuckDays >= 60
                    ? 'ledger-danger'
                    : row.stuckDays >= 30
                      ? 'ledger-warning'
                      : ''
              "
              :title="isLiquid ? '距开票/签约天数，不是逾期标记' : undefined"
            >
              {{ row.stuckDays }} 天
            </span>
            <span v-else class="ledger-muted">—</span>
            <div v-if="row.stuckSince" class="ledger-muted ledger-days__since"
              >起算 {{ row.stuckSince }}</div
            >
          </template>
        </el-table-column>
        <el-table-column
          v-bind="isLiquid ? { width: 68 } : { width: 80 }"
          label="上次催"
          align="center"
        >
          <template #default="{ row }">
            <span
              v-if="row.daysSinceLastTouch != null"
              :class="row.daysSinceLastTouch >= 30 ? 'ledger-warning' : ''"
            >
              {{ row.daysSinceLastTouch }} 天前
            </span>
            <span v-else class="ledger-muted">没催过</span>
          </template>
        </el-table-column>
        <el-table-column
          v-bind="isLiquid ? { width: 130 } : { width: 134 }"
          label="操作"
          align="center"
          :fixed="isApple ? false : 'right'"
        >
          <template #default="{ row }">
            <div class="ledger-ops">
              <!-- 没有开票权限的商务（通常只有指令权）也能把这件事推给财务，不再是死胡同 -->
              <el-button
                v-if="row.nextAction === 'invoice' && canInvoice"
                link
                type="primary"
                @click="openInvoice(row)"
                >开票</el-button
              >
              <el-button
                v-else-if="row.nextAction === 'invoice' && canInstruct"
                link
                type="primary"
                @click="sendIssueInvoiceInstruction(row)"
                >通知开票</el-button
              >
              <el-button
                v-else-if="row.nextAction === 'receipt' && canReceipt"
                link
                type="primary"
                @click="openReceipt(row)"
                >登记到账</el-button
              >
              <el-button
                v-else-if="row.nextAction === 'receipt' && canInstruct"
                link
                type="primary"
                @click="sendCheckReceiptInstruction(row)"
                >请查到账</el-button
              >
              <el-button v-else link type="primary" @click="openOpportunity(row)">查看</el-button>
              <!-- 场景内按需浮现：只有还欠着钱的行才出现「催办」 -->
              <el-button
                v-if="row.stuckWhere && row.stuckWhere !== 'settled'"
                link
                v-hasPermi="['channel:receivable-plan:query']"
                @click="openChase(row)"
                >催办</el-button
              >
            </div>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <Pagination
      v-if="!['unallocated', 'invoice_no_missing'].includes(focus)"
      :total="total"
      v-model:page="queryParams.pageNo"
      v-model:limit="queryParams.pageSize"
      @pagination="getList"
    />
  </ContentWrap>

  <InvoiceForm ref="invoiceFormRef" @success="refresh" />
  <ReceiptForm ref="receiptFormRef" @success="refresh" />
  <ReceiptAllocationAllocateDialog ref="allocateRef" @success="refresh" />

  <el-dialog v-model="invoiceNoVisible" title="补录发票号" width="440px">
    <div v-if="invoiceNoRow" class="invoice-no-ctx">
      <div>{{ invoiceNoRow.opportunityName }}</div>
      <div class="ledger-muted">
        {{ invoiceNoRow.channelName || '—' }}
        <span v-if="invoiceNoRow.contractCode"> · 合同 {{ invoiceNoRow.contractCode }}</span>
        <span v-if="invoiceNoRow.issuedDate"> · 开票 {{ invoiceNoRow.issuedDate }}</span>
      </div>
      <div class="invoice-no-amt">金额 {{ formatWan(invoiceNoRow.amount) }}</div>
    </div>
    <el-input v-model="invoiceNoValue" placeholder="请输入发票号" />
    <template #footer>
      <el-button @click="invoiceNoVisible = false">取消</el-button>
      <el-button type="primary" @click="submitInvoiceNo">确定</el-button>
    </template>
  </el-dialog>

  <ReceivableLedgerChaseDrawer ref="chaseDrawerRef" @log="onChaseLog" />
  <CollectionLogDialog ref="collectionLogRef" @success="refresh" />
  <!-- E-29：勾选多份后批量催办 -->
  <LedgerBatchChaseBar
    :count="selectedRows.length"
    :amount="selectedOverdue"
    :busy="batchBusy"
    @copy="batchCopyChase"
    @mark="batchMarkTouched"
    @clear="clearSelection"
  />
</template>

<script setup lang="ts">
import { ElMessage, ElMessageBox } from 'element-plus'
import { OpportunityApi } from '@/api/channel/opportunity'
import { InvoiceApi } from '@/api/channel/invoice'
import {
  ReceivableLedgerApi,
  ReceivableLedger,
  ReceivableLedgerInvoiceNo,
  ReceivableLedgerPlanStats,
  ReceivableLedgerSummary,
  ReceivableLedgerUnallocated
} from '@/api/channel/receivableledger'
import { copyPlainText, formatMoneyExact, formatWan, sumAmounts } from '../components/useChannelFormat'
import { downloadCsv } from '../components/useChannelCsv'
import ChIcon from '../components/ChIcon.vue'
import PartySelect from '../debt/PartySelect.vue'
import InvoiceForm from '../invoice/InvoiceForm.vue'
import ReceiptForm from '../receipt/ReceiptForm.vue'
import ReceiptAllocationAllocateDialog from '../receiptallocation/ReceiptAllocationAllocateDialog.vue'
import ReceivableLedgerChaseDrawer from './ReceivableLedgerChaseDrawer.vue'
import LedgerBatchChaseBar from './LedgerBatchChaseBar.vue'
import LedgerDueWeekGroups from './LedgerDueWeekGroups.vue'
import LedgerPlanPuzzle from './LedgerPlanPuzzle.vue'
import LedgerUnallocatedTable from './LedgerUnallocatedTable.vue'
import LedgerInvoiceNoMissingTable from './LedgerInvoiceNoMissingTable.vue'
import LedgerPromiseDueBar from './LedgerPromiseDueBar.vue'
import { DebtPromiseApi, type DebtPromiseReminder } from '@/api/channel/debtpromise'
import { scoreLedger, sortByPriority } from './useCollectionPriority'
import {
  FOCUS,
  COPY_FOCUS,
  EXPORT_LIMIT,
  RECORD_LIMIT,
  COPY_LIMIT,
  TOUCH_KEY,
  readTouched,
  isoWeekKey,
  touchedThisWeek,
  formatExportTime,
  daysAgo,
  rateOf,
  percent,
  stuckLabel,
  stuckTagType
} from './useLedgerHelpers'
import ContractMicroBar from '../project/ContractMicroBar.vue'
import CollectionLogDialog from '../debt/CollectionLogDialog.vue'
import { openProjectDetail } from '../components/useOpenProject'
import { checkPermi } from '@/utils/permission'
import { ReceivablePlanApi, type ReceivablePlan } from '@/api/channel/receivableplan'
import { FinanceInstructionApi } from '@/api/channel/financeinstruction'
import { generateUUID } from '@/utils'
import { useUiEdition } from '@/hooks/web/useUiEdition'
import { CHANNEL_DATA_CHANGED } from '../components/agent/useAgentContext'

defineOptions({ name: 'ChannelReceivableLedger' })

/** 八期 B-01：新版操作列不再钉死（钉住的 sticky 列会压住相邻到期日文字），经典老版保持原样 */
const { isApple, isLiquid } = useUiEdition()

/** P-07：点指标带 = 切到对应筛选（再点一次回到全部） */
const pickFocus = (value: string) => {
  focus.value = focus.value === value ? 'all' : value
  handleQuery()
}

const message = useMessage()
const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<ReceivableLedger[]>([])

// E-66：排序方式（本机记忆）与催收优先级
const ledgerSort = ref<'amount' | 'priority'>(
  (localStorage.getItem('channel-ledger-sort') as 'amount' | 'priority') || 'amount'
)
watch(ledgerSort, (value) => localStorage.setItem('channel-ledger-sort', value))
const priorityOf = (row: ReceivableLedger) =>
  scoreLedger(list.value, row, { showAmount: canSeeAmount.value })
/** 金额维只有合同查看权才参与打分（与台账金额列同一口径） */
const canSeeAmount = computed(() => checkPermi(['channel:receivable-plan:query']))
/** 表格与分组都用这一份：按优先级时先排序 */
const displayRows = computed(() =>
  ledgerSort.value === 'priority' ? sortByPriority(list.value, canSeeAmount.value) : list.value
)

/** E-55：展示形态（本机记忆） */
const ledgerView = ref<'list' | 'week'>(
  (localStorage.getItem('channel-ledger-view') as 'list' | 'week') || 'list'
)
watch(ledgerView, (value) => localStorage.setItem('channel-ledger-view', value))

/** 分组视图里的「催办」：沿用抽屉（与表格行同一入口） */
const chaseRow = (row: ReceivableLedger) => {
  chaseDrawerRef.value?.open(row.contractId, row.opportunityName ?? undefined)
}
const total = ref(0)
const summary = ref<ReceivableLedgerSummary>()
/** F-25：真实逾期与「没定收款日」分开，逾期格不再写「没有超 90 天的老账」这种全称断言 */
const planStats = ref<ReceivableLedgerPlanStats>()
/** 从工作台「我这边逾期未收」跳过来时落在对应筛选上 */
const route = useRoute()
const startFocus = typeof route.query.focus === 'string' ? route.query.focus : 'all'
const focus = ref(FOCUS.some((item) => item.value === startFocus) ? startFocus : 'all')
// 页面被缓存后，从工作台「逾期未收」带新的 ?focus= 再进来也要生效
watch(
  () => [route.query.focus, route.query.neverTouched, route.query.over90],
  ([focusValue, neverValue, over90Value]) => {
    const next =
      typeof focusValue === 'string' && FOCUS.some((item) => item.value === focusValue)
        ? focusValue
        : 'all'
    const nextNever = neverValue === '1'
    const nextOver90 = over90Value === '1'
    if (next !== focus.value || nextNever !== neverTouched.value || nextOver90 !== over90.value) {
      focus.value = next
      neverTouched.value = nextNever
      over90.value = nextOver90
      handleQuery()
    }
  }
)
const channelPartyId = ref<number>()
const keyword = ref('')
/** 只看从没催过：既没催款日志也没跟进记录的单 */
const neverTouched = ref(route.query.neverTouched === '1')
/** 只看 90 天以上的老逾期：与汇总「其中 90 天以上」同口径 */
const over90 = ref(route.query.over90 === '1')
/** P1-13：不常用筛选收进「更多筛选」折叠；带筛进来时自动展开 */
const moreFilters = ref(neverTouched.value || over90.value)
const queryParams = reactive({ pageNo: 1, pageSize: 10 })
const unallocated = ref<ReceivableLedgerUnallocated[]>([])
const invoiceNoMissing = ref<ReceivableLedgerInvoiceNo[]>([])
const invoiceFormRef = ref()
const receiptFormRef = ref()
const allocateRef = ref()
const chaseDrawerRef = ref()
const collectionLogRef = ref()

// E-29 批量催办：勾选若干份合同后底部浮出操作条
interface BatchRow {
  contractId: number
  opportunityName?: string
  channelName?: string
  overdue?: number | string | null
  received?: number | string | null
  contractAmount?: number | string | null
}
const selectedRows = ref<BatchRow[]>([])
const batchBusy = ref(false)
const selectedOverdue = computed(() =>
  selectedRows.value.reduce((acc, row) => {
    const overdue = Number(row.overdue ?? 0)
    if (overdue > 0) return acc + overdue
    return acc + Math.max(0, Number(row.contractAmount ?? 0) - Number(row.received ?? 0))
  }, 0)
)
const onSelectionChange = (rows: BatchRow[]) => {
  selectedRows.value = rows ?? []
}
const clearSelection = () => {
  selectedRows.value = []
}

/** 合并复制：逐份拿 chase-draft，按渠道分组拼成一段；单份失败不影响整体 */
const batchCopyChase = async () => {
  if (!selectedRows.value.length || batchBusy.value) return
  batchBusy.value = true
  try {
    const rows = selectedRows.value.slice()
    const drafts = await Promise.all(
      rows.map((row) => ReceivableLedgerApi.chaseDraft(row.contractId).catch(() => null))
    )
    const groups = new Map<string, string[]>()
    drafts.forEach((draft, index) => {
      if (!draft?.text) return
      const key = rows[index].channelName || '未指定渠道'
      groups.set(key, [...(groups.get(key) ?? []), draft.text])
    })
    if (!groups.size) {
      ElMessage.info('选中的合同眼下都没有要催的金额')
      return
    }
    const lines: string[] = [`本周催款（${rows.length} 份合同）`, '']
    for (const [channelName, texts] of groups) {
      lines.push(`【${channelName}】`)
      lines.push(...texts, '')
    }
    const content = lines.join('\n')
    if (await copyPlainText(content)) {
      ElMessage.success(`已复制 ${groups.size} 个渠道、${rows.length} 份合同的催款话术`)
    } else {
      ElMessage.warning('复制失败，请手动选择文字复制')
    }
  } finally {
    batchBusy.value = false
  }
}

/** 标为本周已催：只记在本机（提醒自己今天不再重复催），不改台账数据 */
const batchMarkTouched = () => {
  const touched = readTouched()
  const week = isoWeekKey(new Date())
  for (const row of selectedRows.value) touched[String(row.contractId)] = week
  localStorage.setItem(TOUCH_KEY, JSON.stringify(touched))
  ElMessage.success(`已标记 ${selectedRows.value.length} 份合同为本周已催`)
  selectedRows.value = []
}
/** 催完顺手记一笔催款日志（走既有弹层，人工确认才落库） */
const onChaseLog = (draft: { opportunityId?: number | null; channelName?: string | null }) => {
  collectionLogRef.value?.open({ opportunityId: draft.opportunityId ?? undefined })
}
const invoiceNoVisible = ref(false)
const invoiceNoValue = ref('')
const invoiceNoRow = ref<ReceivableLedgerInvoiceNo>()

const canInvoice = computed(() => checkPermi(['channel:invoice:create']))
const canInstruct = computed(() => checkPermi(['channel:finance:instruction:create']))
const canReceipt = computed(() => checkPermi(['channel:receipt:create']))
const canUpdateInvoiceNo = computed(() => checkPermi(['channel:invoice:update']))

/** 通知财务开票：把「这单该开多少」作为指令发出去，财务在指令池处理，商务不直接动账本 */
const sendIssueInvoiceInstruction = async (row: ReceivableLedger) => {
  if (!row.opportunityId || !row.contractId) return
  const amount = Number(row.uninvoiced ?? 0)
  if (!(amount > 0)) {
    message.warning('这单没有可开票的金额')
    return
  }
  try {
    await ElMessageBox.confirm(
      `把「${row.opportunityName ?? '该合同'}」未开票的 ${formatMoneyExact(amount)} 通知财务开票？`,
      '通知财务开票',
      { confirmButtonText: '发给财务', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  await FinanceInstructionApi.create({
    instructionType: 'issue_invoice',
    opportunityId: row.opportunityId,
    contractId: row.contractId,
    requestedAmount: amount,
    requestKey: generateUUID()
  })
  message.success('已通知财务，去财务指令池处理')
  refresh()
}

/** 请查到账：没有登记到账权限的商务，把「该查这笔钱到没到」推给财务 */
const sendCheckReceiptInstruction = async (row: ReceivableLedger) => {
  if (!row.opportunityId || !row.contractId) return
  const amount = Number(row.overdue) > 0 ? Number(row.overdue) : Number(row.invoicedUnreceived ?? 0)
  if (!(amount > 0)) {
    message.warning('这单没有需要核对的金额')
    return
  }
  try {
    await ElMessageBox.confirm(
      `请财务核对「${row.opportunityName ?? '该合同'}」的到账（${formatMoneyExact(amount)}）？`,
      '请财务查到账',
      { confirmButtonText: '发给财务', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  await FinanceInstructionApi.create({
    instructionType: 'check_receipt',
    opportunityId: row.opportunityId,
    contractId: row.contractId,
    requestedAmount: amount,
    requestKey: generateUUID()
  })
  message.success('已通知财务查账，去财务指令池处理')
  refresh()
}

/** 导出当前筛选为 CSV：财务月末对账要落到 Excel 里逐笔核，复制文字不够用 */
/** 后端 PageParam 单页上限 200，超过直接 400；导出按 200 一页往后翻 */
const EXPORT_PAGE_SIZE = 200
const fetchAllForExport = async (limit: number) => {
  const collected: ReceivableLedger[] = []
  let pageNo = 1
  let total = 0
  while (collected.length < limit) {
    const page = await ReceivableLedgerApi.list({
      pageNo,
      pageSize: EXPORT_PAGE_SIZE,
      focus: focus.value,
      channelPartyId: channelPartyId.value,
      keyword: keyword.value || undefined,
      neverTouched: neverTouched.value || undefined,
      over90: over90.value || undefined
    })
    const pageRows = page.list ?? []
    total = Number(page.total ?? collected.length + pageRows.length)
    collected.push(...pageRows)
    if (pageRows.length < EXPORT_PAGE_SIZE || collected.length >= total) break
    pageNo += 1
  }
  return { rows: collected.slice(0, limit), total }
}
const exportFocusCsv = async () => {
  const meta = copyMeta.value
  if (!meta) return
  copying.value = true
  try {
    const LIMIT = EXPORT_LIMIT
    const data = await fetchAllForExport(LIMIT)
    const rows = (data.rows ?? []).filter((row) => meta.amount(row) > 0)
    if (!rows.length) {
      message.warning(`当前筛选没有「${meta.title}」的合同`)
      return
    }
    // 达到上限说明还有没导出的：必须明确告诉用户，不能让人以为已经导全
    const truncated = Number(data.total ?? 0) > LIMIT
    // 文件名带上筛选条件：不同筛选导出后不会互相覆盖
    const nameParts = [meta.title]
    if (neverTouched.value) nameParts.push('从没催过')
    if (over90.value) nameParts.push('90天以上')
    if (keyword.value.trim()) nameParts.push(keyword.value.trim().slice(0, 12))
    downloadCsv(
      nameParts.join('-'),
      [
        '项目',
        '渠道',
        '合同编号',
        '对接人',
        '联系电话',
        '合同额',
        '已收',
        meta.title,
        '起算日',
        '上次催(天前)',
        '卡在哪',
        '先催'
      ],
      rows.map((row) => [
        row.opportunityName,
        row.channelName,
        row.contractCode,
        row.contactName ?? '',
        row.contactPhone ?? '',
        Number(row.contractAmount ?? 0).toFixed(2),
        Number(row.received ?? 0).toFixed(2),
        meta.amount(row).toFixed(2),
        row.stuckSince ?? '',
        row.daysSinceLastTouch ?? '',
        // 导出给人看的是可回话的文案，不是 overdue / invoiced_not_received 这种代码
        stuckLabel(row.stuckWhere),
        row.primaryAction ? '先催' + stuckLabel(row.primaryAction) : ''
      ])
    )
    if (truncated) {
      message.warning(
        `总数超过 ${LIMIT}，本次只导出前 ${LIMIT} 笔；请先按渠道或关键字缩小范围再导出`
      )
    } else {
      message.success('已导出，可用 Excel 打开')
    }
  } finally {
    copying.value = false
  }
}

const collectRate = computed(() => rateOf(summary.value?.received, summary.value?.contractAmount))
const invoicedRate = computed(() =>
  rateOf(
    Number(summary.value?.received ?? 0) + Number(summary.value?.invoicedUnreceived ?? 0),
    summary.value?.contractAmount
  )
)

const count = (value: string) => summary.value?.counts?.[value] ?? 0

const copyMeta = computed(() => (COPY_FOCUS[focus.value] ? COPY_FOCUS[focus.value] : undefined))
/** 一键复制当前筛选清单：按渠道/关键字拉全部（最多 200 单），拼成一段可直接发群里的文字 */
const copying = ref(false)
const copyFocusList = async () => {
  const meta = copyMeta.value
  if (!meta) return
  copying.value = true
  try {
    // 复制清单必须与屏幕上的筛选一致，否则勾了「只看从没催过」复制出来还是全量
    const data = await ReceivableLedgerApi.list({
      pageNo: 1,
      pageSize: COPY_LIMIT,
      focus: focus.value,
      channelPartyId: channelPartyId.value,
      keyword: keyword.value || undefined,
      neverTouched: neverTouched.value || undefined,
      over90: over90.value || undefined
    })
    const rows = (data.list ?? []).filter((row) => meta.amount(row) > 0)
    if (!rows.length) {
      message.warning(`当前筛选没有「${meta.title}」的合同`)
      return
    }
    // 按分累加，避免浮点误差让清单合计与逐笔相加对不上
    const total = sumAmounts(rows.map((row) => meta.amount(row)))
    const lines = rows.map(
      (row) =>
        `· ${row.opportunityName ?? '未命名'}${row.channelName ? '（' + row.channelName + '）' : ''}` +
        `${row.contractCode ? ' 合同 ' + row.contractCode : ''}` +
        `${row.contactName ? ' 对接 ' + row.contactName + (row.contactPhone ? '(' + row.contactPhone + ')' : '') : ''}` +
        `：${meta.title} ${formatMoneyExact(meta.amount(row))}` +
        // 无 channel:debt:query 的人拿不到这一列，此时不写，避免误报「从没催过」
        `${row.daysSinceLastTouch != null ? '，上次催 ' + row.daysSinceLastTouch + ' 天前' : ''}` +
        `${row.stuckDays ? '，卡 ' + row.stuckDays + ' 天' : ''}`
    )
    const truncated = Number(data.total ?? 0) > COPY_LIMIT
    // 抬头写清这份清单是按什么筛出来的：「这一批」与「全部」是两回事，收到的人得知道
    const scopes: string[] = []
    if (keyword.value.trim()) scopes.push(`含「${keyword.value.trim()}」`)
    if (neverTouched.value) scopes.push('均未催过')
    if (over90.value) scopes.push('均逾期 90 天以上')
    const scopeText = scopes.length ? `（${scopes.join('，')}）` : ''
    const text =
      `【${meta.title}】共 ${rows.length} 单${scopeText}${truncated ? `（仅前 ${COPY_LIMIT} 笔，实际 ${data.total} 笔）` : ''}，` +
      `合计 ${formatMoneyExact(total)}\n${lines.join('\n')}`
    if (await copyPlainText(text)) {
      message.success(`「${meta.title}」清单已复制，可直接发群里`)
    } else {
      message.warning('复制失败，请手动选择文字复制')
    }
  } finally {
    copying.value = false
  }
}

// ---------------------------------------------------------------- E-81 承诺到期提醒
const promiseDue = ref<DebtPromiseReminder[]>([])
/** 只看渠道级承诺里本周内到期（含已逾期）的；按到期日从早到晚，逾期在前 */
const loadPromiseDue = async () => {
  if (!checkPermi(['channel:debt:query'])) {
    promiseDue.value = []
    return
  }
  const list: DebtPromiseReminder[] =
    (await DebtPromiseApi.dueReminders(channelPartyId.value).catch(
      (): DebtPromiseReminder[] => []
    )) ?? []
  promiseDue.value = list
    .filter(
      (item) =>
        item.daysLeft <= 7 &&
        (item.remindKind === 'overdue' ||
          item.remindKind === 'due_today' ||
          item.remindKind === 'due_soon')
    )
    .slice()
    .sort((a, b) => a.daysLeft - b.daysLeft)
    .slice(0, 5)
}

const getList = async () => {
  loading.value = true
  try {
    if (focus.value === 'unallocated') {
      unallocated.value = (await ReceivableLedgerApi.unallocated(channelPartyId.value)) ?? []
      return
    }
    if (focus.value === 'invoice_no_missing') {
      invoiceNoMissing.value =
        (await ReceivableLedgerApi.invoiceNoMissing(channelPartyId.value)) ?? []
      return
    }
    const data = await ReceivableLedgerApi.list({
      ...queryParams,
      focus: focus.value,
      channelPartyId: channelPartyId.value,
      keyword: keyword.value || undefined,
      neverTouched: neverTouched.value || undefined
    })
    list.value = data.list ?? []
    total.value = data.total ?? 0
    loadPromiseDue()
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}
const getSummary = async () => {
  const [data, stats] = await Promise.all([
    ReceivableLedgerApi.summary(),
    ReceivableLedgerApi.planStats().catch(() => undefined)
  ])
  summary.value = data
  planStats.value = stats
}
const refresh = async () => {
  await Promise.all([getList(), getSummary()])
}
const handleQuery = () => {
  queryParams.pageNo = 1
  // 「到账未核销 / 发票号待补」这两类是记录列表，不走台账筛选，勾选也无效，切过去时复位
  if (['unallocated', 'invoice_no_missing'].includes(focus.value)) {
    neverTouched.value = false
  }
  refresh()
}
/** 到账未核销合计与复制：财务周会/对账要用 */
const unallocatedTotal = computed(() => sumAmounts(unallocated.value.map((row) => row.unallocated)))
// 未核销到账里拖得最久的那笔挂了几天：从到账日算起，越久越该先核
const oldestUnallocatedDays = computed(() => {
  let max = 0
  for (const row of unallocated.value) {
    const days = daysAgo(row.receivedTime)
    if (days != null && days > max) max = days
  }
  return max
})
const copyUnallocated = async () => {
  const rows = unallocated.value.filter((row) => Number(row.unallocated ?? 0) > 0)
  if (!rows.length) {
    message.warning('没有未核销的到账')
    return
  }
  const lines = rows.map(
    (row) =>
      `· ${row.opportunityName ?? '未命名'}：到账 ${formatMoneyExact(row.amount)}，未核销 ${formatMoneyExact(row.unallocated)}${row.openPlanCount ? '' : '（还没排应收计划）'}`
  )
  const text = `【到账未核销】共 ${rows.length} 笔，合计 ${formatMoneyExact(unallocatedTotal.value)}\n${lines.join('\n')}`
  if (await copyPlainText(text)) {
    message.success('未核销清单已复制')
  } else {
    message.warning('复制失败，请手动选择文字复制')
  }
}

/** 待补票号合计与复制：导入老账时对账要用 */
const invoiceNoTotal = computed(() => sumAmounts(invoiceNoMissing.value.map((row) => row.amount)))
const copyInvoiceNoMissing = async () => {
  const rows = invoiceNoMissing.value
  if (!rows.length) {
    message.warning('没有待补发票号的记录')
    return
  }
  const lines = rows.map(
    (row) =>
      `· ${row.opportunityName ?? '未命名'}${row.channelName ? '（' + row.channelName + '）' : ''}${row.contractCode ? ' 合同 ' + row.contractCode : ''}：${formatMoneyExact(row.amount)}${row.issuedDate ? '，开票 ' + row.issuedDate : ''}`
  )
  const text = `【待补发票号】共 ${rows.length} 张，合计 ${formatMoneyExact(invoiceNoTotal.value)}\n${lines.join('\n')}`
  if (await copyPlainText(text)) {
    message.success('待补清单已复制')
  } else {
    message.warning('复制失败，请手动选择文字复制')
  }
}

/** 到账未核销导出：财务逐笔核到账要落到 Excel */
const exportUnallocated = () => {
  const rows = unallocated.value.filter((row) => Number(row.unallocated ?? 0) > 0)
  if (!rows.length) {
    message.warning('没有未核销的到账')
    return
  }
  downloadCsv(
    '到账未核销',
    ['项目', '到账金额', '未核销', '能核到哪', '到账时间'],
    rows.map((row) => [
      row.opportunityName,
      Number(row.amount ?? 0).toFixed(2),
      Number(row.unallocated ?? 0).toFixed(2),
      Number(row.openPlanCount) > 0 ? `还有 ${row.openPlanCount} 期没收清` : '还没排应收计划',
      formatExportTime(row.receivedTime)
    ])
  )
  message.success('已导出，可用 Excel 打开')
}

/** 待补发票号导出：补票号时按表核对更省事 */
const exportInvoiceNoMissing = () => {
  const rows = invoiceNoMissing.value
  if (!rows.length) {
    message.warning('没有待补发票号的记录')
    return
  }
  downloadCsv(
    '待补发票号',
    ['项目', '渠道', '合同编号', '金额', '开票日期'],
    rows.map((row) => [
      row.opportunityName,
      row.channelName,
      row.contractCode,
      Number(row.amount ?? 0).toFixed(2),
      row.issuedDate ?? ''
    ])
  )
  message.success('已导出，可用 Excel 打开')
}

/** 从逾期分布点渠道：切到「逾期」筛选并筛该渠道 */
const pickChannel = (channelId?: number) => {
  channelPartyId.value = channelId
  focus.value = 'overdue'
  handleQuery()
}
const resetQuery = () => {
  channelPartyId.value = undefined
  keyword.value = ''
  focus.value = 'all'
  // 第 101 轮加了这个勾选框后漏了复位，点「重置」后仍被「只看从没催过」限制着
  neverTouched.value = false
  over90.value = false
  handleQuery()
}

// 当前列表的合同额 / 已收 / 逾期合计：逐行看金额，合计要自己加，这里直接给
const ledgerTotals = computed(() => {
  const rows = list.value
  return {
    count: rows.length,
    contract: sumAmounts(rows.map((row) => row.contractAmount)),
    received: sumAmounts(rows.map((row) => row.received)),
    overdue: sumAmounts(rows.map((row) => row.overdue))
  }
})

const openOpportunity = async (row: ReceivableLedger) => {
  if (!row.opportunityId) return
  const opportunity = await OpportunityApi.getOpportunity(row.opportunityId)
  openProjectDetail(opportunity?.id)
}
const openInvoice = async (row: ReceivableLedger) => {
  if (!row.contractId) return
  const base = { opportunityId: row.opportunityId ?? undefined, contractId: row.contractId }
  const plans = (await ReceivableLedgerApi.invoicePlans(row.contractId)) ?? []
  // 只有一期计划时直接锁定它；多期时打开表单让用户在合同内选
  if (plans.length === 1) {
    invoiceFormRef.value?.open('create', undefined, { ...base, receivablePlanId: plans[0].id })
    return
  }
  if (plans.length > 1) {
    invoiceFormRef.value?.open('create', undefined, base)
    return
  }
  // 没有计划：开票必须挂在某一期应收计划上，先按合同额补建一期全款
  try {
    await ElMessageBox.confirm(
      '这份合同还没有应收计划。开票必须挂在某一期应收计划上，先按合同额建一期「全款」计划，再开票。',
      '先建应收计划',
      { confirmButtonText: '建计划并开票', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }
  const planId = await ReceivableLedgerApi.createFullPlan(row.contractId)
  message.success('已建一期全款应收计划')
  invoiceFormRef.value?.open('create', undefined, { ...base, receivablePlanId: planId })
}
// ---------------------------------------------------------------- E-71 应收拼图
/** 已展开过的合同 -> 期次（只查一次，不点不查） */
const contractPlans = ref<Record<number, ReceivablePlan[]>>({})
const plansOf = (contractId: number) => contractPlans.value[contractId] ?? []

/** 展开行时按合同拉这份合同的全部期次；拉过就不再拉 */
const onExpandPlans = async (row: ReceivableLedger, expandedRows: ReceivableLedger[]) => {
  const opened = expandedRows.some((item) => item.contractId === row.contractId)
  if (!opened || contractPlans.value[row.contractId]) return
  const page = await ReceivablePlanApi.getReceivablePlanPage({
    contractId: row.contractId,
    pageNo: 1,
    pageSize: 50
  })
  const list: ReceivablePlan[] = (page?.list ?? [])
    .slice()
    .sort((a: ReceivablePlan, b: ReceivablePlan) => (a.installmentNo ?? 0) - (b.installmentNo ?? 0))
  contractPlans.value = { ...contractPlans.value, [row.contractId]: list }
}

/** 点拼图里某一期：没开票的直接去开票，开了票的去到账 */
const openPlanReceipt = (plan: ReceivablePlan) => {
  const row = list.value.find((item) => item.contractId === plan.contractId)
  if (!row) return
  if (Number(plan.invoicedAmount ?? 0) <= 0) {
    invoiceFormRef.value?.open('create', undefined, {
      opportunityId: row.opportunityId ?? undefined,
      contractId: row.contractId,
      receivablePlanId: plan.id
    })
    return
  }
  openReceipt(row)
}

const openReceipt = async (row: ReceivableLedger) => {
  if (!row.opportunityId) return
  receiptFormRef.value?.open('create', undefined, {
    opportunityId: row.opportunityId,
    contractId: row.contractId
  })
}
const allocate = (row: ReceivableLedgerUnallocated) => {
  allocateRef.value?.open({ receiptId: row.receiptId, amount: row.unallocated ?? undefined })
}
/** 单行一键催办：按真实到期期次与发票号生成话术 */
const openChase = (row: ReceivableLedger) => {
  if (!row.contractId) return
  chaseDrawerRef.value?.setLogEnabled?.(true)
  chaseDrawerRef.value?.open(row.contractId, row.opportunityName)
}
const fillInvoiceNo = (row: ReceivableLedgerInvoiceNo) => {
  invoiceNoRow.value = row
  invoiceNoValue.value = ''
  invoiceNoVisible.value = true
}
const submitInvoiceNo = async () => {
  const row = invoiceNoRow.value
  if (!row || !invoiceNoValue.value.trim()) {
    message.warning('请输入发票号')
    return
  }
  await InvoiceApi.updateInvoiceNo(row.invoiceId, row.lockVersion ?? 0, invoiceNoValue.value.trim())
  message.success('已补录发票号')
  invoiceNoVisible.value = false
  refresh()
}

const refreshOnChange = () => refresh()
onMounted(async () => {
  await refresh()
  window.addEventListener(CHANNEL_DATA_CHANGED, refreshOnChange)
})
onUnmounted(() => window.removeEventListener(CHANNEL_DATA_CHANGED, refreshOnChange))
</script>

<style lang="scss" scoped>
/* 七期 A-08：资金横梁（5 格 0.5px 半截竖切线 + 圆角微轨） */
.ledger-summary {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  align-items: stretch;
  margin-bottom: 12px;
}

.fund-cell {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
  padding: 6px 14px 12px;

  &:first-child {
    padding-left: 2px;
  }

  & + &::before {
    position: absolute;
    top: 6px;
    bottom: 14px;
    left: 0;
    width: 0.5px;
    content: '';
    background: var(--ap-line, var(--el-border-color-lighter));
  }
}

.fund-cell.is-clickable {
  cursor: pointer;
  border-bottom: 2px solid transparent;

  &:hover .fund-cell__label {
    color: var(--el-color-primary);
  }

  &.is-active {
    border-bottom-color: var(--ap-cobalt, var(--el-color-primary));

    .fund-cell__label {
      color: var(--ap-cobalt, var(--el-color-primary));
    }
  }
}

.fund-cell__label {
  display: inline-flex;
  gap: 5px;
  align-items: center;
  font-size: 12px;
  color: var(--ap-ink-2, var(--el-text-color-secondary));
}

.fund-cell__value {
  overflow: hidden;
  font-family: var(--ap-font-num, inherit);
  font-size: 20px;
  font-weight: 500;
  line-height: 1.2;
  color: var(--ap-ink-1, var(--el-text-color-primary));
  font-variant-numeric: tabular-nums;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.fund-cell.is-amber .fund-cell__value {
  color: var(--ap-amber, var(--el-color-warning));
}

.fund-cell.is-ruby .fund-cell__value {
  color: var(--ap-ruby, var(--el-color-danger));
}

.fund-cell.is-emerald .fund-cell__value {
  color: var(--ap-emerald, var(--el-color-success));
}

.fund-cell__hint {
  /* 允许两行：单行省略会把「只算有约定日的计划 · 10 期没定收款日」切成「10 期…」 */
  display: -webkit-box;
  overflow: hidden;
  font-size: 11.5px;
  line-height: 1.45;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;

  &.is-danger {
    color: var(--ap-ruby, var(--el-color-danger));
  }
}

/* 3.5px 圆角资金微轨：浅槽 + 语义色进度 */
.fund-cell__rail {
  height: 3.5px;
  margin-top: 2px;
  overflow: hidden;
  background: var(--ap-bg-well, var(--el-fill-color));
  border-radius: 2px;

  i {
    display: block;
    height: 100%;
    background: var(--ap-cobalt, var(--el-color-primary));
    border-radius: 2px;
    transition: width 0.3s ease;
  }
}

.fund-cell.is-emerald .fund-cell__rail i {
  background: var(--ap-emerald, var(--el-color-success));
}

.fund-cell.is-amber .fund-cell__rail i {
  background: var(--ap-amber, var(--el-color-warning));
}

@media (max-width: 1100px) {
  .ledger-summary {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

.invoice-no-ctx {
  margin-bottom: 10px;
  font-size: 13px;
  line-height: 1.7;
}

.invoice-no-amt {
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-regular);
}

.ledger-never {
  margin-right: 4px;
}

.ledger-more {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
}

.ledger-more-btn {
  padding: 0;
}

.ledger-by-channel {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px;
  margin-bottom: 10px;
  font-size: 12px;
}

.ledger-focus {
  margin-bottom: 12px;
}

.ledger-filter {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
}

.ledger-over90 {
  display: block;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  font-style: normal;
}

/* 汇总里的「其中 90 天以上」可直接点进筛选，给个手型 */
.ledger-over90.is-clickable {
  cursor: pointer;
}

.ledger-over90.is-clickable:hover {
  color: var(--el-color-primary);
}

.ledger-empty {
  padding: 18px 0;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.ledger-help__label {
  cursor: help;
  border-bottom: 1px dashed var(--el-border-color);
}

.ledger-muted {
  color: var(--el-text-color-placeholder);
  font-size: 12px;
}

.ledger-danger {
  color: var(--el-color-danger);
}

.ledger-warning {
  color: var(--el-color-warning);
}

/* F-25：拖得久（≥30 天）用琥珀警示色，和「逾期」的危险红区分开，不让人把「天数列红」当成逾期 */
.ledger-aging {
  color: var(--el-color-warning);
  font-variant-numeric: tabular-nums;
}
</style>

<style lang="scss" scoped>
.ledger-totals {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  margin-bottom: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}

/* E-29：本周已催小标记 */
.ledger-touched {
  margin-left: 6px;
  padding: 0 5px;
  font-size: 11px;
  line-height: 16px;
  color: var(--el-color-success);
  background: var(--el-color-success-light-9);
  border-radius: 3px;
}

/* V-02：页头 */
.ledger-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 10px;
  margin-bottom: 12px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.ledger-head__text {
  display: flex;
  align-items: baseline;
  gap: 10px;
  min-width: 0;

  h2 {
    margin: 0;
    font-size: 16px;
    font-weight: 600;
    color: var(--el-text-color-primary);
  }

  span {
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }
}

.ledger-head__actions {
  display: flex;
  gap: 8px;
  flex: none;
}

/* V-02：名称单行省略；金额格只两层；卡在哪带优先级提示 */
/* V-02 复评：el-button 自带内边距/负外边距会把首字挤到列外，这里改回普通文本链接样式 */
.ledger-name {
  display: inline-flex;
  max-width: 100%;
  margin: 0;
  padding: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  vertical-align: bottom;
  text-align: left;

  :deep(> span) {
    display: block;
    max-width: 100%;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}

.ledger-ops {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  white-space: nowrap;

  :deep(.el-button + .el-button) {
    margin-left: 0;
  }
}

.ledger-money {
  white-space: nowrap;
  font-size: 12px;

  &__sep {
    margin: 0 3px;
    color: var(--el-text-color-placeholder);
  }
}

.ledger-stuck {
  display: inline-flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
  max-width: 100%;

  &__sub {
    display: -webkit-box;
    font-size: 11px;
    line-height: 1.3;
    white-space: normal;
    overflow: hidden;
    text-overflow: ellipsis;
    -webkit-line-clamp: 2;
    -webkit-box-orient: vertical;
    max-width: 100%;
  }
}

.ledger-pri-tip {
  max-width: 220px;
  font-size: 12px;
  line-height: 1.7;

  &__head {
    font-weight: 600;
    margin-bottom: 2px;
  }
}

.ledger-expand {
  padding: 0 4px;
}

.ledger-expand__foot {
  margin-top: 6px;
  font-size: 12px;
  color: var(--el-text-color-secondary);

  b {
    color: var(--el-text-color-regular);
    font-variant-numeric: tabular-nums;
  }
}

.ledger-expand__sep {
  margin: 0 6px;
  color: var(--el-text-color-placeholder);
}

/* 七期：起算日整段不可拆行，否则 2026-10-19 会被断成「2026- / 10-19」 */
/* 真机上 98px 列会裁掉末位数字：负边距抵掉单元格 12px 内边距，让整段完整落格 */
.ledger-days__since {
  font-size: 11px;
  white-space: nowrap;
  letter-spacing: 0;
  margin: 0 -6px;
}

/* R1-15：「N 天」与「天前」不折行，起算日期不被列宽截断（经典老版保持原样） */
html[data-ui-edition='liquid'] .ledger-days__ago {
  white-space: nowrap;
}

html[data-ui-edition='liquid'] .ledger-days__since {
  overflow: visible;
  margin: 0 -8px;
}

/* E-66：按金额 / 按优先级 切换 */
.ledger-sort-toggle {
  display: inline-flex;
  gap: 2px;
  margin-left: 8px;
  padding: 2px;
  background: var(--el-fill-color-light);
  border-radius: 6px;

  button {
    height: 22px;
    padding: 0 10px;
    font-size: 12px;
    color: var(--el-text-color-regular);
    background: transparent;
    border: none;
    border-radius: 4px;
    cursor: pointer;

    &.is-active {
      color: var(--el-color-primary);
      background: var(--el-bg-color);
      font-weight: 500;
    }
  }
}

/* E-55：列表 / 按到期周 切换 */
.ledger-view-toggle {
  display: inline-flex;
  gap: 2px;
  margin-left: auto;
  padding: 2px;
  background: var(--el-fill-color-light);
  border-radius: 6px;

  button {
    height: 22px;
    padding: 0 10px;
    font-size: 12px;
    color: var(--el-text-color-regular);
    background: transparent;
    border: none;
    border-radius: 4px;
    cursor: pointer;

    &.is-active {
      color: var(--el-color-primary);
      background: var(--el-bg-color);
      font-weight: 500;
    }
  }
}
</style>

<style lang="scss" scoped>
/* ------------------------------------------------------------------ */
/* 九期 Phase 3：回款台账 LiquidGlass 令牌体系（classic 老版零污染）    */
/* ------------------------------------------------------------------ */

/* 页头：标题走字阶，底部一条细分割线 */
html[data-ui-edition='liquid'] .ledger-head {
  border-bottom-color: var(--line);
}

html[data-ui-edition='liquid'] .ledger-head__text h2 {
  font-size: 18px;
  font-weight: 600;
  color: var(--tx);
}

html[data-ui-edition='liquid'] .ledger-head__text span {
  color: var(--tx3);
}

/* 资金横梁：0.5px 竖切线 + 语义分层（已收绿 / 开票未收警示 / 逾期危险） */
html[data-ui-edition='liquid'] .fund-cell + .fund-cell::before {
  background: var(--line2);
}

html[data-ui-edition='liquid'] .fund-cell__label {
  color: var(--tx2);
}

html[data-ui-edition='liquid'] .fund-cell__value {
  color: var(--tx);
  font-variant-numeric: tabular-nums;
  font-feature-settings: 'tnum' 1;
}

html[data-ui-edition='liquid'] .fund-cell.is-emerald .fund-cell__value {
  color: var(--ok);
}

html[data-ui-edition='liquid'] .fund-cell.is-amber .fund-cell__value {
  color: var(--warn);
}

html[data-ui-edition='liquid'] .fund-cell.is-ruby .fund-cell__value {
  color: var(--bad);
}

html[data-ui-edition='liquid'] .fund-cell__hint {
  color: var(--tx3);
}

html[data-ui-edition='liquid'] .fund-cell__hint.is-danger {
  color: var(--bad);
}

html[data-ui-edition='liquid'] .fund-cell.is-clickable:hover .fund-cell__label,
html[data-ui-edition='liquid'] .fund-cell.is-clickable.is-active .fund-cell__label {
  color: var(--ac);
}

html[data-ui-edition='liquid'] .fund-cell.is-clickable.is-active {
  border-bottom-color: var(--ink-ctl);
}

/* 合计带与切换器：克制磨砂玻璃胶囊底衬（暗黑极光下不再被亮青底淹没）+ 单色选中 */
html[data-ui-edition='liquid'] .ledger-totals {
  padding: 6px 12px;
  color: var(--tx2);
  background: var(--glass-surface);
  -webkit-backdrop-filter: blur(12px);
  backdrop-filter: blur(12px);
  border: 1px solid var(--line);
  border-radius: 12px;
}

/* 快捷筛选标签条：选中态高对比（暗黑极光下选中 / 未选中一眼分清） */
html[data-ui-edition='liquid'] .ledger-focus :deep(.el-radio-button__inner) {
  background: transparent;
  border-color: var(--line);
}

html[data-ui-edition='liquid']
  .ledger-focus
  :deep(.el-radio-button__original-radio:checked + .el-radio-button__inner) {
  color: var(--ink-ctl-tx);
  background: var(--ink-ctl);
  border-color: var(--ink-ctl);
  box-shadow: none;
}

/* 只看从没催过 / 只看 90 天：文字克制不刺眼，暗黑下保持清晰 */
html[data-ui-edition='liquid'] .ledger-never.el-checkbox {
  color: var(--tx);
}

html[data-ui-edition='liquid'] .ledger-never :deep(.el-checkbox__label) {
  color: var(--tx);
}

html[data-ui-edition='liquid'] .ledger-totals b {
  color: var(--tx);
  font-variant-numeric: tabular-nums;
  font-feature-settings: 'tnum' 1;
}

html[data-ui-edition='liquid'] .ledger-sort-toggle,
html[data-ui-edition='liquid'] .ledger-view-toggle {
  background: var(--trk);
  border-radius: 8px;
}

html[data-ui-edition='liquid'] .ledger-sort-toggle button,
html[data-ui-edition='liquid'] .ledger-view-toggle button {
  color: var(--tx2);
  border-radius: 6px;
}

html[data-ui-edition='liquid'] .ledger-sort-toggle button.is-active,
html[data-ui-edition='liquid'] .ledger-view-toggle button.is-active {
  font-weight: 600;
  color: var(--tx);
  background: var(--pill);
  box-shadow: var(--pillsh);
}

/* 表格文字与语义色 */
html[data-ui-edition='liquid'] .ledger-muted,
html[data-ui-edition='liquid'] .ledger-days__since,
html[data-ui-edition='liquid'] .ledger-expand__foot {
  color: var(--tx3);
}

html[data-ui-edition='liquid'] .ledger-expand__foot b {
  color: var(--tx);
}

html[data-ui-edition='liquid'] .ledger-danger {
  color: var(--bad);
}

html[data-ui-edition='liquid'] .ledger-warning {
  color: var(--warn);
}

html[data-ui-edition='liquid'] .ledger-touched {
  color: var(--ok);
  background: var(--ok-s);
  border-radius: 999px;
}

html[data-ui-edition='liquid'] .ledger-money,
html[data-ui-edition='liquid'] .ch-num {
  font-variant-numeric: tabular-nums;
  font-feature-settings: 'tnum' 1;
}

html[data-ui-edition='liquid'] .ledger-money__sep,
html[data-ui-edition='liquid'] .ledger-expand__sep {
  color: var(--tx-ph);
}

/* 主汇总卡 + 台账表格容器：透明底 + 圆角 --r（classic 老版零污染，固定列实底规则不动） */
html[data-ui-edition='liquid'] .ledger-summary {
  background: transparent;
  border-radius: var(--r);
}

html[data-ui-edition='liquid'] .ledger-table-wrap {
  padding: 6px 4px;
  background: transparent;
  border-radius: var(--r);
}

html[data-ui-edition='liquid'] .ledger-table-wrap :deep(.el-table .cell) {
  padding: 0 8px;
}

html[data-ui-edition='liquid'] .ledger-table-wrap .ledger-ops {
  gap: 6px;
}
</style>
