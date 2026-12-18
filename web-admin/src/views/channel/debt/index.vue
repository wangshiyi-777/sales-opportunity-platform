<template>
  <div class="debt" v-loading="loading">
    <!-- 渠道切换：每个渠道显示还欠 -->
    <div class="debt-channels">
      <div
        class="debt-channel"
        :class="{ 'is-active': channel === undefined }"
        @click="selectChannel(undefined)"
      >
        <span>全部渠道</span>
        <b>{{ formatMoneyExact(total?.outstandingAmount) }}</b>
      </div>
      <div
        v-for="item in channels"
        :key="item.channelPartyId ?? 0"
        class="debt-channel"
        :class="{ 'is-active': channel === item.channelPartyId }"
        @click="selectChannel(item.channelPartyId ?? 0)"
      >
        <span>{{ item.channelName }}</span>
        <!-- 只有还款没有项目的渠道（如未分配还款 / 代还渠道）：不显示负的还欠，改说「已还未分配 X」 -->
        <b v-if="isRepaymentOnly(item)">—</b>
        <b v-else>{{ formatMoneyExact(item.outstandingAmount) }}</b>
        <em v-if="isRepaymentOnly(item)">已还未分配 {{ formatWan(item.repaidAmount) }}</em>
        <em v-else>{{ item.projectCount }} 个项目</em>
        <!-- E-13：任意渠道悬浮出「复制对账单」，按项目拼好可直接发渠道负责人 -->
        <span
          class="debt-channel__copy"
          title="复制这个渠道的对账核对单"
          @click.stop="copyStatement(item)"
        >
          复制对账单
        </span>
      </div>
      <div class="ml-auto flex gap-8px">
        <el-button
          type="warning"
          plain
          v-hasPermi="['channel:debt:collection-pack']"
          @click="packRef.open(channel)"
        >
          <Icon icon="ep:files" class="mr-4px" /> 催款材料包
        </el-button>
        <!-- E-74：把「截至此刻还欠多少」锁成一句话复制走 -->
        <DebtSnapshotLock
          v-hasPermi="['channel:debt:query']"
          :scope-name="channel === undefined ? '全部渠道' : channelLabel"
          :outstanding="Number(total?.outstandingAmount ?? 0)"
          :overdue="currentOverdue"
          :loaded-at="loadedAt"
        />
        <el-button
          type="primary"
          plain
          v-hasPermi="['channel:debt:query']"
          @click="statementRef.open(channel, channel === undefined ? '' : channelLabel)"
        >
          <Icon icon="ep:document" class="mr-4px" /> 对账单
        </el-button>
        <!-- E-59：周会用——把当前范围的风险项目拼成一段文字复制 -->
        <el-button
          plain
          title="把当前筛选出的欠款项目拼成一段文字，周会直接念/发群里"
          @click="copyRiskDigest"
        >
          <Icon icon="ep:copy-document" class="mr-4px" /> 复制风险清单
        </el-button>
        <!-- 渠道级工具：都按当前选中的渠道打开，不再各占一个菜单 -->
        <el-dropdown trigger="click" @command="openTool">
          <el-button> 更多 <Icon icon="ep:arrow-down" class="ml-4px" /> </el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item
                v-for="item in visibleTools"
                :key="item.key"
                :command="item.key"
                :divided="item.divided"
              >
                {{ item.label }}
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
    </div>

    <!-- 汇总 -->
    <div class="debt-summary" :class="{ cd: isLiquid }" :data-glass="isLiquid ? 'card' : undefined">
      <div class="debt-main">
        <div class="debt-main__label">{{ channelLabel }}还欠我们</div>
        <div v-if="summary && isRepaymentOnly(summary)" class="debt-main__value">—</div>
        <div v-else class="debt-main__value">{{
          formatMoneyExact(summary?.outstandingAmount)
        }}</div>
        <div class="debt-main__hint">
          <template v-if="summary && isRepaymentOnly(summary)"
            >已还未分配 {{ formatWan(summary.repaidAmount) }}（这个渠道没有在账项目）</template
          >
          <template v-else>
            欠款合计 {{ formatMoneyExact(summary?.owedAmount) }} − 已还
            {{ formatMoneyExact(summary?.repaidAmount) }}
          </template>
        </div>
      </div>
      <div class="debt-cell">
        <div class="debt-cell__label">开发成本差额</div>
        <div class="debt-cell__value">{{ formatMoneyExact(summary?.costGapAmount) }}</div>
        <div class="debt-cell__hint">成本价 − 约定价 · {{ summary?.costGapCount ?? 0 }} 个项目</div>
      </div>
      <div class="debt-cell">
        <div class="debt-cell__label">实际收款差额</div>
        <div class="debt-cell__value">{{ formatMoneyExact(summary?.collectionGapAmount) }}</div>
        <div class="debt-cell__hint"
          >约定价 − 合同价 − 签约扣的通道费 · {{ summary?.collectionGapCount ?? 0 }} 个项目</div
        >
      </div>
      <div class="debt-cell">
        <div class="debt-cell__label">电信已还</div>
        <div class="debt-cell__value">{{ formatMoneyExact(summary?.repaidAmount) }}</div>
        <div class="debt-cell__hint">
          现金 {{ formatMoneyExact(summary?.cashRepaidAmount) }} · 项目抵债
          {{ formatMoneyExact(summary?.offsetRepaidAmount) }}
        </div>
      </div>
    </div>

    <!-- 汇总合计带：液态玻璃卡托底（暗黑极光下文字不再被淹没），classic 零改动 -->
    <div class="debt-totals" :class="{ cd: isLiquid }" :data-glass="isLiquid ? 'card' : undefined">
      <span>
        已签合同总额 <b>{{ formatMoneyExact(summary?.contractAmount) }}</b>
      </span>
      <span>
        已收 <b>{{ formatMoneyExact(summary?.receivedAmount) }}</b>
        <!-- 回款时被渠道扣掉的通道费也是发生了的钱：单独点明，免得「已收 + 未收」对不上合同总额 -->
        <i
          v-if="Number(summary?.receiptFeeAmount ?? 0) > 0"
          class="debt-totals__muted"
          title="回款时被渠道扣掉的通道费不算进已收，但确实发生了；合同总额 − 已收 − 通道费 = 未收"
          >回款时通道费扣了 {{ formatMoneyExact(summary?.receiptFeeAmount) }}</i
        >
      </span>
      <span>
        未收 <b>{{ formatMoneyExact(summary?.unreceivedAmount) }}</b>
      </span>
      <span v-if="Number(summary?.feeAmount) > 0" class="debt-totals__fee">
        通道费（季总等扣，不计欠款）<b>{{ formatMoneyExact(summary?.feeAmount) }}</b>
      </span>
      <span v-if="Number(summary?.retainedBalance) !== 0" class="debt-totals__neg">
        留存利润（电信多给的，存在我们这，不抵扣）<b>{{
          formatMoneyExact(summary?.retainedBalance)
        }}</b>
      </span>
      <span v-if="Number(summary?.collectionGapNegativeAmount) < 0" class="debt-totals__neg">
        合同价高于约定价（单独列出，未抵扣）{{
          formatMoneyExact(summary?.collectionGapNegativeAmount)
        }}
      </span>
      <span
        v-if="Number(summary?.overduePromiseAmount) > 0"
        class="debt-totals__warn"
        title="承诺日期已过、对方还没还的钱。它本来就算在还欠里，这里单独列出来，免得被最近的一笔还款盖住"
      >
        其中已到期没还的承诺 <b>{{ formatMoneyExact(summary?.overduePromiseAmount) }}</b>
        <template v-if="Number(summary?.overduePromiseCount) > 0"
          >（{{ summary?.overduePromiseCount }} 笔）</template
        >
      </span>
    </div>

    <!--
      E-43：还款承诺摘要——「承诺 N 笔 · 已兑现 X% · 最近一次承诺 Y 天前」。
      这一单渠道有到期没还的承诺时整条转警示色；点条切到「还款承诺」页签只看到期未还的。
    -->
    <div
      v-if="promiseSummary.total > 0"
      class="promise-strip"
      :class="{ 'is-warn': promiseSummary.overdueCount > 0 }"
      :title="
        promiseSummary.overdueCount > 0
          ? '有到期没还的承诺：点一下去看明细'
          : '点一下看还款承诺明细'
      "
      @click="openPromiseTab"
    >
      <span class="promise-strip__label">还款承诺</span>
      <span
        >承诺 <b>{{ promiseSummary.total }}</b> 笔</span
      >
      <span v-if="promiseSummary.fulfillRate != null" class="promise-strip__rate">
        已兑现 <b>{{ Math.round(promiseSummary.fulfillRate * 100) }}%</b>
        <em>（按 {{ promiseSummary.sampleCount }} 笔已到期/已结案算）</em>
      </span>
      <span v-if="promiseSummary.overdueCount > 0" class="promise-strip__bad">
        {{ promiseSummary.overdueCount }} 笔到期没还
      </span>
      <span v-if="promiseSummary.lastPromiseDays != null" class="promise-strip__last">
        最近一次承诺
        {{
          promiseSummary.lastPromiseDays === 0 ? '今天' : promiseSummary.lastPromiseDays + ' 天前'
        }}
      </span>
    </div>

    <div v-if="profile" class="debt-profile">
      <span class="debt-profile__title">渠道画像</span>
      <span>项目 {{ profile.projectCount }} 个</span>
      <span
        >合同额 <b>{{ formatMoneyExact(profile.contractAmount) }}</b></span
      >
      <span v-if="profile.avgPriceCut != null"
        >平均压价 <b>{{ (Number(profile.avgPriceCut) * 100).toFixed(1) }}%</b></span
      >
      <span
        v-if="profile.promiseFulfillRate != null && Number(profile.promiseSampleCount ?? 0) > 0"
        :title="`按 ${profile.promiseSampleCount} 笔已到期/已结案的承诺算；样本少的渠道别看百分比`"
        >承诺兑现率 <b>{{ (Number(profile.promiseFulfillRate) * 100).toFixed(0) }}%</b>
        <em class="debt-profile__sample">{{ profile.promiseSampleCount }} 笔</em></span
      >
      <span v-if="profile.lastRepaymentDate"
        >最近还款 <b>{{ profile.lastRepaymentDate }}</b></span
      >
      <!-- 57. 健康度并入画像：分数 + 较上次变化 -->
      <span v-if="health">
        健康度
        <el-tag size="small" :type="partyHealthLevel(health.level).type">{{
          partyHealthLevel(health.level).label
        }}</el-tag>
        <b>{{ Math.round(Number(health.score)) }}</b>
        <em
          v-if="health.trend != null && Number(health.trend) !== 0"
          :class="Number(health.trend) < 0 ? 'debt-profile__down' : 'debt-profile__up'"
          >{{ Number(health.trend) > 0 ? '↑' : '↓'
          }}{{ Math.abs(Math.round(Number(health.trend))) }}</em
        >
      </span>
    </div>

    <div v-if="scopedRules.length" class="debt-profile">
      <span class="debt-profile__title">合作底线</span>
      <span v-for="rule in scopedRules" :key="rule.id ?? rule.ruleType">
        {{
          rule.channelPartyId
            ? rule.ruleLabel || rule.ruleType
            : '全局' + (rule.ruleLabel || rule.ruleType)
        }}
        <b>{{ thresholdText(rule) }}</b>
        <el-tag v-if="rule.enabled === false" size="small" type="info">未启用</el-tag>
      </span>
    </div>

    <!-- 回款预测：液态玻璃卡托底（暗黑极光下文字清晰），classic 零改动 -->
    <div
      v-if="forecast"
      class="debt-forecast"
      :class="{ cd: isLiquid }"
      :data-glass="isLiquid ? 'card' : undefined"
    >
      <span class="debt-forecast__title">回款预测（未来 {{ forecast.months }} 个月）</span>
      <!-- F-25：全 0 多半是因为应收期次都没填约定收款日，逾期永远不触发；如实说清为什么空、去哪补 -->
      <div v-if="forecastIsEmpty" class="debt-forecast__empty">
        <div class="debt-forecast__empty-title">暂时没有可预测的回款</div>
        <div class="debt-forecast__empty-hint">
          多半是应收期次还没填「约定收款日」，导致不算逾期、也排不进未来月份。
          去「应收计划」给每一期补上收款日，预测就会按约定日自动排出来。
        </div>
        <el-button
          size="small"
          type="primary"
          class="mt-8px"
          @click="router.push({ path: '/channel/finance', query: { tab: 'receivable-ledger' } })"
          >去回款台账补约定日</el-button
        >
      </div>
      <div v-else class="debt-forecast__buckets">
        <div v-for="bucket in forecast.buckets" :key="bucket.month" class="debt-forecast__bucket">
          <div class="debt-forecast__month">{{ bucket.month }}</div>
          <div class="debt-forecast__amount">{{ fmtForecast(bucket.weightedAmount) }}</div>
          <div class="debt-forecast__hint"
            >计划 {{ fmtForecast(bucket.planAmount) }} · 承诺
            {{ fmtForecast(bucket.promiseAmount) }}</div
          >
        </div>
      </div>
      <span v-if="!forecastIsEmpty" class="debt-forecast__total"
        >加权预计合计 <b>{{ fmtForecast(forecast.weightedTotal) }}</b></span
      >
      <!-- 窗口从本月算起：之前就到期、还挂着的钱也已算进第一格，这里说清笔数，别让人以为漏了 -->
      <span
        v-if="
          Number(forecast.overduePlanCount ?? 0) + Number(forecast.overduePromiseCount ?? 0) > 0
        "
        class="debt-forecast__total"
        title="本月之前就已到期、还没收的钱，已按到期算进第一格，不会因为不在未来窗口里被漏掉"
      >
        含此前已到期：<b
          >应收 {{ Number(forecast.overduePlanCount ?? 0) }} 笔 · 承诺
          {{ Number(forecast.overduePromiseCount ?? 0) }} 笔</b
        >
      </span>
    </div>

    <div v-if="summary?.missingCount" class="debt-missing">
      <Icon icon="ep:warning-filled" class="debt-missing__icon" />
      <span>
        {{ summary.missingCount }} 个项目缺价格<template
          v-if="Number(summary.missingContractAmount) > 0"
          >（涉及合同额 {{ formatMoneyExact(summary.missingContractAmount) }}）</template
        >，欠款可能少算
      </span>
      <el-button
        size="small"
        type="warning"
        class="ml-auto"
        v-hasPermi="['channel:opportunity:update']"
        @click="missingRef.open(channel)"
      >
        去补
      </el-button>
    </div>

    <!-- E-26：渠道主从——左列渠道（带三段账龄小条），右侧选中渠道的项目明细与最近一次催款 -->
    <DebtChannelMasterDetail
      v-if="projects.length"
      :items="masterChannels"
      :active-key="activeMasterKey"
      class="mt-12px"
      @pick="pickMaster"
      @step="stepMaster"
      @open="pickMasterProject"
    />

    <el-row :gutter="12" class="mt-12px">
      <!-- 按项目 -->
      <el-col :xs="24" :lg="16">
        <el-card shadow="never">
          <template #header>
            <div class="flex items-center justify-between">
              <span
                >按项目（已赢单或已签本方合同{{
                  channel === undefined ? '' : '，' + channelLabel
                }}）</span
              >
              <el-radio-group v-model="filter" size="small">
                <el-radio-button value="all">全部</el-radio-button>
                <el-radio-button value="gap">有差额</el-radio-button>
                <el-radio-button value="missing">缺价格</el-radio-button>
                <el-radio-button value="noEvidence">无凭证</el-radio-button>
              </el-radio-group>
            </div>
          </template>
          <el-skeleton v-if="firstLoading" :rows="8" animated />
          <div
            v-else
            class="debt-table-wrap"
            :class="{ cd: isLiquid }"
            :data-glass="isLiquid ? 'table' : undefined"
          >
            <el-table
              :data="filteredProjects"
              class="ch-table"
              :max-height="560"
              size="small"
              @row-click="openDetail"
            >
              <template #empty>
                <el-empty description="还没有已赢单或已签合同的项目" :image-size="60" />
              </template>
              <el-table-column
                label="项目"
                prop="opportunityName"
                min-width="160"
                show-overflow-tooltip
              />
              <!-- 催款前先找人：有主联系人电话就一点拨号，没有就点开补 -->
              <el-table-column label="对接人" min-width="120">
                <template #default="{ row }">
                  <a
                    v-if="row.contactPhone"
                    :href="telHref(row.contactPhone)"
                    class="contact-call"
                    :title="'拨打 ' + row.contactPhone"
                    @click.stop
                    >{{ row.contactPhone }}</a
                  >
                  <el-button v-else link type="warning" size="small" @click.stop="openDetail(row)"
                    >没留电话</el-button
                  >
                </template>
              </el-table-column>
              <el-table-column
                v-if="channel === undefined"
                label="渠道"
                min-width="100"
                show-overflow-tooltip
              >
                <template #default="{ row }">{{ row.channelName || '未指定' }}</template>
              </el-table-column>
              <el-table-column label="回款" min-width="96">
                <template #default="{ row }">
                  <el-tooltip
                    v-if="row.collectionPartyName"
                    :content="
                      '经' +
                      row.collectionPartyName +
                      '回款' +
                      (row.settlementMethod ? '，' + settlementLabel(row.settlementMethod) : '')
                    "
                  >
                    <el-tag size="small" type="warning">{{ row.collectionPartyName }}</el-tag>
                  </el-tooltip>
                  <span v-else class="text-muted">{{
                    settlementLabel(row.settlementMethod) || '直接'
                  }}</span>
                </template>
              </el-table-column>
              <el-table-column label="成本价" align="right" min-width="110">
                <template #default="{ row }">
                  <span>{{ formatMoneyExact(row.costPrice) }}</span>
                  <el-tooltip
                    v-if="row.costPriceSource === 'quote'"
                    content="来自确认报价的我方成本"
                  >
                    <Icon icon="ep:document" class="ml-2px source-icon" />
                  </el-tooltip>
                </template>
              </el-table-column>
              <el-table-column label="约定价" align="right" min-width="110">
                <template #default="{ row }">
                  <span>{{ formatMoneyExact(row.agreedPrice) }}</span>
                  <el-tooltip
                    v-if="row.agreedPriceSource === 'quote'"
                    content="来自确认报价的给渠道结算价"
                  >
                    <Icon icon="ep:document" class="ml-2px source-icon" />
                  </el-tooltip>
                </template>
              </el-table-column>
              <el-table-column label="约定价凭证" min-width="96">
                <template #default="{ row }">
                  <el-tag
                    v-if="row.agreedEvidenceType"
                    size="small"
                    type="success"
                    effect="plain"
                    class="cursor-pointer"
                    @click.stop="evidenceRef.open(row.opportunityId, row.opportunityName)"
                    >{{ evidenceLabel(row.agreedEvidenceType) }}
                    {{ (row.agreedEvidenceDate || '').slice(5) }}</el-tag
                  >
                  <el-button
                    v-else-if="row.agreedPrice != null"
                    link
                    type="warning"
                    size="small"
                    @click.stop="evidenceRef.open(row.opportunityId, row.opportunityName)"
                    >无凭证</el-button
                  >
                </template>
              </el-table-column>
              <el-table-column label="合同价" align="right" min-width="110">
                <template #default="{ row }">{{ formatMoneyExact(row.contractAmount) }}</template>
              </el-table-column>
              <el-table-column label="开发成本差额" align="right" min-width="120">
                <template #default="{ row }">
                  <span :class="gapClass(row.costGap)">{{ formatMoneyExact(row.costGap) }}</span>
                </template>
              </el-table-column>
              <el-table-column label="实际收款差额" align="right" min-width="120">
                <template #default="{ row }">
                  <span :class="gapClass(row.collectionGap)">{{
                    formatMoneyExact(row.collectionGap)
                  }}</span>
                </template>
              </el-table-column>
              <el-table-column label="已收" align="right" min-width="130">
                <template #default="{ row }">{{ formatMoneyExact(row.receivedAmount) }}</template>
              </el-table-column>
              <el-table-column label="实际成本" align="right" min-width="100">
                <template #default="{ row }">
                  <span v-if="Number(row.actualCost) > 0">{{
                    formatMoneyExact(row.actualCost)
                  }}</span>
                </template>
              </el-table-column>
              <el-table-column label="毛利" align="right" min-width="100">
                <template #default="{ row }">
                  <template v-if="grossProfit(row) !== null">
                    <span :class="Number(grossProfit(row)) < 0 ? 'gap-owed' : 'gap-negative'">
                      {{ formatMoneyExact(grossProfit(row)) }}
                    </span>
                  </template>
                  <el-tooltip
                    v-else
                    content="这个项目还没录实际成本，毛利算不准；在项目成本里补上就能看到"
                  >
                    <span class="text-muted">未录成本</span>
                  </el-tooltip>
                </template>
              </el-table-column>
              <el-table-column label="最终客户已付" align="right" min-width="110">
                <template #default="{ row }">
                  <el-tooltip
                    v-if="
                      Number(row.endCustomerPaid) > 0 &&
                      Number(row.endCustomerPaid) >= Number(row.contractAmount ?? 0) &&
                      Number(row.receivedAmount ?? 0) < Number(row.contractAmount ?? 0)
                    "
                    content="最终客户已付清，但我们未收全"
                  >
                    <span class="gap-owed">{{ formatMoneyExact(row.endCustomerPaid) }}</span>
                  </el-tooltip>
                  <span v-else-if="Number(row.endCustomerPaid) > 0">{{
                    formatMoneyExact(row.endCustomerPaid)
                  }}</span>
                  <!-- 客户已经付了大部分、我们却只收到小头：中间差的钱就是该催的那笔 -->
                  <div v-if="paidGap(row) > 0" class="paid-gap">{{ paidGap(row) }}%</div>
                </template>
              </el-table-column>
              <el-table-column label="通道费" align="right" min-width="96">
                <template #default="{ row }">
                  <span v-if="projectFee(row) > 0" class="fee-amount">{{
                    formatMoneyExact(projectFee(row))
                  }}</span>
                </template>
              </el-table-column>
              <el-table-column
                :label="isLiquid ? '操作' : ''"
                width="210"
                align="center"
                :fixed="isLiquid ? false : 'right'"
              >
                <template #default="{ row }">
                  <el-tooltip v-if="row.missing" :content="'缺：' + row.missing">
                    <Icon icon="ep:warning-filled" class="missing-icon mr-4px" />
                  </el-tooltip>
                  <el-button
                    link
                    type="primary"
                    v-hasPermi="['channel:opportunity:update']"
                    @click.stop="priceRef.open(row.opportunityId)"
                  >
                    价格/结算
                  </el-button>
                  <el-button
                    v-if="row.collectionPartyId"
                    link
                    type="primary"
                    v-hasPermi="['channel:debt:create']"
                    @click.stop="feeRef.open(row.opportunityId, { agreedPrice: row.agreedPrice })"
                  >
                    通道费
                  </el-button>
                  <el-button
                    link
                    type="primary"
                    v-hasPermi="['channel:opportunity:update']"
                    @click.stop="costRef.open(row.opportunityId, row.opportunityName)"
                  >
                    成本
                  </el-button>
                  <el-button
                    link
                    type="primary"
                    v-hasPermi="['channel:debt:create']"
                    @click.stop="ecpRef.open(row.opportunityId, row.opportunityName)"
                  >
                    客户回款
                  </el-button>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </el-card>
      </el-col>

      <!-- 还款 -->
      <el-col :xs="24" :lg="8">
        <el-card shadow="never">
          <template #header>
            <div class="flex items-center justify-between">
              <el-radio-group v-model="side" size="small">
                <el-radio-button value="repay">电信还款</el-radio-button>
                <el-radio-button value="fee">回款通道</el-radio-button>
                <el-radio-button value="retained">留存利润</el-radio-button>
              </el-radio-group>
              <el-button
                v-if="side === 'repay'"
                size="small"
                type="primary"
                v-hasPermi="['channel:debt:create']"
                @click="openRepay"
              >
                <Icon icon="ep:plus" class="mr-4px" /> 登记还款
              </el-button>
            </div>
          </template>
          <RetainedPanel
            v-if="side === 'retained'"
            :channel-party-id="channel"
            @changed="getData"
          />
          <template v-else-if="side === 'fee'">
            <div class="fee-intro">
              经季总等回款时被扣的钱，单独留存，不算任何人欠我们的。在左侧项目上点「通道费」登记。
            </div>
            <el-empty
              v-if="!collectionChannels.length"
              description="还没有经回款通道的项目"
              :image-size="60"
            />
            <div
              v-for="item in collectionChannels"
              :key="item.collectionPartyId"
              class="fee-channel"
            >
              <div class="fee-channel__head">
                <b>{{ item.collectionPartyName }}</b>
                <span>{{ item.projectCount }} 个项目</span>
              </div>
              <div class="fee-channel__row">
                <span>通道费合计</span><b>{{ formatMoneyExact(item.feeAmount) }}</b>
              </div>
              <div class="fee-channel__row">
                <span>签约时扣 / 回款时扣</span>
                <span
                  >{{ formatMoneyExact(item.contractFeeAmount) }} /
                  {{ formatMoneyExact(item.receiptFeeAmount) }}</span
                >
              </div>
              <div class="fee-channel__row">
                <span>合同额 / 已收</span>
                <span
                  >{{ formatMoneyExact(item.contractAmount) }} /
                  {{ formatMoneyExact(item.receivedAmount) }}</span
                >
              </div>
              <div v-if="item.years.length" class="fee-channel__years">
                <span v-for="y in item.years" :key="y.year"
                  >{{ y.year }} 年 {{ formatMoneyExact(y.amount) }}</span
                >
              </div>
            </div>
            <div v-for="item in fees" :key="item.id" class="repay">
              <div class="repay__main">
                <b class="repay__amount">{{ formatMoneyExact(item.amount) }}</b>
                <span class="repay__date">{{ item.occurredDate }}</span>
                <el-tag size="small" type="warning">{{
                  item.deductMode === 'contract' ? '签约时扣' : '回款时扣'
                }}</el-tag>
                <span v-if="item.rate" class="repay__date"
                  >{{ +(item.rate * 100).toFixed(2) }} 个点</span
                >
              </div>
              <div class="repay__remark">
                {{ item.opportunityName }} · {{ item.collectionPartyName }}
                <template v-if="item.source">· {{ item.source }}</template>
              </div>
              <el-button
                link
                type="danger"
                size="small"
                class="repay__del"
                v-hasPermi="['channel:debt:delete']"
                @click="removeFee(item)"
              >
                删除
              </el-button>
            </div>
          </template>
          <template v-else>
            <el-empty
              v-if="!visibleRepayments.length"
              description="还没有还款记录"
              :image-size="60"
            />
            <div v-for="item in visibleRepayments" :key="item.id" class="repay">
              <div class="repay__main">
                <b class="repay__amount">{{ formatMoneyExact(item.amount) }}</b>
                <span class="repay__date">{{ item.repaidDate }}</span>
                <el-tag v-if="item.repayKind === 'offset'" size="small" type="warning"
                  >项目抵债</el-tag
                >
                <el-tag size="small" type="info">{{
                  item.channelPartyName || '未指定渠道'
                }}</el-tag>
              </div>
              <div
                v-if="item.repayKind === 'offset' && item.offsetOpportunityName"
                class="repay__remark"
              >
                抵债项目：{{ item.offsetOpportunityName }}
              </div>
              <div v-if="item.remark" class="repay__remark">{{ item.remark }}</div>
              <!-- 还款日是业务日期，可能是补录的：同一天补几笔时，靠登记时间分清先后 -->
              <div v-if="item.createTime" class="repay__remark"
                >登记于 {{ formatDateTime(item.createTime) }}</div
              >
              <el-button
                link
                type="danger"
                size="small"
                class="repay__del"
                v-hasPermi="['channel:debt:delete']"
                @click="removeRepay(item)"
              >
                删除
              </el-button>
            </div>
          </template>
        </el-card>
      </el-col>
    </el-row>

    <!-- 阶段六：收款闭环 -->
    <el-card shadow="never" class="mt-12px">
      <el-tabs v-model="collectionTab">
        <!-- 5. 卡了多久 -->
        <el-tab-pane name="stuck">
          <template #label>
            卡了多久
            <el-badge v-if="stuckDeals.length" :value="stuckDeals.length" type="warning" />
          </template>
          <el-table :data="stuckDeals" size="small" :max-height="420">
            <template #empty>
              <el-empty description="没有卡住的项目" :image-size="60" />
            </template>
            <el-table-column
              label="项目"
              prop="opportunityName"
              min-width="160"
              show-overflow-tooltip
            >
              <template #default="{ row }">
                <el-button link type="primary" @click="openDetail(row)">{{
                  row.opportunityName
                }}</el-button>
              </template>
            </el-table-column>
            <el-table-column label="情况" width="110">
              <template #default="{ row }">
                <el-tag
                  size="small"
                  :type="row.type === 'unsigned_contract' ? 'warning' : 'danger'"
                >
                  {{ row.type === 'unsigned_contract' ? '赢单未签' : '签了未收' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column
              v-if="channel === undefined"
              label="渠道"
              prop="channelName"
              min-width="100"
              show-overflow-tooltip
            />
            <el-table-column label="卡了" width="90" align="right">
              <template #default="{ row }">
                <span :class="row.stuckDays >= 60 ? 'gap-owed' : ''">{{ row.stuckDays }} 天</span>
              </template>
            </el-table-column>
            <el-table-column label="最近进展" width="100" align="right">
              <template #default="{ row }">{{ row.daysSinceProgress }} 天前</template>
            </el-table-column>
            <el-table-column label="未收" width="110" align="right">
              <template #default="{ row }">{{ formatMoneyExact(row.unpaidAmount) }}</template>
            </el-table-column>
            <el-table-column label="" width="90" align="center">
              <template #default="{ row }">
                <el-button
                  link
                  type="primary"
                  v-hasPermi="['channel:debt:collection-log']"
                  @click="
                    logRef.open({
                      channelPartyId: row.channelPartyId,
                      opportunityId: row.opportunityId
                    })
                  "
                >
                  去催款
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <!-- 11. 欠款账龄 -->
        <el-tab-pane label="欠款账龄" name="aging">
          <!-- E-13：三段热力比例条（30 天内 / 31–90 天 / 90 天以上），扫一眼就知道哪个渠道该施压 -->
          <DebtAgingBar :buckets="aging" class="mb-10px" />
          <el-table :data="aging" size="small" row-key="bucket" :max-height="420">
            <template #empty>
              <el-empty description="没有欠款账龄数据" :image-size="60" />
            </template>
            <el-table-column type="expand">
              <template #default="{ row }">
                <el-table :data="row.projects" size="small" class="pl-40px">
                  <el-table-column
                    label="项目"
                    prop="opportunityName"
                    min-width="160"
                    show-overflow-tooltip
                  />
                  <el-table-column label="欠款" width="120" align="right">
                    <template #default="{ row: p }">{{
                      formatMoneyExact(positiveGap(p))
                    }}</template>
                  </el-table-column>
                </el-table>
              </template>
            </el-table-column>
            <el-table-column label="账龄" prop="label" min-width="140" />
            <el-table-column label="项目数" prop="projectCount" width="90" align="right" />
            <el-table-column label="欠款合计" width="140" align="right">
              <template #default="{ row }">{{ formatMoneyExact(row.amount) }}</template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <!-- 29. 催款日志 -->
        <el-tab-pane name="log">
          <template #label>
            催款日志
            <el-badge v-if="visibleLogs.length" :value="visibleLogs.length" type="primary" />
          </template>
          <div class="tab-head">
            <span class="tab-head__hint">记录每次催款的对象、结果、下一步</span>
            <el-button
              size="small"
              type="primary"
              v-hasPermi="['channel:debt:collection-log']"
              @click="openCollectionLog"
            >
              <Icon icon="ep:plus" class="mr-4px" /> 登记催款
            </el-button>
          </div>
          <el-empty v-if="!visibleLogs.length" description="还没有催款记录" :image-size="60" />
          <div v-for="item in visibleLogs" :key="item.id" class="log-row">
            <div class="log-row__main">
              <b>{{ item.logDate }}</b>
              <el-tag size="small">{{ collectionLogWayLabel(item.way) }}</el-tag>
              <el-tag size="small" type="warning">{{
                collectionLogResultLabel(item.result)
              }}</el-tag>
              <span class="log-row__who">{{
                [item.channelName, item.opportunityName, item.contactName]
                  .filter(Boolean)
                  .join(' · ')
              }}</span>
            </div>
            <div v-if="item.content" class="log-row__text">{{ item.content }}</div>
            <div v-if="item.nextAction" class="log-row__next"
              >下一步：{{ item.nextAction }} {{ item.nextDate || '' }}</div
            >
            <el-button
              link
              type="danger"
              size="small"
              class="log-row__del"
              v-hasPermi="['channel:debt:collection-log']"
              @click="removeLog(item)"
            >
              删除
            </el-button>
          </div>
        </el-tab-pane>

        <!-- 31. 坏账核销 -->
        <el-tab-pane label="坏账核销" name="writeoff">
          <div class="tab-head">
            <span class="tab-head__hint"
              >单独统计，不计入还款 · 合计
              <b class="gap-owed">{{ formatMoneyExact(writeoffTotal) }}</b></span
            >
            <el-button
              size="small"
              type="danger"
              plain
              v-hasPermi="['channel:debt:writeoff']"
              @click="openWriteoff"
            >
              <Icon icon="ep:plus" class="mr-4px" /> 登记核销
            </el-button>
          </div>
          <el-empty v-if="!visibleWriteoffs.length" description="还没有核销记录" :image-size="60" />
          <div v-for="item in visibleWriteoffs" :key="item.id" class="log-row">
            <div class="log-row__main">
              <b class="gap-owed">{{ formatMoneyExact(item.amount) }}</b>
              <span class="log-row__who">{{ item.writeoffDate }}</span>
              <span class="log-row__who">{{
                [item.channelName, item.opportunityName].filter(Boolean).join(' · ')
              }}</span>
            </div>
            <div class="log-row__text">{{ item.reason }}</div>
            <div v-if="item.approveNote" class="log-row__next">审批：{{ item.approveNote }}</div>
            <el-button
              link
              type="danger"
              size="small"
              class="log-row__del"
              v-hasPermi="['channel:debt:writeoff']"
              @click="removeWriteoff(item)"
            >
              删除
            </el-button>
          </div>
        </el-tab-pane>

        <!-- 28. 还款承诺：登记还款会按日期自动兑现 -->
        <el-tab-pane label="还款承诺" name="promise" lazy>
          <DebtPromisePanel
            :channel-party-id="channel !== undefined && channel !== 0 ? channel : undefined"
          />
        </el-tab-pane>

        <!-- 53. 诉讼时效 -->
        <el-tab-pane v-if="canSeeLimitation" label="诉讼时效" name="limitation" lazy>
          <DebtLimitationPanel />
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <Drawer v-model="repayVisible" title="登记电信还款" width="480px">
      <el-form :model="repayForm" label-position="top" class="repay-form">
        <section class="ap-form-group">
          <div class="ap-form-group__title">
            <ChIcon name="wallet" :size="13" />
            <span>谁还的、还了多少</span>
            <span class="ap-form-group__hint">还款冲减该渠道欠款总额</span>
          </div>
          <div class="af-cell__body">
            <div class="af-cell__head"><ChIcon name="building" :size="13" />渠道</div>
            <el-form-item>
              <el-select
                v-model="repayForm.channelPartyId"
                placeholder="不选则只计入总额"
                clearable
                class="!w-full"
              >
                <el-option
                  v-for="item in channels.filter((c) => c.channelPartyId)"
                  :key="item.channelPartyId!"
                  :label="item.channelName!"
                  :value="item.channelPartyId!"
                />
              </el-select>
            </el-form-item>
          </div>
          <div class="ap-form-grid-2">
            <div class="af-cell">
              <div class="af-cell__head"><ChIcon name="coin" :size="13" />金额</div>
              <el-form-item required>
                <el-input v-model="repayForm.amount" placeholder="还款金额">
                  <template #append>元</template>
                </el-input>
              </el-form-item>
            </div>
            <div class="af-cell">
              <div class="af-cell__head"><ChIcon name="calendar" :size="13" />日期</div>
              <el-form-item required>
                <el-date-picker
                  v-model="repayForm.repaidDate"
                  type="date"
                  value-format="YYYY-MM-DD"
                  class="!w-full"
                />
              </el-form-item>
            </div>
          </div>
        </section>

        <section class="ap-form-group">
          <div class="ap-form-group__title">
            <ChIcon name="layers" :size="13" />
            <span>怎么还的</span>
          </div>
          <div class="af-cell__body">
            <div class="af-cell__head"><ChIcon name="sliders" :size="13" />方式</div>
            <el-form-item>
              <el-radio-group v-model="repayForm.repayKind">
                <el-radio value="cash">现金</el-radio>
                <el-radio value="offset">项目抵债</el-radio>
              </el-radio-group>
            </el-form-item>
          </div>
          <div v-if="repayForm.repayKind === 'offset'" class="af-cell__body">
            <div class="af-cell__head"><ChIcon name="folder" :size="13" />补偿项目</div>
            <el-form-item required>
              <ChannelOpportunitySelect
                v-model="repayForm.offsetOpportunityId"
                placeholder="搜索用于抵债的项目"
              />
            </el-form-item>
          </div>
          <div class="af-cell__body">
            <div class="af-cell__head"><ChIcon name="file-text" :size="13" />说明</div>
            <el-form-item>
              <el-input
                v-model="repayForm.remark"
                placeholder="如：补 XX 项目差额"
                maxlength="500"
              />
            </el-form-item>
          </div>
          <div class="af-foot-note">
            还款冲减该渠道的欠款总额，不分摊到具体项目；项目抵债与现金分开统计。
          </div>
        </section>
      </el-form>
      <template #footer>
        <el-button @click="repayVisible = false">取消</el-button>
        <el-button type="primary" :loading="repaySaving" @click="submitRepay">登记</el-button>
      </template>
    </Drawer>

    <PriceDialog ref="priceRef" @success="getData" />
    <FeeDialog ref="feeRef" @success="getData" />
    <MissingPriceDrawer ref="missingRef" @success="getData" />
    <EvidenceDialog ref="evidenceRef" @success="getData" />
    <StatementDrawer ref="statementRef" />
    <CollectionPackDrawer ref="packRef" />
    <CollectionLogDialog ref="logRef" @success="getData" />
    <WriteoffDialog ref="writeoffRef" @success="getData" />
    <ProjectCostDialog ref="costRef" @success="getData" />
    <EndCustomerPaymentDialog ref="ecpRef" @success="getData" />

    <el-drawer v-model="toolVisible" :title="toolTitle" size="900px" destroy-on-close>
      <component :is="toolComponent" v-if="toolComponent" v-bind="toolProps" />
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { CHANNEL_DATA_CHANGED } from '../components/agent/useAgentContext'
import { copyPlainText, formatAmount, formatDateTime, formatMoneyExact, formatWan, sumAmounts } from '../components/useChannelFormat'
import { isRepaymentOnly, projectFee, paidGap, grossProfit, positiveGap } from './debtHelpers'
import DebtSnapshotLock from './DebtSnapshotLock.vue'
import {
  CollectionChannel,
  CollectionFee,
  CollectionLog,
  DebtAgingBucket,
  DebtApi,
  DebtProject,
  DebtRepayment,
  DebtSummary,
  DebtWriteoff,
  DebtForecast,
  StuckDeal,
  collectionLogResultLabel,
  collectionLogWayLabel,
  settlementLabel
} from '@/api/channel/debt'
import PriceDialog from './PriceDialog.vue'
import FeeDialog from './FeeDialog.vue'
import RetainedPanel from './RetainedPanel.vue'
import DebtLimitationPanel from '../debtlimitation/index.vue'
import DebtPromisePanel from '../debtpromise/index.vue'
import { checkPermi } from '@/utils/permission'
import { generateUUID } from '@/utils'
import EvidenceDialog from './EvidenceDialog.vue'
import StatementDrawer from './StatementDrawer.vue'
import DebtAgingBar from './DebtAgingBar.vue'
import DebtChannelMasterDetail from './DebtChannelMasterDetail.vue'
import ChIcon from '../components/ChIcon.vue'
import { statementForChannel, buildPromiseMap } from './useChannelStatement'
import { DebtPromiseApi } from '@/api/channel/debtpromise'
import CollectionPackDrawer from './CollectionPackDrawer.vue'
import CollectionLogDialog from './CollectionLogDialog.vue'
import WriteoffDialog from './WriteoffDialog.vue'
import ProjectCostDialog from './ProjectCostDialog.vue'
import EndCustomerPaymentDialog from './EndCustomerPaymentDialog.vue'
import ChannelOpportunitySelect from '../components/OpportunitySelect.vue'
import { PartyRule, PartyRuleApi } from '@/api/channel/partyrule'
import type { PartyProfile } from '@/api/channel/partyprofile'
import { evidenceLabel } from '@/api/channel/evidence'
import { PartyHealth, partyHealthLevel } from '@/api/channel/partyhealth'
import AnnualReviewPage from '../annualreview/index.vue'
import HandoverPage from '../handover/index.vue'
import PartyRulePage from '../partyrule/index.vue'
import ScenarioPage from '../scenario/index.vue'
import PartyHierarchyPage from '../partyhierarchy/index.vue'
import CollectionPatternPanel from './CollectionPatternPanel.vue'
import { ChannelExportApi } from '@/api/channel/export'
import download from '@/utils/download'
import MissingPriceDrawer from './MissingPriceDrawer.vue'
import { openProjectDetail } from '../components/useOpenProject'
import { useUiEdition } from '@/hooks/web/useUiEdition'

