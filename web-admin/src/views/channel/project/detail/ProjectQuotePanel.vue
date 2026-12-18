<template>
  <section v-if="isGroupTab('quote')" id="opp-section-quote" class="opp-section">
    <div class="opp-section__head">
      <span class="opp-section__title">报价 {{ quotes.length }}</span>
      <span class="opp-section__actions">
        <el-button
          link
          type="primary"
          size="small"
          v-hasPermi="['channel:quote-version:create']"
          @click="emit('add')"
        >
          <Icon icon="ep:price-tag" class="mr-4px" /> 新建版本
        </el-button>
      </span>
    </div>
    <DealReferencePanel
      v-if="opportunityId && checkPermi(['channel:debt:query'])"
      :opportunity-id="opportunityId"
      :channel-party-id="channelPartyId"
      :cost-price="cost"
      :agreed-price="agreed"
      :contract-amount="contract"
    />
    <el-table v-if="quotes.length" :data="quotes" :stripe="true" size="small">
      <el-table-column label="版本" align="center" prop="versionNo" width="80" />
      <el-table-column
        v-if="canSecret"
        label="我方成本"
        align="right"
        prop="ourCostAmount"
        min-width="110"
      >
        <template #default="scope">{{ formatMoneyExact(scope.row.ourCostAmount) }}</template>
      </el-table-column>
      <el-table-column
        v-if="canSecret"
        label="结算报价"
        align="right"
        prop="channelSettlementAmount"
        min-width="110"
      >
        <template #default="scope">{{
          formatMoneyExact(scope.row.channelSettlementAmount)
        }}</template>
      </el-table-column>
      <el-table-column v-if="canSecret" label="我方毛利" align="right" min-width="110">
        <template #default="scope">{{
          formatMoneyExact(margin(scope.row.channelSettlementAmount, scope.row.ourCostAmount))
        }}</template>
      </el-table-column>
      <el-table-column label="对外报价" align="right" prop="channelExternalAmount" min-width="110">
        <template #default="scope">{{
          formatMoneyExact(scope.row.channelExternalAmount)
        }}</template>
      </el-table-column>
      <el-table-column label="状态" align="center" prop="status">
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_QUOTE_VERSION_STATUS" :value="scope.row.status" />
        </template>
      </el-table-column>
      <el-table-column
        label="发送时间"
        align="center"
        prop="sentTime"
        :formatter="dateTimeFormatter"
        min-width="160"
      />
      <el-table-column label="操作" align="center" width="170" fixed="right">
        <template #default="scope">
          <template v-if="scope.row.status === 'draft'">
            <el-button
              link
              type="primary"
              v-hasPermi="['channel:quote-version:update']"
              @click="emit('edit', scope.row.id)"
            >
              编辑
            </el-button>
            <el-button
              link
              type="primary"
              v-hasPermi="['channel:quote-version:change-status']"
              @click="emit('status', scope.row, 'sent')"
            >
              发送
            </el-button>
          </template>
          <template v-else-if="scope.row.status === 'sent'">
            <el-button
              link
              type="success"
              v-hasPermi="['channel:quote-version:change-status']"
              @click="emit('status', scope.row, 'confirmed')"
            >
              客户确认
            </el-button>
            <el-button
              link
              type="danger"
              v-hasPermi="['channel:quote-version:change-status']"
              @click="emit('status', scope.row, 'rejected')"
            >
              驳回
            </el-button>
          </template>
          <el-button
            v-else-if="scope.row.status === 'confirmed'"
            link
            type="primary"
            v-hasPermi="['channel:contract:create']"
            @click="emit('contract', scope.row.id, scope.row.channelPartyId ?? undefined)"
          >
            据此建合同
          </el-button>
        </template>
      </el-table-column>
    </el-table>
  </section>
</template>

<script setup lang="ts">
import type { QuoteVersion } from '@/api/channel/quoteversion'
import { DICT_TYPE } from '@/utils/dict'
import { checkPermi } from '@/utils/permission'
import { dateTimeFormatter, formatMoneyExact } from '../../components/useChannelFormat'
import { useChannelPerm } from '../../components/useChannelPerm'
import DealReferencePanel from '../../opportunity/DealReferencePanel.vue'

/** 「谈」组：报价版本列表；底价三列仅总控可见（读脱敏的服务端兜底，前端只做列隐藏） */
defineOptions({ name: 'ProjectQuotePanel' })

defineProps<{
  quotes: QuoteVersion[]
  isGroupTab: (tab: string) => boolean
  opportunityId?: number
  channelPartyId?: number | null
  cost?: number | null
  agreed?: number | null
  contract?: number | null
}>()
const emit = defineEmits<{
  add: []
  edit: [id: number]
  status: [row: QuoteVersion, status?: string]
  contract: [quoteVersionId: number, channelPartyId?: number]
}>()

const { canSecret } = useChannelPerm()

/** 毛利 = 结算价 - 成本；任一未知则未知（不把空当 0） */
const margin = (settlement?: number | string | null, cost?: number | string | null) => {
  if (settlement === null || settlement === undefined || cost === null || cost === undefined) {
    return null
  }
  return Math.round((Number(settlement) - Number(cost)) * 100) / 100
}
</script>

<style scoped src="./section.css"></style>
