<template>
  <div ref="rootRef" class="st">
    <h1>对 账 单</h1>
    <div class="st-meta">
      <span>编号：{{ data.statementNo }}</span>
      <span>对账截至：{{ data.asOfDate }}</span>
    </div>
    <div class="st-meta">
      <span>我方：{{ data.ourName }}</span>
      <span>对方：{{ data.channelName }}</span>
    </div>

    <h2>一、项目差额明细</h2>
    <table>
      <thead>
        <tr>
          <th>序号</th>
          <th>项目</th>
          <th class="n">成本价</th>
          <th class="n">约定价</th>
          <th class="n">合同价</th>
          <th class="n">开发成本差额</th>
          <th class="n">实际收款差额</th>
          <th class="n">小计</th>
          <th>约定价凭证</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="(row, index) in data.projects" :key="row.opportunityId">
          <td>{{ index + 1 }}</td>
          <td>{{ row.name }}</td>
          <td class="n">{{ yuan(row.costPrice) }}</td>
          <td class="n">{{ yuan(row.agreedPrice) }}</td>
          <td class="n">{{ yuan(row.contractAmount) }}</td>
          <td class="n">{{ yuan(row.costGap) }}</td>
          <td class="n">{{ yuan(row.collectionGap) }}</td>
          <td class="n">{{ yuan(row.subtotal) }}</td>
          <td>{{ row.evidence || '—' }}</td>
        </tr>
        <tr v-if="!data.projects.length">
          <td colspan="9" class="st-muted">没有差额</td>
        </tr>
      </tbody>
      <tfoot>
        <tr>
          <td colspan="5">合计</td>
          <td class="n">{{ yuan(data.totals.costGap) }}</td>
          <td class="n">{{ yuan(data.totals.collectionGap) }}</td>
          <td class="n">{{ yuan(data.totals.owed) }}</td>
          <td></td>
        </tr>
      </tfoot>
    </table>

    <template v-if="data.negatives.length">
      <h2>二、合同价高于约定价的项目（单独列示，不抵扣）</h2>
      <table>
        <thead>
          <tr>
            <th>项目</th>
            <th class="n">约定价</th>
            <th class="n">合同价</th>
            <th class="n">差额</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in data.negatives" :key="row.name">
            <td>{{ row.name }}</td>
            <td class="n">{{ yuan(row.agreedPrice) }}</td>
            <td class="n">{{ yuan(row.contractAmount) }}</td>
            <td class="n">{{ yuan(row.amount) }}</td>
          </tr>
        </tbody>
      </table>
    </template>

    <h2>{{ data.negatives.length ? '三' : '二' }}、留存利润（单独列示，不抵扣）</h2>
    <table>
      <thead>
        <tr>
          <th>项目 / 事项</th>
          <th>日期</th>
          <th class="n">金额</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="row in data.retained.projects" :key="'p' + row.name">
          <td>{{ row.name }}（{{ row.origin === 'excel' ? '双方确认' : '约定价高于成本价' }}）</td>
          <td>—</td>
          <td class="n">{{ yuan(row.amount) }}</td>
        </tr>
        <tr v-for="(row, index) in data.retained.entries" :key="'e' + index">
          <td
            >{{ row.direction === 'out' ? '支出' : '补记'
            }}{{ row.purpose ? '：' + row.purpose : '' }}</td
          >
          <td>{{ row.date }}</td>
          <td class="n">{{ row.direction === 'out' ? '−' : '' }}{{ yuan(row.amount) }}</td>
        </tr>
        <tr v-if="!data.retained.projects.length && !data.retained.entries.length">
          <td colspan="3" class="st-muted">无</td>
        </tr>
      </tbody>
      <tfoot>
        <tr>
          <td colspan="2">留存利润余额</td>
          <td class="n">{{ yuan(data.retained.balance) }}</td>
        </tr>
      </tfoot>
    </table>

    <h2>{{ data.negatives.length ? '四' : '三' }}、已还款</h2>
    <table>
      <thead>
        <tr>
          <th>日期</th>
          <th class="n">金额</th>
          <th>说明</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="(row, index) in data.repayments" :key="index">
          <td>{{ row.date }}</td>
          <td class="n">{{ yuan(row.amount) }}</td>
          <td>{{ row.remark || '' }}</td>
        </tr>
        <tr v-if="!data.repayments.length">
          <td colspan="3" class="st-muted">无</td>
        </tr>
      </tbody>
    </table>

    <div class="st-total">
      <span>差额合计 {{ yuan(data.totals.owed) }}</span>
      <span>已还 {{ yuan(data.totals.repaid) }}</span>
      <span
        >截至 {{ data.asOfDate }} 尚欠 <b>{{ yuan(data.totals.outstanding) }}</b> 元</span
      >
    </div>

    <ol class="st-notes">
      <li v-for="(note, index) in data.notes" :key="index">{{ note }}</li>
    </ol>

    <div class="st-sign">
      <div>我方（盖章）：{{ data.ourName }}<br />经办人：<br />日期：</div>
      <div>对方（盖章）：{{ data.channelName }}<br />经办人：<br />日期：</div>
    </div>
    <div class="st-muted" style="margin-top: 10px">生成时间 {{ data.generatedTime }}</div>
  </div>
</template>

<script setup lang="ts">
import type { StatementSnapshot } from '@/api/channel/statement'
import { ensureStatementStyle, yuan } from './statementStyle'

/** 对账单正文（预览、打印共用） */
defineOptions({ name: 'ChannelStatementView' })

defineProps<{ data: StatementSnapshot }>()
const rootRef = ref<HTMLElement>()
ensureStatementStyle()
defineExpose({ html: () => rootRef.value?.outerHTML ?? '' })
</script>