/** 电信欠款：开发成本差额、实际收款差额分开看，减去电信已还 */
defineOptions({ name: 'ChannelDebt' })

const canSeeLimitation = checkPermi(['channel:debt-limitation:query'])

/**
 * 九期 Phase 3：新版去掉「会叠字的固定列操作单元格」（探针 fixedColOverlap 必须为 0），
 * 操作列改为随行滚动的普通列；classic 老版保持原 fixed="right" 零污染。
 */
const { isLiquid } = useUiEdition()

const message = useMessage()
const loading = ref(true)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const summary = ref<DebtSummary>()
const total = ref<DebtSummary>()
const channels = ref<DebtSummary[]>([])
/** undefined 为全部渠道；0 为未指定渠道 */
/** 从看板「风险提醒」点渠道级待办进来时带 ?channel=编号，直接定位到该渠道 */
const route = useRoute()
const router = useRouter()
const channel = ref<number | undefined>(
  route.query.channel && !Number.isNaN(Number(route.query.channel))
    ? Number(route.query.channel)
    : undefined
)
const channelLabel = computed(() =>
  channel.value === undefined
    ? '各渠道'
    : channels.value.find((item) => (item.channelPartyId ?? 0) === channel.value)?.channelName ||
      '该渠道'
)
const visibleRepayments = computed(() =>
  channel.value === undefined
    ? repayments.value
    : repayments.value.filter((item) => (item.channelPartyId ?? 0) === channel.value)
)
const selectChannel = (value?: number) => {
  channel.value = value
  // 换渠道时先把上一家的底线清掉，别在新渠道加载前短暂显示成别人的底线
  rules.value = []
  getData()
}
// 四期（W-17）：页面被缓存后，从看板带新的 ?channel= 再进来也要生效
watch(
  () => route.query.channel,
  (value) => {
    const next = value && !Number.isNaN(Number(value)) ? Number(value) : undefined
    if (next !== channel.value) {
      channel.value = next
      getData()
    }
  }
)
const projects = ref<DebtProject[]>([])

/** 还款承诺：渠道级列表，按「渠道 + 项目名」挂到对账单的「上次承诺」上（拉不到就不写） */
const promiseMap = ref<Record<string, string>>({})
/** E-43：承诺原始清单（摘要条用；不额外打接口，与对账单共用一次请求） */
const promises = ref<
  {
    promisedDate?: string | null
    amount?: number | null
    status?: string | null
    channelPartyId?: number | null
  }[]
>([])
const loadPromises = async () => {
  try {
    const list = await DebtPromiseApi.list({})
    promises.value = list ?? []
    promiseMap.value = buildPromiseMap(list ?? [])
  } catch {
    promiseMap.value = {}
  }
}
/** 复制某渠道的对账核对单：按项目拼纯文本，复制进剪贴板；HTTP 站点退回临时 textarea */
/**
 * E-74：快照里的「其中逾期」取当前范围 summary 的「已到期、承诺过但还没还」口径，
 * 与渠道卡上的还欠同源，不自己再拼一遍数字。
 */
const currentOverdue = computed(() => Number(total.value?.overduePromiseAmount ?? 0))
const loadedAt = ref<string | null>(null)

const copyStatement = async (item: {
  channelPartyId?: number | null
  channelName?: string | null
}) => {
  const channelPartyId = item.channelPartyId ?? 0
  const name = item.channelName || '未指定渠道'
  const text = statementForChannel(projects.value, channelPartyId, name, promiseMap.value)
  const lines = text.split('\n').length
  if (lines <= 4) {
    message.info('这家渠道眼下没有还欠着的项目')
    return
  }
  const ok = await copyPlainText(text)
  message[ok ? 'success' : 'warning'](
    ok
      ? `${name} 的对账单已复制，可直接粘贴给负责人`
      : '浏览器不给复制权限，请打开「对账单」抽屉复制'
  )
}
const repayments = ref<DebtRepayment[]>([])
const filter = ref<'all' | 'gap' | 'missing' | 'noEvidence'>('all')
const priceRef = ref()
const feeRef = ref()
const missingRef = ref()
const evidenceRef = ref()
const statementRef = ref()
const packRef = ref()
const logRef = ref()
const writeoffRef = ref()
const costRef = ref()
const ecpRef = ref()
const forecast = ref<DebtForecast>()
/** F-25：预测全 0（各月计划、承诺、加权都是 0）时显示空状态，而不是一排 0.00 骗人 */
/** 回款预测金额：老版沿用 HEAD 的 formatAmount（精确到分），只有液态新版走 formatWan（万元口径） */
const fmtForecast = (value?: number | string | null) =>
  isLiquid.value ? formatWan(value) : formatAmount(value, '')

const forecastIsEmpty = computed(() => {
  const f = forecast.value
  if (!f) return true
  const hasAmount = (f.buckets ?? []).some(
    (b) =>
      Number(b.weightedAmount ?? 0) > 0 ||
      Number(b.planAmount ?? 0) > 0 ||
      Number(b.promiseAmount ?? 0) > 0
  )
  return !hasAmount && Number(f.weightedTotal ?? 0) <= 0
})
const side = ref<'repay' | 'fee' | 'retained'>('repay')
const collectionChannels = ref<CollectionChannel[]>([])
const fees = ref<CollectionFee[]>([])

// ============================== 阶段六：收款闭环 ==============================
const collectionTab = ref<'stuck' | 'aging' | 'log' | 'writeoff'>('stuck')
const stuckDeals = ref<StuckDeal[]>([])
const aging = ref<DebtAgingBucket[]>([])
const collectionLogs = ref<CollectionLog[]>([])
const writeoffs = ref<DebtWriteoff[]>([])
const profile = ref<PartyProfile>()
const health = ref<PartyHealth>()

/** 渠道级工具（原来各自一个菜单页），在本页按当前渠道打开 */
const TOOLS = [
  {
    key: 'annualReview',
    label: '年度合作复盘报告',
    title: '年度合作复盘',
    component: AnnualReviewPage,
    perm: 'channel:annual-review:query',
    scoped: true
  },
  {
    key: 'handover',
    label: '交接包',
    title: '交接包',
    component: HandoverPage,
    perm: 'channel:handover:query',
    scoped: true
  },
  {
    key: 'partyRule',
    label: '合作底线规则',
    title: '合作底线规则',
    component: PartyRulePage,
    perm: 'channel:party-rule:query',
    scoped: true
  },
  {
    key: 'pattern',
    label: '回款规律（付款条款、预算节奏）',
    title: '回款规律',
    component: CollectionPatternPanel,
    perm: 'channel:payment-term:query',
    divided: true
  },
  {
    key: 'hierarchy',
    label: '按上级渠道汇总',
    title: '按上级渠道汇总',
    component: PartyHierarchyPage,
    perm: 'channel:party-hierarchy:query'
  },
  {
    key: 'scenario',
    label: '情景推演（批量改价看欠款）',
    title: '情景推演',
    component: ScenarioPage,
    perm: 'channel:scenario:query'
  },
  { key: 'export', label: '导出 Excel（原表格式）', perm: 'channel:export:debt', divided: true }
]
/** 19. 导出回 Excel：按原表的列导出当前渠道（全部渠道时导出全部） */
const exportExcel = async () => {
  const scoped = channel.value !== undefined && channel.value !== 0 ? channel.value : undefined
  const data = await ChannelExportApi.exportDebt(scoped)
  download.excel(data, `电信欠款-${scoped ? channelLabel.value : '全部渠道'}.xls`)
}
const visibleTools = computed(() => TOOLS.filter((item) => checkPermi([item.perm])))
const toolVisible = ref(false)
const toolTitle = ref('')
const toolComponent = shallowRef()
const toolProps = ref<Record<string, unknown>>({})
const openTool = (key: string) => {
  const tool = TOOLS.find((item) => item.key === key)
  if (!tool) return
  if (key === 'export') return exportExcel()
  const scoped = channel.value !== undefined && channel.value !== 0 ? channel.value : undefined
  toolTitle.value = tool.title + (tool.scoped && scoped ? ' · ' + channelLabel.value : '')
  toolProps.value = tool.scoped && scoped ? { channelPartyId: scoped } : {}
  toolComponent.value = tool.component
  toolVisible.value = true
}
// 按分累加再换算：浮点直接加会出现 0.01 的尾差，坏账合计被对账的人挑出来
const writeoffTotal = computed(() => sumAmounts(writeoffs.value.map((item) => item.amount)))
const visibleLogs = computed(() =>
  channel.value === undefined
    ? collectionLogs.value
    : collectionLogs.value.filter((item) => (item.channelPartyId ?? 0) === channel.value)
)
const visibleWriteoffs = computed(() =>
  channel.value === undefined
    ? writeoffs.value
    : writeoffs.value.filter((item) => (item.channelPartyId ?? 0) === channel.value)
)
const openCollectionLog = () => logRef.value?.open({ channelPartyId: channel.value })
const openWriteoff = () => writeoffRef.value?.open({ channelPartyId: channel.value })
const removeLog = async (item: CollectionLog) => {
  await message.dangerConfirm('删除后这条催款记录不再出现在列表里，不可恢复。', {
    title: '删除这条催款记录？',
    action: '删除'
  })
  await DebtApi.deleteCollectionLog(item.id)
  message.success('已删除')
  await getData()
}
const removeWriteoff = async (item: DebtWriteoff) => {
  await message.dangerConfirm('删除后这笔核销不再计入坏账核销统计，不可恢复。', {
    title: '删除这笔核销记录？',
    action: '删除'
  })
  await DebtApi.deleteWriteoff(item.id)
  message.success('已删除')
  await getData()
}

// ---------------------------------------------------------------- E-59 风险清单复制

/**
 * E-59：把欠款页当前筛选出的「风险项目」拼成一段纯文本，周会上直接念/发。
 * 口径：有欠款的项目（开发成本差额 + 实际收款差额 > 0），按欠款从大到小；
 * 金额只在有欠款权限时出现（没有就只列项目与原因），零 Emoji、不使用表格符号。
 */
const buildRiskDigest = () => {
  const risky = filteredProjects.value
    .map((row) => ({ row, gap: positiveGap(row) }))
    .filter((item) => item.gap > 0)
    .sort((a, b) => b.gap - a.gap)
    .slice(0, 20)
  if (!risky.length) {
    return ''
  }
  const today = new Date()
  const lines: string[] = [
    `渠道欠款风险清单（${today.getMonth() + 1} 月 ${today.getDate()} 日，共 ${risky.length} 个）`,
    ''
  ]
  risky.forEach((item, index) => {
    const parts = [`${index + 1}. ${item.row.opportunityName}`]
    if (channel.value === undefined && item.row.channelName) parts.push(item.row.channelName)
    if (Number.isFinite(item.gap)) parts.push(`还欠 ${formatAmount(item.gap, '')} 元`)
    if (item.row.debtSinceDate) {
      const days = Math.floor(
        (today.getTime() -
          new Date(`${String(item.row.debtSinceDate).slice(0, 10)}T00:00:00`).getTime()) /
          86400000
      )
      if (days > 0) parts.push(`已挂 ${days} 天`)
    }
    if (item.row.missing) parts.push(`缺 ${item.row.missing}`)
    if (item.row.collectionPartyName) parts.push(`经${item.row.collectionPartyName}回款`)
    lines.push(parts.join('，'))
  })
  const sum = risky.reduce((acc, item) => acc + item.gap, 0)
  lines.push('', `合计 ${formatAmount(sum, '')} 元（前 ${risky.length} 个）`)
  return lines.join('\n')
}

/** 复制风险清单：成功后提示条数 */
const copyRiskDigest = async () => {
  const text = buildRiskDigest()
  if (!text) {
    message.info('当前没有欠款项目，无清单可复制')
    return
  }
  const ok = await copyPlainText(text)
  message[ok ? 'success' : 'warning'](
    ok ? '风险清单已复制，可直接贴到周会群' : '复制失败，请手动选择文字复制'
  )
}

// ---------------------------------------------------------------- E-43 承诺摘要

/**
 * 承诺摘要：只算当前选中渠道（全部渠道时算全部）。
 * 兑现率只按「已到期 / 已结案」的承诺算——未到期的承诺说兑现率没意义。
 */
const promiseSummary = computed(() => {
  const rows =
    channel.value === undefined
      ? promises.value
      : promises.value.filter((row) => (row.channelPartyId ?? 0) === channel.value)
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  const dueRows = rows.filter(
    (row) =>
      row.promisedDate && new Date(`${String(row.promisedDate).slice(0, 10)}T00:00:00`) <= today
  )
  const fulfilled = dueRows.filter((row) => row.status === 'fulfilled').length
  const overdueRows = rows.filter(
    (row) =>
      row.status === 'open' &&
      row.promisedDate &&
      new Date(`${String(row.promisedDate).slice(0, 10)}T00:00:00`) < today
  )
  const latest = rows
    .map((row) =>
      row.promisedDate
        ? new Date(`${String(row.promisedDate).slice(0, 10)}T00:00:00`).getTime()
        : null
    )
    .filter((time): time is number => time != null)
    .sort((a, b) => b - a)[0]
  return {
    total: rows.length,
    overdueCount: overdueRows.length,
    sampleCount: dueRows.length,
    fulfillRate: dueRows.length ? fulfilled / dueRows.length : null,
    lastPromiseDays: latest == null ? null : Math.floor((today.getTime() - latest) / 86400000)
  }
})

/** 点摘要条：切到「还款承诺」页签 */
const openPromiseTab = () => {
  // 页内锚点：直接滚到「还款承诺」那一块（Tab 用 name="promise" 定位）
  const tab = document.querySelector<HTMLElement>('#tab-promise')
  tab?.click()
  document
    .querySelector('#debt-collection-tabs')
    ?.scrollIntoView({ behavior: 'smooth', block: 'start' })
}

// ---------------------------------------------------------------- E-26 渠道主从

/** 左列渠道：按结算渠道归组项目，并折出三段账龄（按欠款起算日估算） */
const masterChannels = computed(() => {
  const byChannel = new Map<number, { name: string; rows: DebtProject[] }>()
  for (const row of projects.value) {
    const key = row.channelPartyId ?? 0
    const group = byChannel.get(key) ?? { name: row.channelName || '未指定渠道', rows: [] }
    group.rows.push(row)
    byChannel.set(key, group)
  }
  const today = Date.now()
  const bucketOf = (row: DebtProject, gap: number) => {
    if (!row.debtSinceDate) return { under30: 0, mid: 0, over90: 0, unknown: gap }
    const days = Math.floor(
      (today - new Date(`${String(row.debtSinceDate).slice(0, 10)}T00:00:00`).getTime()) / 86400000
    )
    if (days <= 30) return { under30: gap, mid: 0, over90: 0, unknown: 0 }
    if (days <= 90) return { under30: 0, mid: gap, over90: 0, unknown: 0 }
    return { under30: 0, mid: 0, over90: gap, unknown: 0 }
  }
  return [...byChannel.entries()]
    .map(([key, group]) => {
      const rows = group.rows
        .map((row) => ({
          opportunityId: row.opportunityId,
          opportunityName: row.opportunityName,
          outstanding: positiveGap(row)
        }))
        .filter((row) => row.outstanding > 0)
        .sort((a, b) => b.outstanding - a.outstanding)
      const sum = { under30: 0, mid: 0, over90: 0, unknown: 0 }
      for (const row of group.rows) {
        const gap = positiveGap(row)
        if (gap <= 0) continue
        const bucket = bucketOf(row, gap)
        sum.under30 += bucket.under30
        sum.mid += bucket.mid
        sum.over90 += bucket.over90
        sum.unknown += bucket.unknown
      }
      // E-54：最近一次成交（本项目里该渠道最近一份已签本方合同的签署日）
      const lastWon = group.rows
        .map((row) => (row as { lastWonDate?: string | null }).lastWonDate)
        .filter((date): date is string => !!date)
        .sort((a, b) => b.localeCompare(a))[0]
      const wonDays = lastWon
        ? Math.floor(
            (Date.now() - new Date(`${lastWon.slice(0, 10)}T00:00:00`).getTime()) / 86400000
          )
        : null
      const log = collectionLogs.value.find((item) => (item.channelPartyId ?? 0) === key)
      return {
        key: String(key),
        name: group.name,
        amount: Math.round((sum.under30 + sum.mid + sum.over90 + sum.unknown) * 100) / 100,
        projectCount: group.rows.length,
        under30: Math.round(sum.under30 * 100) / 100,
        mid: Math.round(sum.mid * 100) / 100,
        over90: Math.round(sum.over90 * 100) / 100,
        rows,
        lastLog: log
          ? `${log.logDate} · ${log.result ?? ''}${log.content ? '：' + log.content : ''}`
          : null,
        lastWonText: wonDays == null ? null : wonDays === 0 ? '今天刚成交' : `${wonDays} 天前成交`,
        // E-60：最后一次催款距今天数（按催款日志日期，与「最近一次催款」同一份数据）
        lastLogDays: log?.logDate
          ? Math.max(
              0,
              Math.floor(
                (Date.now() - new Date(`${String(log.logDate).slice(0, 10)}T00:00:00`).getTime()) /
                  86400000
              )
            )
          : null
      }
    })
    .sort((a, b) => b.amount - a.amount)
})

/** 当前选中的渠道（默认第一个有欠款的） */
const activeMasterKey = ref('')
watch(
  masterChannels,
  (list) => {
    if (!list.some((item) => item.key === activeMasterKey.value)) {
      activeMasterKey.value = list[0]?.key ?? ''
    }
  },
  { immediate: true }
)

const pickMaster = (index: number) => {
  const item = masterChannels.value[index]
  if (!item) return
  activeMasterKey.value = item.key
  selectChannel(Number(item.key))
}

/** ↑/↓ 切渠道：同时把整页数据切到该渠道 */
const stepMaster = (delta: number) => {
  const list = masterChannels.value
  if (!list.length) return
  const index = Math.max(
    0,
    list.findIndex((item) => item.key === activeMasterKey.value)
  )
  pickMaster((index + delta + list.length) % list.length)
}

/** 主从里点项目：进项目详情 */
const pickMasterProject = (opportunityId: number) => openProjectDetail(opportunityId)

const filteredProjects = computed(() => {
  if (filter.value === 'gap') {
    return projects.value.filter(
      (row) => Number(row.costGap) !== 0 || Number(row.collectionGap) !== 0
    )
  }
  if (filter.value === 'missing') return projects.value.filter((row) => row.missing)
  if (filter.value === 'noEvidence')
    return projects.value.filter((row) => row.agreedPrice != null && !row.agreedEvidenceType)
  return projects.value
})
const gapClass = (value?: number | null) =>
  value === null || value === undefined
    ? ''
    : Number(value) > 0
      ? 'gap-owed'
      : Number(value) < 0
        ? 'gap-negative'
        : ''

// 四期（W-5）：请求序号。快速切渠道时慢返回会覆盖新渠道的数据，这里丢弃过期结果。
let loadSeq = 0

const getData = async () => {
  const seq = ++loadSeq
  loading.value = true
  try {
    // 一个请求取齐整页数据；服务端项目欠款明细只算一遍，各块数字一致
    const data = await DebtApi.overview(channel.value)
    if (seq !== loadSeq) return
    total.value = data.total
    summary.value = data.summary
    loadedAt.value = new Date().toISOString()
    projects.value = data.projects
    if (!Object.keys(promiseMap.value).length) loadPromises()
    repayments.value = data.repayments
    channels.value = data.channels
    collectionChannels.value = data.collectionChannels
    fees.value = data.fees
    stuckDeals.value = data.stuckDeals
    aging.value = data.aging
    collectionLogs.value = data.collectionLogs
    writeoffs.value = data.writeoffs
    profile.value = data.profile ?? undefined
    health.value = data.health ?? undefined
    forecast.value = data.forecast
    await loadRules()
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

const openDetail = (row: DebtProject) => openProjectDetail(row.opportunityId)

/**
 * 给这家渠道配过的合作底线（只展示，不计算）：当面谈价/催款时
 * 能立刻说出「我们给自己定的底线是多少、现在是什么水平」，不再凭印象。
 * 没配过就不显示；按当前渠道取，看全部渠道时不出（那是别的渠道的底线，混着看没意义）。
 */
const rules = ref<PartyRule[]>([])
const scopedRules = computed(() => (channel.value === undefined ? [] : rules.value))
const thresholdText = (rule: PartyRule) => {
  const value = Number(rule.threshold)
  if (!Number.isFinite(value)) return '—'
  if (rule.ruleType === 'party_debt_cap' || rule.ruleType === 'project_gap_cap') {
    return formatMoneyExact(value)
  }
  return (value * 100).toFixed(1).replace(/\.0$/, '') + '%'
}
const loadRules = async () => {
  if (channel.value === undefined || !checkPermi(['channel:party-rule:query'])) {
    rules.value = []
    return
  }
  try {
    rules.value = await PartyRuleApi.list(channel.value)
  } catch {
    rules.value = []
  }
}

/** 主联系人电话只去掉空格与连字符，不臆造国家码，也不拼分机 */
const telHref = (phone?: string | null) => 'tel:' + String(phone ?? '').replace(/[\s-]/g, '')

const repayVisible = ref(false)
const repaySaving = ref(false)
const repayForm = reactive<{
  amount: string
  repaidDate: string
  remark: string
  channelPartyId?: number
  repayKind: 'cash' | 'offset'
  offsetOpportunityId?: number
  /** 幂等键：同一次登记重复提交只会落一笔（后端按它去重） */
  requestKey: string
}>({
  amount: '',
  repaidDate: '',
  remark: '',
  repayKind: 'cash',
  offsetOpportunityId: undefined,
  requestKey: ''
})
const today = () => {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}
const openRepay = () => {
  repayForm.amount = ''
  repayForm.repaidDate = today()
  // 新开一次登记 = 新的一笔：换一个新的幂等键
  repayForm.requestKey = generateUUID()
  repayForm.remark = ''
  repayForm.repayKind = 'cash'
  repayForm.offsetOpportunityId = undefined
  repayForm.channelPartyId = channel.value
    ? channel.value
    : (channels.value.find((c) => c.channelPartyId)?.channelPartyId ?? undefined)
  repayVisible.value = true
}
const submitRepay = async () => {
  const amount = Number(String(repayForm.amount).replace(/,/g, ''))
  if (!amount || amount <= 0) {
    message.warning('请填写大于 0 的还款金额')
    return
  }
  if (repayForm.repayKind === 'offset' && !repayForm.offsetOpportunityId) {
    message.warning('请选择用于抵债的补偿项目')
    return
  }
  repaySaving.value = true
  try {
    // 每次「打开抽屉」生成一个幂等键并复用：手快点两下或超时重试都不会变成两笔还款
    repayForm.requestKey = repayForm.requestKey || generateUUID()
    await DebtApi.createRepayment({
      amount,
      repaidDate: repayForm.repaidDate,
      remark: repayForm.remark,
      channelPartyId: repayForm.channelPartyId || undefined,
      repayKind: repayForm.repayKind,
      offsetOpportunityId:
        repayForm.repayKind === 'offset' ? repayForm.offsetOpportunityId : undefined,
      requestKey: repayForm.requestKey
    })
    message.success('已登记还款')
    repayVisible.value = false
    // 这一笔已落库：下次打开对话框会重新生成键，避免沿用
    repayForm.requestKey = ''
    await getData()
  } finally {
    repaySaving.value = false
  }
}
const removeRepay = async (item: DebtRepayment) => {
  await message.dangerConfirm('删除后欠款会相应增加，由这笔还款自动兑现的还款承诺会一并回滚。', {
    title: '删除这笔还款记录？',
    action: '删除'
  })
  await DebtApi.deleteRepayment(item.id)
  message.success('已删除')
  await getData()
}

const removeFee = async (item: CollectionFee) => {
  await message.dangerConfirm(
    '删除后这笔通道费不再计入，欠款金额不受影响。这个操作会记进系统日志。',
    {
      title: '删除这笔通道费？',
      action: '删除'
    }
  )
  await DebtApi.deleteFee(item.id)
  message.success('已删除')
  await getData()
}

onMounted(getData)
const refreshOnChange = () => getData()
onMounted(() => window.addEventListener(CHANNEL_DATA_CHANGED, refreshOnChange))
onBeforeUnmount(() => window.removeEventListener(CHANNEL_DATA_CHANGED, refreshOnChange))
</script>

<style scoped>
.debt-profile__down {
  font-style: normal;
  color: var(--el-color-danger);
}

.debt-profile__up {
  font-style: normal;
  color: var(--el-color-success);
}

.debt {
  padding: 0 0 16px;
}

.debt-channels {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 12px;
}

.debt-channel {
  position: relative;

  display: flex;
  align-items: baseline;
  gap: 8px;
  padding: 8px 14px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: var(--el-bg-color);
  cursor: pointer;
  font-size: 13px;
}

.debt-channel b {
  font-size: 15px;
  font-variant-numeric: tabular-nums;
}

.debt-channel em {
  font-style: normal;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.debt-channel.is-active {
  border-color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  color: var(--el-color-primary);
}

.debt-summary {
  display: grid;
  grid-template-columns: 1.4fr repeat(3, 1fr);
  gap: 12px;
}

.debt-main,
.debt-cell {
  padding: 16px 18px;
  border-radius: 8px;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
}

.debt-main {
  background: var(--el-color-danger-light-9);
  border-color: var(--el-color-danger-light-7);
}

.debt-main__label,
.debt-cell__label {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.debt-main__value {
  margin-top: 4px;
  font-size: 30px;
  font-weight: 700;
  color: var(--el-color-danger);
  font-variant-numeric: tabular-nums;
}

.debt-cell__value {
  margin-top: 4px;
  font-size: 22px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}

.debt-main__hint,
.debt-cell__hint {
  margin-top: 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.debt-totals {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 24px;
  margin-top: 12px;
  padding: 10px 14px;
  border-radius: 8px;
  background: var(--el-fill-color-light);
  font-size: 13px;
  color: var(--el-text-color-regular);
}

.debt-totals b {
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-primary);
}

.debt-missing {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 12px;
  padding: 8px 14px;
  border-radius: 8px;
  background: var(--el-color-warning-light-9);
  border: 1px solid var(--el-color-warning-light-7);
  font-size: 13px;
  color: var(--el-color-warning-dark-2);
}

.debt-missing__icon {
  font-size: 16px;
}

.debt-totals__fee {
  color: var(--el-color-warning-dark-2);
}

.fee-amount {
  color: var(--el-color-warning-dark-2);
}

.text-muted {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.fee-intro {
  margin-bottom: 8px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--el-text-color-secondary);
}

.fee-channel {
  margin-bottom: 10px;
  padding: 10px 12px;
  border-radius: 8px;
  background: var(--el-color-warning-light-9);
}

.fee-channel__head {
  display: flex;
  justify-content: space-between;
  margin-bottom: 4px;
  font-size: 13px;
}

.fee-channel__head span,
.fee-channel__years {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.fee-channel__row {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
  font-variant-numeric: tabular-nums;
}

.fee-channel__years {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
  margin-top: 4px;
}

.contact-call {
  font-variant-numeric: tabular-nums;
  color: var(--el-color-primary);
  text-decoration: none;
}

.contact-call:hover {
  text-decoration: underline;
}

.paid-gap {
  font-size: 12px;
  color: var(--el-color-warning-dark-2);
  font-variant-numeric: tabular-nums;
}

.debt-totals__muted {
  margin-left: 4px;
  font-size: 12px;
  font-style: normal;
  color: var(--el-text-color-secondary);
}

.debt-profile__sample {
  margin-left: 4px;
  font-size: 12px;
  font-style: normal;
  color: var(--el-text-color-secondary);
}

.debt-totals__neg {
  color: var(--el-color-success);
}

.debt-totals__warn {
  color: var(--el-color-warning-dark-2);
}

.debt-profile {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 20px;
  margin-top: 8px;
  padding: 8px 14px;
  border-radius: 8px;
  background: var(--el-color-primary-light-9);
  font-size: 13px;
  color: var(--el-text-color-regular);
}

.debt-profile__title {
  font-weight: 600;
  color: var(--el-color-primary);
}

.debt-profile b {
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-primary);
}

.debt-forecast {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 16px;
  margin-top: 8px;
  padding: 10px 14px;
  border-radius: 8px;
  border: 1px solid var(--el-border-color-lighter);
  font-size: 13px;
}

.debt-forecast__title {
  font-weight: 600;
}

.debt-forecast__buckets {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
}

.debt-forecast__bucket {
  padding: 4px 10px;
  border-radius: 6px;
  background: var(--el-fill-color-light);
}

.debt-forecast__month {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.debt-forecast__amount {
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.debt-forecast__hint {
  font-size: 11px;
  color: var(--el-text-color-secondary);
}

.debt-forecast__total {
  margin-left: auto;
  color: var(--el-text-color-secondary);
}

.debt-forecast__empty {
  flex: 1 1 100%;
  padding: 4px 0 2px;
}

.debt-forecast__empty-title {
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.debt-forecast__empty-hint {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--el-text-color-secondary);
}

.debt-forecast__total b {
  color: var(--el-text-color-primary);
  font-variant-numeric: tabular-nums;
}

.gap-owed {
  font-weight: 600;
  color: var(--el-color-danger);
}

.gap-negative {
  color: var(--el-color-success);
}

.source-icon {
  color: var(--el-text-color-placeholder);
}

.missing-icon {
  vertical-align: middle;
  color: var(--el-color-warning);
}

.repay {
  position: relative;
  padding: 10px 0;
  border-top: 1px solid var(--el-border-color-extra-light);
}

.repay:first-of-type {
  border-top: 0;
}

.repay__main {
  display: flex;
  align-items: baseline;
  gap: 10px;
}

.repay__amount {
  font-size: 16px;
  font-variant-numeric: tabular-nums;
}

.repay__date {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.repay__remark {
  margin-top: 2px;
  font-size: 13px;
  color: var(--el-text-color-regular);
}

.repay__del {
  position: absolute;
  top: 10px;
  right: 0;
}

.tab-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}

.tab-head__hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.log-row {
  position: relative;
  padding: 10px 0;
  border-top: 1px solid var(--el-border-color-extra-light);
}

.log-row:first-of-type {
  border-top: 0;
}

.log-row__main {
  display: flex;
  align-items: baseline;
  gap: 10px;
  font-size: 13px;
}

.log-row__who {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.log-row__text,
.log-row__next {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-text-color-regular);
}

.log-row__next {
  color: var(--el-color-primary);
}

.log-row__del {
  position: absolute;
  top: 10px;
  right: 0;
}

@media (max-width: 992px) {
  .debt-summary {
    grid-template-columns: 1fr 1fr;
  }

  .debt-main {
    grid-column: 1 / -1;
  }
}

/* E-13：渠道卡片悬停出「复制对账单」（位置预留，不挤动金额） */
.debt-channel__copy {
  position: absolute;
  right: 8px;
  bottom: 4px;
  padding: 0 5px;
  font-size: 11px;
  line-height: 16px;
  color: var(--el-color-primary);
  background: var(--el-bg-color);
  border: 1px solid var(--el-color-primary-light-5);
  border-radius: 3px;
  opacity: 0;
  cursor: pointer;
  transition: opacity 0.12s ease;
}

.debt-channel:hover .debt-channel__copy {
  opacity: 1;
}

/* E-43：还款承诺摘要条 */
.promise-strip {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 12px;
  margin-top: 10px;
  padding: 8px 12px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  cursor: pointer;

  &:hover {
    border-color: var(--el-color-primary-light-5);
  }

  &.is-warn {
    border-color: var(--el-color-warning-light-5);
    background: var(--el-color-warning-light-9);
  }

  b {
    color: var(--el-text-color-primary);
    font-variant-numeric: tabular-nums;
  }
}

.promise-strip__label {
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.promise-strip__rate em {
  font-style: normal;
  color: var(--el-text-color-placeholder);
}

.promise-strip__bad {
  color: var(--el-color-warning-dark-2);
}
</style>

<style scoped>
/* ------------------------------------------------------------------ */
/* 九期 Phase 3：总控欠款账 LiquidGlass 令牌体系（classic 老版零污染）  */
/* ------------------------------------------------------------------ */

/* 渠道切换：单色描边 + 浅压印选中，不再套蓝底 */
html[data-ui-edition='liquid'] .debt-channel {
  color: var(--tx2);
  background: transparent;
  border: 1px solid var(--line2);
  border-radius: var(--rc);
}

html[data-ui-edition='liquid'] .debt-channel:hover {
  border-color: var(--ink-ctl);
}

html[data-ui-edition='liquid'] .debt-channel.is-active {
  color: var(--tx);
  background: var(--ink-ctl-s);
  border-color: var(--ink-ctl);
}

html[data-ui-edition='liquid'] .debt-channel b {
  color: var(--tx);
  font-variant-numeric: tabular-nums;
  font-feature-settings: 'tnum' 1;
}

html[data-ui-edition='liquid'] .debt-channel em {
  color: var(--tx3);
}

html[data-ui-edition='liquid'] .debt-channel__copy {
  color: var(--tx2);
  background: var(--pop-bg);
  border-color: var(--line2);
  border-radius: 6px;
}

/* 汇总：去嵌套描边白卡，只留标题 + 细分割线；「还欠」用语义色竖条点明 */
html[data-ui-edition='liquid'] .debt-summary {
  gap: 0;
}

html[data-ui-edition='liquid'] .debt-main,
html[data-ui-edition='liquid'] .debt-cell {
  padding: 12px 16px;
  background: transparent;
  border: 0;
  border-top: 1px solid var(--line);
  border-radius: 0;
}

html[data-ui-edition='liquid'] .debt-main {
  position: relative;
  border-left: 2px solid var(--bad);
}

html[data-ui-edition='liquid'] .debt-main__label,
html[data-ui-edition='liquid'] .debt-cell__label {
  color: var(--tx2);
}

html[data-ui-edition='liquid'] .debt-main__value {
  font-size: 40px;
  font-weight: 500;
  color: var(--bad);
  font-variant-numeric: tabular-nums;
  font-feature-settings: 'tnum' 1;
}

html[data-ui-edition='liquid'] .debt-cell__value {
  font-size: 26px;
  font-weight: 500;
  color: var(--tx);
  font-variant-numeric: tabular-nums;
  font-feature-settings: 'tnum' 1;
}

html[data-ui-edition='liquid'] .debt-main__hint,
html[data-ui-edition='liquid'] .debt-cell__hint {
  color: var(--tx3);
}

/* 合计带 / 回款预测：液态玻璃卡（底座由 data-glass 画，文字用清晰 tx / tx2） */
html[data-ui-edition='liquid'] .debt-totals {
  padding: 10px 14px;
  color: var(--tx2);
  background: transparent;
  border: 0;
  border-radius: var(--r);
}

html[data-ui-edition='liquid'] .debt-totals b {
  color: var(--tx);
  font-variant-numeric: tabular-nums;
  font-feature-settings: 'tnum' 1;
}

html[data-ui-edition='liquid'] .debt-totals__muted,
html[data-ui-edition='liquid'] .debt-profile__sample {
  color: var(--tx3);
}

html[data-ui-edition='liquid'] .debt-totals__fee,
html[data-ui-edition='liquid'] .debt-totals__warn,
html[data-ui-edition='liquid'] .fee-amount,
html[data-ui-edition='liquid'] .paid-gap {
  color: var(--warn);
}

html[data-ui-edition='liquid'] .debt-totals__neg,
html[data-ui-edition='liquid'] .gap-negative {
  color: var(--ok);
}

html[data-ui-edition='liquid'] .gap-owed {
  color: var(--bad);
}

/* 缺价格提示：警示语义底 */
html[data-ui-edition='liquid'] .debt-missing {
  color: var(--warn);
  background: var(--warn-s);
  border: 0;
  border-radius: var(--rc);
}

html[data-ui-edition='liquid'] .debt-missing__icon {
  color: var(--warn);
}

/* 渠道画像 / 合作底线 / 回款预测：浅槽 + 细分割线，去掉描边白卡 */
html[data-ui-edition='liquid'] .debt-profile {
  color: var(--tx2);
  background: var(--subtle-bg);
  border-radius: var(--rc);
}

html[data-ui-edition='liquid'] .debt-profile__title {
  color: var(--tx);
}

html[data-ui-edition='liquid'] .debt-profile b {
  color: var(--tx);
  font-variant-numeric: tabular-nums;
}

html[data-ui-edition='liquid'] .debt-profile__down {
  color: var(--bad);
}

html[data-ui-edition='liquid'] .debt-profile__up {
  color: var(--ok);
}

html[data-ui-edition='liquid'] .debt-forecast {
  padding: 10px 14px;
  color: var(--tx2);
  background: transparent;
  border: 0;
  border-top: 0;
  border-radius: var(--r);
}

html[data-ui-edition='liquid'] .debt-forecast__title {
  color: var(--tx);
}

html[data-ui-edition='liquid'] .debt-forecast__bucket {
  background: var(--subtle-bg);
  border-radius: var(--rc);
}

html[data-ui-edition='liquid'] .debt-forecast__month,
html[data-ui-edition='liquid'] .debt-forecast__hint,
html[data-ui-edition='liquid'] .debt-forecast__total {
  color: var(--tx2);
}

html[data-ui-edition='liquid'] .debt-forecast__amount {
  color: var(--tx);
  font-variant-numeric: tabular-nums;
}

html[data-ui-edition='liquid'] .debt-forecast__total b {
  color: var(--tx);
}

/* 还款承诺摘要条：细分割线 + 警示语义 */
html[data-ui-edition='liquid'] .promise-strip {
  color: var(--tx2);
  border: 0;
  border-top: 1px solid var(--line);
  border-radius: 0;
}

html[data-ui-edition='liquid'] .promise-strip:hover {
  background: var(--hov);
}

html[data-ui-edition='liquid'] .promise-strip.is-warn {
  background: var(--warn-s);
}

html[data-ui-edition='liquid'] .promise-strip__label,
html[data-ui-edition='liquid'] .promise-strip b {
  color: var(--tx);
}

html[data-ui-edition='liquid'] .promise-strip__rate em {
  color: var(--tx3);
}

html[data-ui-edition='liquid'] .promise-strip__bad {
  color: var(--bad);
}

/* 表格与明细：文字色 / 语义色统一走令牌，金额等宽 */
html[data-ui-edition='liquid'] .contact-call {
  color: var(--ac);
}

html[data-ui-edition='liquid'] .repay {
  border-top-color: var(--line);
}

html[data-ui-edition='liquid'] .repay__amount {
  color: var(--tx);
  font-variant-numeric: tabular-nums;
  font-feature-settings: 'tnum' 1;
}

html[data-ui-edition='liquid'] .repay__date,
html[data-ui-edition='liquid'] .log-row__who,
html[data-ui-edition='liquid'] .tab-head__hint,
html[data-ui-edition='liquid'] .text-muted,
html[data-ui-edition='liquid'] .fee-intro {
  color: var(--tx3);
}

html[data-ui-edition='liquid'] .repay__remark,
html[data-ui-edition='liquid'] .log-row__text {
  color: var(--tx2);
}

html[data-ui-edition='liquid'] .log-row {
  border-top-color: var(--line);
}

html[data-ui-edition='liquid'] .log-row__next {
  color: var(--ac);
}

html[data-ui-edition='liquid'] .fee-channel {
  background: var(--warn-s);
  border-radius: var(--rc);
}

html[data-ui-edition='liquid'] .fee-channel__head span,
html[data-ui-edition='liquid'] .fee-channel__years {
  color: var(--tx3);
}

html[data-ui-edition='liquid'] .source-icon {
  color: var(--tx-ph);
}

html[data-ui-edition='liquid'] .missing-icon {
  color: var(--warn);
}

/* 汇总主卡 + 项目表格容器：透明底 + 圆角 --r，玻璃面交给 data-glass（classic 老版零污染） */
html[data-ui-edition='liquid'] .debt-summary {
  padding: 0 4px;
  background: transparent;
  border-radius: var(--r);
}

html[data-ui-edition='liquid'] .debt-table-wrap {
  background: transparent;
  border-radius: var(--rc);
}
</style>
