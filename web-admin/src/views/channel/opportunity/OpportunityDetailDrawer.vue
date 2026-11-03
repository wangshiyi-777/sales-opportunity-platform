<template>
  <!--
    inline 模式下渲染成普通容器（「项目详情」整页用），否则是抽屉。
    两种形态共用同一份内容与状态，避免详情逻辑写两遍。
  -->
  <component
    :is="inline ? 'div' : ElDrawer"
    v-if="inline || drawerVisible"
    v-bind="wrapperProps"
    :class="{ 'opp-inline': inline }"
  >
    <!-- 常用操作：主操作留在外面，次要的收进「更多」（「问助手」走顶栏入口，这里不再放） -->
    <div class="opp-actions">
      <el-button
        size="small"
        type="primary"
        v-hasPermi="['channel:follow-up:create']"
        @click="followUpFormRef.open('create', undefined, opportunityId)"
      >
        <Icon icon="ep:edit-pen" class="mr-4px" /> 记跟进
      </el-button>
      <el-button
        size="small"
        v-hasPermi="['channel:receipt:create']"
        @click="receiptFormRef.open('create', undefined, { opportunityId })"
      >
        <Icon icon="ep:money" class="mr-4px" /> 登记到账
      </el-button>
      <el-dropdown trigger="click" @command="onActionCommand">
        <el-button size="small">
          更多<Icon icon="ep:arrow-down" class="ml-4px" />
        </el-button>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item
              v-if="
                checkPermi(['channel:opportunity:update']) || checkPermi(['channel:debt:query'])
              "
              command="price"
            >
              价格与凭证
            </el-dropdown-item>
            <el-dropdown-item v-if="checkPermi(['channel:debt:query'])" command="share">
              分享
            </el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </div>

    <!-- 按「谈 → 签 → 收」分组；组内再切具体记录 -->
    <el-tabs v-model="activeGroup" class="opp-groups">
      <el-tab-pane v-for="group in GROUPS" :key="group.key" :name="group.key">
        <template #label>
          {{ group.label
          }}<span v-if="groupCount(group) > 0" class="opp-groups__count">{{
            groupCount(group)
          }}</span>
        </template>
      </el-tab-pane>
    </el-tabs>
    <div v-loading="loading" class="opp-panes">
      <section v-if="isGroupTab('overview')" id="opp-section-overview" class="opp-section">
        <!-- 缺价格提示（仅「项目详情」整页内嵌的精简形态）：点一下直接去补 -->
        <template v-if="compact">
          <el-alert
            v-if="prices.cost === null"
            type="warning"
            :closable="false"
            class="opp-missing-alert"
            @click="openPriceEvidence"
          >
            <template #title>缺成本价 → 补</template>
          </el-alert>
          <el-alert
            v-if="prices.agreed === null"
            type="warning"
            :closable="false"
            class="opp-missing-alert"
            @click="openPriceEvidence"
          >
            <template #title>缺约定价 → 补</template>
          </el-alert>
          <el-alert
            v-if="missingDebtSince"
            v-hasPermi="['channel:opportunity:update']"
            type="warning"
            :closable="false"
            class="opp-missing-alert"
            @click="openDebtSince"
          >
            <template #title>缺欠款起算日 → 补</template>
          </el-alert>
        </template>
        <!--
          「待确认线索」按新方案删掉：它只从 Excel 备注里来，系统做主账本以后不会再有新的
          （已有的在迁移时转成跟进或待办）。这里先隐藏入口，代码留着。
        -->
        <el-card v-if="false" class="clue-card" shadow="never">
          <template #header>
            <div class="clue-card__header">
              <span>待确认线索（{{ pendingClueCount }}）</span>
              <el-button link type="primary" size="small" @click="clueExpanded = !clueExpanded">
                {{ clueExpanded ? '只看待确认' : '展开全部' }}
              </el-button>
            </div>
          </template>
          <div v-for="clue in visibleClues" :key="clue.id" class="clue-card__item">
            <el-tag size="small" type="warning" effect="plain">{{ CLUE_LABEL[clue.type] }}</el-tag>
            <span class="clue-card__text">{{ clue.text }}</span>
            <span v-if="clue.suggestion" class="clue-card__hint">{{ clue.suggestion }}</span>
            <template v-if="clue.status === 'pending'">
              <el-button
                link
                type="primary"
                size="small"
                :disabled="clue.adoptable === false"
                @click="clueAdoptRef.open(clue)"
                >采纳</el-button
              >
              <el-button link size="small" @click="ignoreClue(clue)">忽略</el-button>
            </template>
            <template v-else-if="clue.status === 'adopted'">
              <el-tag size="small" type="success">已采纳</el-tag>
              <span v-if="clue.result" class="clue-card__hint">{{ clue.result }}</span>
            </template>
            <template v-else>
              <el-tag size="small" type="info">已忽略</el-tag>
              <el-button link size="small" @click="reopenClue(clue)">恢复</el-button>
            </template>
          </div>
        </el-card>
        <div v-if="!compact" class="chain-steps">
          <div
            v-for="(step, index) in chainSteps"
            :key="step.key"
            class="chain-steps__item"
            :class="'is-' + step.state"
            @click="jumpTo(step.tab)"
          >
            <div class="chain-steps__dot">
              <Icon v-if="step.state === 'done'" icon="ep:check" :size="12" />
              <template v-else>{{ index + 1 }}</template>
            </div>
            <div class="chain-steps__body">
              <div class="chain-steps__title">{{ step.title }}</div>
              <div class="chain-steps__hint">{{ step.hint }}</div>
            </div>
          </div>
        </div>
        <div v-if="!compact" class="price-strip">
          <div class="price-strip__item" :class="{ 'is-missing': prices.cost === null }">
            <span>成本价</span><b>{{ formatAmount(prices.cost, '缺') }}</b>
            <em v-if="prices.costFromQuote">报价</em>
          </div>
          <div class="price-strip__item" :class="{ 'is-missing': prices.agreed === null }">
            <span>约定价</span><b>{{ formatAmount(prices.agreed, '缺') }}</b>
            <em v-if="prices.agreedFromQuote">报价</em>
          </div>
          <div class="price-strip__item">
            <span>合同价</span><b>{{ formatAmount(prices.contract, '') }}</b>
          </div>
          <div class="price-strip__item" :class="gapTone(prices.costGap)">
            <span>开发成本差额</span><b>{{ formatAmount(prices.costGap, '') }}</b>
          </div>
          <div class="price-strip__item" :class="gapTone(prices.collectionGap)">
            <span>实际收款差额</span><b>{{ formatAmount(prices.collectionGap, '') }}</b>
          </div>
          <div
            v-if="opportunity?.collectionPartyId || opportunity?.settlementMethod"
            class="price-strip__item"
          >
            <span>回款</span>
            <b class="price-strip__text">{{
              opportunity?.collectionPartyId
                ? '经' + partyName(opportunity.collectionPartyId)
                : settlementLabel(opportunity?.settlementMethod)
            }}</b>
            <em v-if="prices.fee > 0">通道费 {{ formatAmount(prices.fee, '') }}</em>
          </div>
        </div>
        <div v-if="!compact" class="opp-summary">
          <div class="opp-card">
            <div class="opp-card__label">渠道/客户合同额</div>
            <div class="opp-card__value">{{ formatAmount(amounts?.upstreamContractAmount) }}</div>
          </div>
          <div class="opp-card">
            <div class="opp-card__label">本方合同额</div>
            <div class="opp-card__value">{{ formatAmount(amounts?.ownContractAmount) }}</div>
            <div v-if="amounts?.pendingOwnContractCount" class="opp-card__hint">
              另有 {{ amounts.pendingOwnContractCount }} 份待签
            </div>
          </div>
          <div class="opp-card">
            <div class="opp-card__label">应收合计</div>
            <div class="opp-card__value">{{ formatAmount(amounts?.receivableAmount) }}</div>
            <div v-if="Number(amounts?.unplannedAmount) > 0" class="opp-card__hint">
              未排计划 {{ formatAmount(amounts?.unplannedAmount, '') }}
            </div>
          </div>
          <div class="opp-card">
            <div class="opp-card__label">已开票</div>
            <div class="opp-card__value">{{ formatAmount(amounts?.invoicedAmount) }}</div>
            <div v-if="Number(amounts?.uninvoicedAmount) > 0" class="opp-card__hint">
              未开票 {{ formatAmount(amounts?.uninvoicedAmount, '') }}
            </div>
            <div
              v-if="Number(amounts?.invoicedUnreceivedAmount) > 0"
              class="opp-card__hint is-danger"
            >
              开票未收 {{ formatAmount(amounts?.invoicedUnreceivedAmount, '') }}
            </div>
          </div>
          <div class="opp-card">
            <div class="opp-card__label">已收合计</div>
            <div class="opp-card__value text-[var(--el-color-success)]">
              {{ formatAmount(amounts?.receivedAmount) }}
            </div>
          </div>
          <div class="opp-card">
            <div class="opp-card__label">未收</div>
            <div
              class="opp-card__value"
              :class="{ 'text-[var(--el-color-danger)]': Number(amounts?.overdueAmount) > 0 }"
            >
              {{ formatAmount(amounts?.unpaidAmount) }}
            </div>
            <div v-if="Number(amounts?.overdueAmount) > 0" class="opp-card__hint is-danger">
              其中逾期 {{ formatAmount(amounts?.overdueAmount, '') }}
            </div>
          </div>
        </div>
        <div v-if="!compact && amounts?.confirmedQuoteVersionNo" class="opp-quote">
          <span class="opp-quote__title">确认报价 v{{ amounts.confirmedQuoteVersionNo }}</span>
          <span>我方成本 {{ formatAmount(amounts.quoteOurCostAmount, '') }}</span>
          <span>结算价 {{ formatAmount(amounts.quoteChannelSettlementAmount, '') }}</span>
          <span>对外价 {{ formatAmount(amounts.quoteChannelExternalAmount, '') }}</span>
        </div>
        <el-descriptions v-if="!compact" :column="2" border>
          <el-descriptions-item label="商机编码">{{ opportunity?.code }}</el-descriptions-item>
          <el-descriptions-item label="商机名称">{{ opportunity?.name }}</el-descriptions-item>
          <el-descriptions-item label="负责人">
            {{ userName(opportunity?.ownerUserId) }}
          </el-descriptions-item>
          <el-descriptions-item label="阶段">
            <dict-tag
              :type="DICT_TYPE.CHANNEL_OPPORTUNITY_STAGE"
              :value="opportunity?.stage ?? ''"
            />
          </el-descriptions-item>
          <el-descriptions-item label="主渠道主体">
            {{ partyName(opportunity?.primaryChannelPartyId) }}
          </el-descriptions-item>
          <el-descriptions-item label="来源">{{ opportunity?.source }}</el-descriptions-item>
          <el-descriptions-item label="客户预算">
            {{ formatAmount(opportunity?.customerBudget) }}
          </el-descriptions-item>
          <el-descriptions-item label="中标金额">
            {{ formatAmount(opportunity?.awardedAmount) }}
          </el-descriptions-item>
          <el-descriptions-item label="最后跟进时间">
            {{ formatDateTime(opportunity?.lastFollowUpTime) }}
          </el-descriptions-item>
          <el-descriptions-item label="下次跟进时间">
            {{ formatDateTime(opportunity?.nextFollowUpTime) }}
          </el-descriptions-item>
          <el-descriptions-item label="下一步动作">{{
            opportunity?.nextAction
          }}</el-descriptions-item>
          <el-descriptions-item label="预计签约日期">
            {{ opportunity?.expectedSignDate }}
          </el-descriptions-item>
          <el-descriptions-item label="关闭时间">
            {{ formatDateTime(opportunity?.closedTime) }}
          </el-descriptions-item>
          <el-descriptions-item label="关闭说明">{{
            opportunity?.closeReason
          }}</el-descriptions-item>
          <el-descriptions-item label="备注" :span="2">{{
            opportunity?.remark
          }}</el-descriptions-item>
        </el-descriptions>

        <el-divider content-position="left">参与方</el-divider>
        <el-table :data="parties" :stripe="true" size="small">
          <el-table-column label="主体" align="left" min-width="160">
            <template #default="scope">{{ partyName(scope.row.partyId) }}</template>
          </el-table-column>
          <el-table-column label="角色" align="center" prop="role">
            <template #default="scope">
              <dict-tag :type="DICT_TYPE.CHANNEL_OPPORTUNITY_PARTY_ROLE" :value="scope.row.role" />
            </template>
          </el-table-column>
          <el-table-column label="合作说明" align="left" prop="remark" min-width="180" />
        </el-table>

        <!-- 协作成员：单人阶段先隐藏（多人授权还没上，空表没有信息量） -->
        <template v-if="false">
          <el-divider content-position="left">协作成员</el-divider>
          <el-table :data="members" :stripe="true" size="small">
            <el-table-column label="成员" align="left" min-width="120">
              <template #default="scope">{{ userName(scope.row.userId) }}</template>
            </el-table-column>
            <el-table-column label="访问级别" align="center" prop="accessLevel">
              <template #default="scope">
                <dict-tag
                  :type="DICT_TYPE.CHANNEL_OPPORTUNITY_MEMBER_ACCESS_LEVEL"
                  :value="scope.row.accessLevel"
                />
              </template>
            </el-table-column>
            <el-table-column
              label="授权时间"
              align="center"
              prop="grantedTime"
              :formatter="dateTimeFormatter"
              min-width="160"
            />
          </el-table>
        </template>
      </section>

      <section v-if="isGroupTab('followup')" id="opp-section-followup" class="opp-section">
        <div class="opp-section__head">
          <span class="opp-section__title">跟进 {{ followups.length }}</span>
          <span class="opp-section__actions">
            <el-button
              link
              type="primary"
              size="small"
              v-hasPermi="['channel:follow-up:create']"
              @click="followUpFormRef.open('create', undefined, opportunityId)"
            >
              <Icon icon="ep:chat-line-round" class="mr-4px" /> 记跟进
            </el-button>
          </span>
        </div>
        <el-table v-if="followups.length" :data="followups" :stripe="true" size="small">
          <el-table-column
            label="跟进时间"
            align="center"
            prop="occurredTime"
            :formatter="dateTimeFormatter"
            min-width="160"
          />
          <el-table-column label="方式" align="center" prop="method">
            <template #default="scope">
              <dict-tag :type="DICT_TYPE.CHANNEL_FOLLOW_UP_METHOD" :value="scope.row.method" />
            </template>
          </el-table-column>
          <el-table-column label="跟进人" align="left" min-width="100">
            <template #default="scope">{{ userName(scope.row.authorUserId) }}</template>
          </el-table-column>
          <el-table-column label="沟通内容" align="left" prop="content" min-width="220" />
          <el-table-column label="下一步动作" align="left" prop="nextAction" min-width="160" />
          <el-table-column label="操作" align="center" width="80" fixed="right">
            <template #default="scope">
              <el-button
                link
                type="primary"
                v-hasPermi="['channel:follow-up:update']"
                @click="followUpFormRef.open('update', scope.row.id)"
              >
                编辑
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </section>

      <section v-if="isGroupTab('requirement')" id="opp-section-requirement" class="opp-section">
        <div class="opp-section__head">
          <span class="opp-section__title">需求 {{ requirements.length }}</span>
          <span class="opp-section__actions">
            <el-button
              link
              type="primary"
              size="small"
              v-hasPermi="['channel:requirement:create']"
              @click="requirementFormRef.open('create', undefined, { opportunityId })"
            >
              <Icon icon="ep:plus" class="mr-4px" /> 新增
            </el-button>
          </span>
        </div>
        <el-table v-if="requirements.length" :data="requirements" :stripe="true" size="small">
          <el-table-column label="类型" align="center" prop="kind">
            <template #default="scope">
              <dict-tag :type="DICT_TYPE.CHANNEL_REQUIREMENT_KIND" :value="scope.row.kind" />
            </template>
          </el-table-column>
          <el-table-column label="标题" align="left" prop="title" min-width="200" />
          <el-table-column label="状态" align="center" prop="status">
            <template #default="scope">
              <dict-tag :type="DICT_TYPE.CHANNEL_REQUIREMENT_STATUS" :value="scope.row.status" />
            </template>
          </el-table-column>
          <el-table-column label="负责人" align="left" min-width="100">
            <template #default="scope">{{ userName(scope.row.ownerUserId) }}</template>
          </el-table-column>
          <el-table-column label="操作" align="center" width="140" fixed="right">
            <template #default="scope">
              <template v-if="scope.row.status === 'pending'">
                <el-button
                  link
                  type="primary"
                  v-hasPermi="['channel:requirement:update']"
                  @click="requirementFormRef.open('update', scope.row.id)"
                >
                  编辑
                </el-button>
                <el-button
                  link
                  type="success"
                  v-hasPermi="['channel:requirement:confirm']"
                  @click="requirementStatusRef.open(scope.row, 'confirmed')"
                >
                  记录答复
                </el-button>
              </template>
            </template>
          </el-table-column>
        </el-table>
      </section>

      <section v-if="isGroupTab('solution')" id="opp-section-solution" class="opp-section">
        <div class="opp-section__head">
          <span class="opp-section__title">方案 {{ solutions.length }}</span>
          <span class="opp-section__actions">
            <el-button
              link
              type="primary"
              size="small"
              v-hasPermi="['channel:solution-version:create']"
              @click="solutionFormRef.open('create', undefined, { opportunityId })"
            >
              <Icon icon="ep:document-add" class="mr-4px" /> 新建版本
            </el-button>
          </span>
        </div>
        <el-table v-if="solutions.length" :data="solutions" :stripe="true" size="small">
          <el-table-column label="版本" align="center" prop="versionNo" width="80" />
          <el-table-column label="标题" align="left" prop="title" min-width="200" />
          <el-table-column label="状态" align="center" prop="status">
            <template #default="scope">
              <dict-tag
                :type="DICT_TYPE.CHANNEL_SOLUTION_VERSION_STATUS"
                :value="scope.row.status"
              />
            </template>
          </el-table-column>
          <el-table-column
            label="发送时间"
            align="center"
            prop="sentTime"
            :formatter="dateTimeFormatter"
            min-width="160"
          />
          <el-table-column
            label="确认时间"
            align="center"
            prop="confirmedTime"
            :formatter="dateTimeFormatter"
            min-width="160"
          />
          <el-table-column label="操作" align="center" width="170" fixed="right">
            <template #default="scope">
              <template v-if="scope.row.status === 'draft'">
                <el-button
                  link
                  type="primary"
                  v-hasPermi="['channel:solution-version:update']"
                  @click="solutionFormRef.open('update', scope.row.id)"
                >
                  编辑
                </el-button>
                <el-button
                  link
                  type="primary"
                  v-hasPermi="['channel:solution-version:change-status']"
                  @click="solutionStatusRef.open(scope.row, 'sent')"
                >
                  发送
                </el-button>
              </template>
              <template v-else-if="scope.row.status === 'sent'">
                <el-button
                  link
                  type="success"
                  v-hasPermi="['channel:solution-version:change-status']"
                  @click="solutionStatusRef.open(scope.row, 'confirmed')"
                >
                  客户确认
                </el-button>
                <el-button
                  link
                  type="danger"
                  v-hasPermi="['channel:solution-version:change-status']"
                  @click="solutionStatusRef.open(scope.row, 'rejected')"
                >
                  驳回
                </el-button>
              </template>
              <el-button
                v-else-if="scope.row.status === 'confirmed'"
                link
                type="primary"
                v-hasPermi="['channel:quote-version:create']"
                @click="
                  quoteFormRef.open('create', undefined, {
                    opportunityId,
                    solutionVersionId: scope.row.id
                  })
                "
              >
                据此报价
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </section>

      <section v-if="isGroupTab('quote')" id="opp-section-quote" class="opp-section">
        <div class="opp-section__head">
          <span class="opp-section__title">报价 {{ quotes.length }}</span>
          <span class="opp-section__actions">
            <el-button
              link
              type="primary"
              size="small"
              v-hasPermi="['channel:quote-version:create']"
              @click="quoteFormRef.open('create', undefined, { opportunityId })"
            >
              <Icon icon="ep:price-tag" class="mr-4px" /> 新建版本
            </el-button>
          </span>
        </div>
        <DealReferencePanel
          v-if="opportunity?.id && checkPermi(['channel:debt:query'])"
          :opportunity-id="opportunity.id"
          :channel-party-id="opportunity.primaryChannelPartyId"
          :cost-price="prices.cost"
          :agreed-price="prices.agreed"
          :contract-amount="prices.contract"
        />
        <el-table v-if="quotes.length" :data="quotes" :stripe="true" size="small">
          <el-table-column label="版本" align="center" prop="versionNo" width="80" />
          <el-table-column label="我方成本" align="right" prop="ourCostAmount" min-width="110">
            <template #default="scope">{{ formatAmount(scope.row.ourCostAmount, '') }}</template>
          </el-table-column>
          <el-table-column
            label="结算报价"
            align="right"
            prop="channelSettlementAmount"
            min-width="110"
          >
            <template #default="scope">{{
              formatAmount(scope.row.channelSettlementAmount, '')
            }}</template>
          </el-table-column>
          <el-table-column label="我方毛利" align="right" min-width="110">
            <template #default="scope">{{
              formatAmount(margin(scope.row.channelSettlementAmount, scope.row.ourCostAmount), '')
            }}</template>
          </el-table-column>
          <el-table-column
            label="对外报价"
            align="right"
            prop="channelExternalAmount"
            min-width="110"
          >
            <template #default="scope">{{
              formatAmount(scope.row.channelExternalAmount, '')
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
                  @click="quoteFormRef.open('update', scope.row.id)"
                >
                  编辑
                </el-button>
                <el-button
                  link
                  type="primary"
                  v-hasPermi="['channel:quote-version:change-status']"
                  @click="quoteStatusRef.open(scope.row, 'sent')"
                >
                  发送
                </el-button>
              </template>
              <template v-else-if="scope.row.status === 'sent'">
                <el-button
                  link
                  type="success"
                  v-hasPermi="['channel:quote-version:change-status']"
                  @click="quoteStatusRef.open(scope.row, 'confirmed')"
                >
                  客户确认
                </el-button>
                <el-button
                  link
                  type="danger"
                  v-hasPermi="['channel:quote-version:change-status']"
                  @click="quoteStatusRef.open(scope.row, 'rejected')"
                >
                  驳回
                </el-button>
              </template>
              <el-button
                v-else-if="scope.row.status === 'confirmed'"
                link
                type="primary"
                v-hasPermi="['channel:contract:create']"
                @click="
                  contractFormRef.open('create', undefined, {
                    opportunityId,
                    quoteVersionId: scope.row.id,
                    settlementChannelPartyId: scope.row.channelPartyId ?? undefined
                  })
                "
              >
                据此建合同
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </section>

      <section v-if="isGroupTab('contract')" id="opp-section-contract" class="opp-section">
        <div class="opp-section__head">
          <span class="opp-section__title">合同 {{ contracts.length }}</span>
          <span class="opp-section__actions">
            <el-button
              link
              type="primary"
              size="small"
              v-hasPermi="['channel:contract:create']"
              @click="contractFormRef.open('create', undefined, { opportunityId, kind: 'upstream' })"
            >
              <Icon icon="ep:document" class="mr-4px" /> 登记渠道/客户合同
            </el-button>
            <el-button
              link
              type="primary"
              size="small"
              v-hasPermi="['channel:contract:create']"
              @click="contractFormRef.open('create', undefined, { opportunityId, kind: 'own' })"
            >
              <Icon icon="ep:document-add" class="mr-4px" /> 新建本方合同
            </el-button>
            <el-button
              v-if="currentGroup.key === 'sign'"
              link
              type="primary"
              size="small"
              v-hasPermi="['channel:contract:update']"
              @click="openContractArchive"
            >
              <Icon icon="ep:upload-filled" class="mr-4px" /> 上传盖章合同
            </el-button>
          </span>
        </div>
        <el-table v-if="contracts.length" :data="contracts" :stripe="true" size="small">
          <el-table-column label="名称" align="left" prop="name" min-width="180" />
          <el-table-column label="类型" align="center" prop="kind">
            <template #default="scope">
              <dict-tag :type="DICT_TYPE.CHANNEL_CONTRACT_KIND" :value="scope.row.kind" />
            </template>
          </el-table-column>
          <el-table-column label="状态" align="center" prop="status">
            <template #default="scope">
              <dict-tag :type="DICT_TYPE.CHANNEL_CONTRACT_STATUS" :value="scope.row.status" />
            </template>
          </el-table-column>
          <el-table-column label="基础金额" align="right" prop="amount" min-width="120">
            <template #default="scope">{{ formatWan(scope.row.amount) }}</template>
          </el-table-column>
          <el-table-column label="操作" align="center" width="260" fixed="right">
            <template #default="scope">
              <el-button
                v-if="scope.row.status === 'draft'"
                link
                type="primary"
                v-hasPermi="['channel:contract:update']"
                @click="contractFormRef.open('update', scope.row.id)"
              >
                编辑
              </el-button>
              <el-button
                v-if="scope.row.status === 'draft'"
                link
                type="primary"
                v-hasPermi="['channel:contract:update']"
                @click="contractPartyRef.open(scope.row)"
              >
                签署主体
              </el-button>
              <el-button
                v-if="['draft', 'pending_sign'].includes(scope.row.status)"
                link
                type="primary"
                v-hasPermi="['channel:contract:change-status']"
                @click="contractStatusRef.open(scope.row)"
              >
                {{ contractActionLabel(scope.row.status) }}
              </el-button>
              <el-button
                v-if="scope.row.kind === 'own' && scope.row.status !== 'void'"
                link
                type="primary"
                v-hasPermi="['channel:receivable-plan:create']"
                @click="
                  planFormRef.open('create', undefined, {
                    contractId: scope.row.id,
                    ownerUserId: opportunity?.ownerUserId
                  })
                "
              >
                加应收
              </el-button>
              <!-- 18. 按年合同：已签的也能补标，到期前提醒续签与开票 -->
              <el-button
                v-if="scope.row.kind === 'own' && scope.row.status !== 'void'"
                link
                :type="scope.row.annual ? 'success' : 'info'"
                v-hasPermi="['channel:contract:update']"
                @click="toggleAnnual(scope.row)"
              >
                {{ scope.row.annual ? '按年 ✓' : '设为按年' }}
              </el-button>
              <el-dropdown
                v-if="scope.row.status === 'signed'"
                v-hasPermi="['channel:contract:change-status']"
                trigger="click"
                @command="onContractCommand($event, scope.row)"
              >
                <el-button link type="primary">
                  更多<Icon icon="ep:arrow-down" class="ml-2px" />
                </el-button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item
                      command="terminate"
                      v-hasPermi="['channel:contract:change-status']"
                    >
                      终止
                    </el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
            </template>
          </el-table-column>
        </el-table>
      </section>

      <!-- 交付：里程碑（样稿 ⑨） -->
      <section v-if="isDeliver" id="opp-section-milestone" class="opp-section">
        <div class="opp-section__head">
          <span class="opp-section__title">里程碑</span>
          <span class="opp-section__sub">
            模板：{{ templateName || '默认' }} · {{ milestoneDoneCount }} / {{ acceptances.length }} 完成
          </span>
          <span class="opp-section__actions">
            <el-button
              link
              type="primary"
              size="small"
              v-hasPermi="['channel:acceptance:create']"
              @click="openMilestoneForm()"
            >
              <Icon icon="ep:plus" class="mr-4px" /> 加一个里程碑
            </el-button>
          </span>
        </div>

        <el-alert
          v-if="showScheduleHint"
          type="info"
          :closable="false"
          class="opp-milestone-alert"
          @click="scheduleMilestones"
        >
          <template #title>本方合同已签，按签约日排里程碑日期 →</template>
        </el-alert>

        <!-- 横向时间线 -->
        <div v-if="acceptances.length" class="milestone-line">
          <div
            v-for="milestone in acceptances"
            :key="milestone.id"
            class="milestone-node"
            :class="'is-' + (milestone.status ?? 'not_started')"
          >
            <div class="milestone-node__dot">
              <Icon v-if="milestone.status === 'passed'" icon="ep:check" />
            </div>
            <div class="milestone-node__name">{{ milestone.name }}</div>
            <div
              class="milestone-node__meta"
              :class="{ 'is-danger': milestoneOverdue(milestone) > 0 }"
            >
              <template v-if="milestone.status === 'passed'">
                完成 {{ md(milestone.completedTime) }}
              </template>
              <template v-else>
                计划 {{ md(milestone.plannedDate) }}<template v-if="milestoneOverdue(milestone) > 0"
                  >· 超期 {{ milestoneOverdue(milestone) }} 天</template
                >
              </template>
            </div>
            <div v-if="linkedPlans(milestone.id).length" class="milestone-node__pay">
              <span v-for="plan in linkedPlans(milestone.id)" :key="plan.id">
                付 {{ planPercent(plan) }}%
              </span>
            </div>
          </div>
        </div>

        <!-- 可编辑表格 -->
        <el-table
          v-if="acceptances.length"
          :data="acceptances"
          :stripe="true"
          size="small"
          class="milestone-table"
          :row-class-name="milestoneRowClass"
        >
          <el-table-column label="" width="72" align="center">
            <template #default="scope">
              <el-button
                link
                size="small"
                :disabled="scope.$index === 0"
                @click="moveMilestone(scope.$index, -1)"
              >
                <Icon icon="ep:arrow-up" />
              </el-button>
              <el-button
                link
                size="small"
                :disabled="scope.$index === acceptances.length - 1"
                @click="moveMilestone(scope.$index, 1)"
              >
                <Icon icon="ep:arrow-down" />
              </el-button>
            </template>
          </el-table-column>
          <el-table-column label="里程碑" align="left" min-width="180">
            <template #default="scope">
              <span>{{ scope.row.name }}</span>
              <el-tag
                v-if="scope.row.kind === 'final'"
                size="small"
                type="info"
                effect="plain"
                class="ml-6px"
              >
                最终验收
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="计划完成" align="center" width="110">
            <template #default="scope">{{ md(scope.row.plannedDate) }}</template>
          </el-table-column>
          <el-table-column label="状态" align="left" min-width="150">
            <template #default="scope">
              <span :class="milestoneStatusClass(scope.row)">
                {{ milestoneStatusText(scope.row) }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="挂的收款" align="left" min-width="220">
            <template #default="scope">
              <template v-if="linkedPlans(scope.row.id).length">
                <div
                  v-for="plan in linkedPlans(scope.row.id)"
                  :key="plan.id"
                  class="milestone-pay-row"
                >
                  第 {{ plan.installmentNo }} 期 {{ planPercent(plan) }}% · {{ planTermText(plan) }}
                </div>
              </template>
              <span v-else class="opp-muted">—</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" align="right" width="210" fixed="right">
            <template #default="scope">
              <el-button
                v-if="scope.row.status === 'not_started'"
                link
                type="primary"
                size="small"
                v-hasPermi="['channel:acceptance:create']"
                @click="startMilestone(scope.row)"
              >
                开始
              </el-button>
              <el-button
                v-if="scope.row.status === 'in_progress'"
                link
                type="primary"
                size="small"
                v-hasPermi="['channel:acceptance:confirm']"
                @click="openMilestoneProgress(scope.row, 'complete')"
              >
                完成
              </el-button>
              <el-button
                link
                type="primary"
                size="small"
                v-hasPermi="['channel:acceptance:create']"
                @click="openMilestoneForm(scope.row)"
              >
                改日期
              </el-button>
              <el-dropdown trigger="click" @command="onMilestoneCommand($event, scope.row)">
                <el-button link type="primary" size="small">
                  …<Icon icon="ep:arrow-down" class="ml-2px" />
                </el-button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item
                      v-if="scope.row.status === 'passed'"
                      command="reopen"
                      v-hasPermi="['channel:acceptance:confirm']"
                    >
                      退回
                    </el-dropdown-item>
                    <el-dropdown-item
                      command="delete"
                      v-hasPermi="['channel:acceptance:create']"
                    >
                      删除
                    </el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
            </template>
          </el-table-column>
        </el-table>
        <div v-else class="opp-muted">还没有里程碑，点右上「加一个里程碑」开始排。</div>
      </section>

      <!-- 交付：收款节点 -->
      <section v-if="isDeliver" id="opp-section-collect-nodes" class="opp-section">
        <div class="opp-section__head">
          <span class="opp-section__title">收款节点</span>
          <span class="opp-section__sub">来自本方合同的付款条件</span>
          <span class="opp-section__actions">
            <el-button link type="primary" size="small" @click="jumpTo('receivable')">
              到「收」里看开票和到账 ›
            </el-button>
          </span>
        </div>
        <div v-if="projectReceivablePlans.length" class="collect-nodes">
          <div v-for="plan in projectReceivablePlans" :key="plan.id" class="collect-node">
            <span class="collect-node__no">第 {{ plan.installmentNo }} 期</span>
            <span class="collect-node__trigger">{{ planTriggerText(plan) }}</span>
            <span class="collect-node__amount">{{ formatWan(plan.amount) }}</span>
            <span
              class="collect-node__status"
              :class="{ 'is-done': planReceived(plan.id) >= Number(plan.amount ?? 0) }"
            >
              {{ planStatusText(plan) }}
            </span>
          </div>
        </div>
        <div v-else class="opp-muted">本方合同还没有排收款节点。</div>
      </section>

      <section v-if="isGroupTab('change')" id="opp-section-change" class="opp-section">
        <div class="opp-section__head">
          <span class="opp-section__title">变更 {{ changes.length }}</span>
        </div>
        <el-table v-if="changes.length" :data="changes" :stripe="true" size="small">
          <el-table-column label="标题" align="left" prop="title" min-width="180" />
          <el-table-column label="状态" align="center" prop="status">
            <template #default="scope">
              <dict-tag :type="DICT_TYPE.CHANNEL_CHANGE_STATUS" :value="scope.row.status" />
            </template>
          </el-table-column>
          <el-table-column label="工期增减" align="right" prop="scheduleDeltaDays" />
          <el-table-column
            label="提出时间"
            align="center"
            prop="requestedTime"
            :formatter="dateTimeFormatter"
            min-width="160"
          />
        </el-table>
      </section>

      <section
        v-if="isGroupTab('acceptance') && !isDeliver"
        id="opp-section-acceptance"
        class="opp-section"
      >
        <div class="opp-section__head">
          <span class="opp-section__title">验收 {{ acceptances.length }}</span>
        </div>
        <el-table v-if="acceptances.length" :data="acceptances" :stripe="true" size="small">
          <el-table-column label="名称" align="left" prop="name" min-width="180" />
          <el-table-column label="类型" align="center" prop="kind">
            <template #default="scope">
              <dict-tag :type="DICT_TYPE.CHANNEL_ACCEPTANCE_KIND" :value="scope.row.kind" />
            </template>
          </el-table-column>
          <el-table-column label="状态" align="center" prop="status">
            <template #default="scope">
              <dict-tag :type="DICT_TYPE.CHANNEL_ACCEPTANCE_STATUS" :value="scope.row.status" />
            </template>
          </el-table-column>
          <el-table-column
            label="实际验收时间"
            align="center"
            prop="completedTime"
            :formatter="dateTimeFormatter"
            min-width="160"
          />
        </el-table>
      </section>

      <section v-if="isGroupTab('project')" id="opp-section-project" class="opp-section">
        <div class="opp-section__head">
          <span class="opp-section__title">交付项目 {{ projects.length }}</span>
        </div>
        <el-table v-if="projects.length" :data="projects" :stripe="true" size="small">
          <el-table-column label="项目编码" align="left" prop="code" min-width="150" />
          <el-table-column label="项目名称" align="left" prop="name" min-width="180" />
          <el-table-column label="状态" align="center" prop="status">
            <template #default="scope">
              <dict-tag :type="DICT_TYPE.CHANNEL_PROJECT_STATUS" :value="scope.row.status" />
            </template>
          </el-table-column>
          <el-table-column
            label="计划开始"
            align="center"
            prop="plannedStartDate"
            :formatter="dateFormatter2"
            width="120"
          />
          <el-table-column
            label="计划结束"
            align="center"
            prop="plannedEndDate"
            :formatter="dateFormatter2"
            width="120"
          />
          <el-table-column
            label="实际开始"
            align="center"
            prop="actualStartDate"
            :formatter="dateFormatter2"
            width="120"
          />
          <el-table-column
            label="实际结束"
            align="center"
            prop="actualEndDate"
            :formatter="dateFormatter2"
            width="120"
          />
        </el-table>
      </section>

      <section v-if="isGroupTab('receivable')" id="opp-section-receivable" class="opp-section">
        <div class="opp-section__head">
          <span class="opp-section__title">应收计划 {{ receivablePlans.length }}</span>
        </div>
        <el-table v-if="receivablePlans.length" :data="receivablePlans" :stripe="true" size="small">
          <el-table-column label="期次" align="center" prop="installmentNo" width="80" />
          <el-table-column label="名称" align="left" prop="name" min-width="180" />
          <el-table-column label="合同" align="left" min-width="160">
            <template #default="scope">{{ contractName(scope.row.contractId) }}</template>
          </el-table-column>
          <el-table-column label="金额" align="right" prop="amount">
            <template #default="scope">{{ formatAmount(scope.row.amount) }}</template>
          </el-table-column>
          <el-table-column label="状态" align="center" prop="status">
            <template #default="scope">
              <dict-tag
                :type="DICT_TYPE.CHANNEL_RECEIVABLE_PLAN_STATUS"
                :value="scope.row.status"
              />
            </template>
          </el-table-column>
          <el-table-column label="到期日" align="center" min-width="120">
            <template #default="scope">
              <el-button
                v-if="!scope.row.dueDate"
                link
                type="warning"
                size="small"
                @click="planFormRef.open('update', scope.row.id)"
              >
                补到期日
              </el-button>
              <span v-else>{{ scope.row.dueDate }}</span>
            </template>
          </el-table-column>
          <el-table-column label="已开票" align="right" min-width="110">
            <template #default="scope">{{ formatAmount(planInvoiced(scope.row.id), '') }}</template>
          </el-table-column>
          <el-table-column label="操作" align="center" width="90" fixed="right">
            <template #default="scope">
              <el-button
                v-if="
                  scope.row.status === 'active' &&
                  planInvoiced(scope.row.id) < Number(scope.row.amount)
                "
                link
                type="primary"
                v-hasPermi="['channel:invoice:create']"
                @click="
                  invoiceFormRef.open('create', undefined, { receivablePlanId: scope.row.id })
                "
              >
                开票
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </section>

      <section v-if="isGroupTab('invoice')" id="opp-section-invoice" class="opp-section">
        <div class="opp-section__head">
          <span class="opp-section__title">开票 {{ invoices.length }}</span>
          <span class="opp-section__actions">
            <el-button
              link
              type="primary"
              size="small"
              v-hasPermi="['channel:invoice:create']"
              @click="openInvoiceUpload"
            >
              <Icon icon="ep:upload-filled" class="mr-4px" /> 上传发票照片
            </el-button>
          </span>
        </div>
        <el-table v-if="invoices.length" :data="invoices" :stripe="true" size="small">
          <el-table-column label="应收期次" min-width="150">
            <template #default="scope">{{
              receivablePlanName(scope.row.receivablePlanId)
            }}</template>
          </el-table-column>
          <el-table-column label="发票号码" min-width="130">
            <template #default="scope">{{ scope.row.invoiceNo || '-' }}</template>
          </el-table-column>
          <el-table-column label="金额" align="right" min-width="110">
            <template #default="scope">{{ formatAmount(scope.row.amount, '') }}</template>
          </el-table-column>
          <el-table-column label="开票日期" width="110">
            <template #default="scope">{{ scope.row.issuedDate || '-' }}</template>
          </el-table-column>
          <el-table-column label="状态" align="center" width="100">
            <template #default="scope">
              <dict-tag :type="DICT_TYPE.CHANNEL_INVOICE_STATUS" :value="scope.row.status" />
            </template>
          </el-table-column>
          <el-table-column label="操作" align="center" width="120" fixed="right">
            <template #default="scope">
              <el-button
                v-if="scope.row.status === 'draft'"
                link
                type="success"
                v-hasPermi="['channel:invoice:issue']"
                @click="invoiceIssueRef.open(scope.row)"
              >
                登记已开票
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </section>

      <section v-if="isGroupTab('receipt')" id="opp-section-receipt" class="opp-section">
        <div class="opp-section__head">
          <span class="opp-section__title">到账/核销 {{ receipts.length }}</span>
          <span class="opp-section__actions">
            <el-button
              link
              type="primary"
              size="small"
              v-hasPermi="['channel:receipt:create']"
              @click="receiptFormRef.open('create', undefined, { opportunityId })"
            >
              <Icon icon="ep:wallet" class="mr-4px" /> 登记到账
            </el-button>
          </span>
        </div>
        <el-table v-if="receipts.length" :data="receipts" :stripe="true" size="small">
          <el-table-column label="编码" align="center" prop="code" min-width="140" />
          <el-table-column label="付款主体" align="left" min-width="140">
            <template #default="scope">{{ partyName(scope.row.payerPartyId) }}</template>
          </el-table-column>
          <el-table-column label="金额" align="right" prop="amount">
            <template #default="scope">{{ formatAmount(scope.row.amount) }}</template>
          </el-table-column>
          <el-table-column
            label="到账时间"
            align="center"
            prop="receivedTime"
            :formatter="dateTimeFormatter"
            min-width="160"
          />
          <el-table-column label="状态" align="center" prop="status">
            <template #default="scope">
              <dict-tag :type="DICT_TYPE.CHANNEL_RECEIPT_STATUS" :value="scope.row.status" />
            </template>
          </el-table-column>
          <el-table-column label="未核销" align="right" min-width="110">
            <template #default="scope">{{ formatAmount(unallocated(scope.row), '') }}</template>
          </el-table-column>
          <el-table-column label="操作" align="center" width="150" fixed="right">
            <template #default="scope">
              <el-button
                v-if="scope.row.status === 'draft'"
                link
                type="success"
                v-hasPermi="['channel:receipt:confirm']"
                @click="handleConfirmReceipt(scope.row)"
              >
                确认到账
              </el-button>
              <el-button
                v-if="scope.row.status === 'confirmed' && unallocated(scope.row) > 0"
                link
                type="primary"
                v-hasPermi="['channel:receipt-allocation:allocate']"
                @click="
                  allocateRef.open({ receiptId: scope.row.id, amount: unallocated(scope.row) })
                "
              >
                核销
              </el-button>
            </template>
          </el-table-column>
        </el-table>

        <template v-if="allocations.length">
          <el-divider content-position="left">核销记录</el-divider>
          <el-table :data="allocations" :stripe="true" size="small">
          <el-table-column label="到账编码" align="center" min-width="140">
            <template #default="scope">{{ receiptCode(scope.row.receiptId) }}</template>
          </el-table-column>
          <el-table-column label="应收计划" align="left" min-width="160">
            <template #default="scope">{{
              receivablePlanName(scope.row.receivablePlanId)
            }}</template>
          </el-table-column>
          <el-table-column label="核销金额" align="right" prop="amount">
            <template #default="scope">{{ formatAmount(scope.row.amount) }}</template>
          </el-table-column>
          <el-table-column label="状态" align="center" prop="status">
            <template #default="scope">
              <dict-tag
                :type="DICT_TYPE.CHANNEL_RECEIPT_ALLOCATION_STATUS"
                :value="scope.row.status"
              />
            </template>
          </el-table-column>
          <el-table-column
            label="核销时间"
            align="center"
            prop="allocatedTime"
            :formatter="dateTimeFormatter"
            min-width="160"
          />
          </el-table>
        </template>
        <PayablePanel
          v-if="opportunity?.id && checkPermi(['channel:payable:query'])"
          :opportunity-id="opportunity.id"
        />
      </section>

      <section v-if="isGroupTab('dev')" id="opp-section-dev" class="opp-section">
        <div class="opp-section__head">
          <span class="opp-section__title">研发 {{ devRepos.length }}</span>
          <span class="opp-section__actions">
            <el-button link type="primary" size="small" @click="openAttachRepos">挂仓库</el-button>
          </span>
        </div>
        <template v-if="devRepos.length">
          <div class="dev-tab__summary">
            <span>{{ devRepos.length }} 个仓库</span>
            <span>本周提交 <b>{{ devSummary.weekCommits ?? 0 }}</b> 次</span>
            <span>打开的合并请求 <b>{{ devSummary.openChangeRequests ?? 0 }}</b></span>
            <span>待处理问题 <b>{{ devSummary.openIssues ?? 0 }}</b><template v-if="devSummary.blockerIssues">（严重 {{ devSummary.blockerIssues }}）</template></span>
          </div>

          <div v-for="group in devRepoGroups" :key="group.role" class="dev-group">
          <div class="dev-group__title">
            {{ group.role }}
            <el-tag size="small" type="info">{{ group.items.length }}</el-tag>
          </div>
          <div v-for="repo in group.items" :key="repo.id" class="dev-repo">
            <div class="dev-repo__head">
              <el-link type="primary" @click="openRepoDetail(repo)">{{ repo.name }}</el-link>
              <el-tag v-if="repo.role" size="small">{{ repo.role }}</el-tag>
              <el-tag size="small" :type="matchStatusTag(repo.matchStatus)">{{ matchStatusLabel(repo.matchStatus) }}</el-tag>
              <span class="text-[var(--el-text-color-secondary)]">{{ repo.oneLine || repo.pathWithNamespace }}</span>
              <span class="dev-tab__spacer"></span>
              <el-button size="small" link type="primary" @click="openRepoDetail(repo)">详情</el-button>
            </div>
            <div class="text-[var(--el-text-color-secondary)]">
              最近活动 {{ relativeTime(repo.lastActivityAt) }}
              <template v-if="repo.lastCommitter"> · {{ repo.lastCommitter }}</template>
            </div>
          </div>
        </div>

        <div v-if="devRecentCommits.length" class="dev-tab__block">
          <div class="dev-tab__block-title">最近提交</div>
          <div v-for="commit in devRecentCommits" :key="commit.sha" class="dev-tab__commit">
            <el-tag size="small" type="info">{{ commit.repositoryName }}</el-tag>
            <span class="dev-repo__sha">{{ (commit.sha || '').slice(0, 8) }}</span>
            {{ commit.message }}
            <span class="text-[var(--el-text-color-secondary)]">{{ commit.author_name }} · {{ relativeTime(commit.committed_at) }}</span>
          </div>
        </div>

        <div v-if="scopeSummary" class="dev-tab__block">
          <div class="dev-tab__block-title">交付对照（对照合同范围）</div>
          <div>
            已实现 <b>{{ scopeSummary.implemented ?? 0 }}</b> / 部分 <b>{{ scopeSummary.partial ?? 0 }}</b> /
            没看到 <b>{{ scopeSummary.missing ?? 0 }}</b> / 超范围 <b>{{ scopeSummary.extra ?? 0 }}</b>
            <el-link type="primary" class="ml-8px" @click="scopeVisible = true">逐条看</el-link>
          </div>
        </div>

        <div v-if="recentActions.length" class="dev-tab__block">
          <div class="dev-tab__block-title">最近动作</div>
          <div v-for="item in recentActions" :key="item.id" class="dev-tab__action">
            <el-tag size="small" :type="item.category === 'operation' ? 'warning' : 'info'">{{ actionLabel(item.action || item.type) }}</el-tag>
            <span>{{ item.summary || item.error || '—' }}</span>
            <span class="dev-tab__muted">{{ relativeTime(item.startedTime) }}</span>
          </div>
        </div>

        <div v-if="devIssues.length" class="dev-tab__block">
          <div class="dev-tab__block-title">待处理问题</div>
          <div v-for="issue in devIssues" :key="issue.id" class="dev-tab__issue">
            <el-tag size="small" :type="severityTag(issue.severity)">{{ severityLabel(issue.severity) }}</el-tag>
            <el-tag size="small" type="info">{{ issue.repositoryName }}</el-tag>
            <span>{{ issue.title }}</span>
            <el-link type="primary" @click="openRepoDetail({ id: issue.repository_id, name: issue.repositoryName })">{{
              issue.file_path
            }}<template v-if="issue.line_start">:{{ issue.line_start }}</template></el-link>
          </div>
        </div>
        </template>

        <el-dialog v-model="attachReposVisible" title="挂仓库到这个商机" width="640px" append-to-body>
          <div v-if="suggestedRepos.length" class="mb-12px">
            <div class="dev-tab__block-title">可能属于这个商机的仓库</div>
            <div v-for="item in suggestedRepos" :key="item.repositoryId" class="dev-attach__suggest">
              <span>{{ item.repositoryName }}</span>
              <el-tag v-if="item.role" size="small">{{ item.role }}</el-tag>
              <span class="text-[var(--el-text-color-secondary)]">
                把握度 {{ item.confidence != null ? (Number(item.confidence) * 100).toFixed(0) + '%' : '规则' }}
              </span>
              <el-button size="small" type="primary" @click="attachSuggested(item)">一键挂</el-button>
            </div>
          </div>
          <el-input v-model="attachReposKeyword" placeholder="搜未挂项目的仓库" @keyup.enter="searchUnattachedRepos">
            <template #append><el-button @click="searchUnattachedRepos">搜索</el-button></template>
          </el-input>
          <el-table
            ref="unattachedTableRef"
            :data="unattachedRepos"
            size="small"
            max-height="320"
            row-key="id"
            class="mt-8px"
            @selection-change="onUnattachedSelect"
          >
            <el-table-column type="selection" width="44" />
            <el-table-column label="仓库" min-width="200">
              <template #default="{ row }">
                <span>{{ row.name }}</span>
                <el-tag v-if="row.role" size="small" class="ml-5px">{{ row.role }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="AI 一句话" min-width="200" prop="oneLine" show-overflow-tooltip />
            <el-table-column label="同组" width="70" align="center">
              <template #default="{ row }">
                <span v-if="row.groupSize > 1">{{ row.groupSize }}</span>
              </template>
            </el-table-column>
          </el-table>
          <template #footer>
            <el-button @click="attachReposVisible = false">取消</el-button>
            <el-button type="primary" :disabled="!attachReposSelected.length" @click="doAttachRepos"
              >挂上（{{ attachReposSelected.length }}）</el-button
            >
          </template>
        </el-dialog>

        <DevRepositoryDrawer ref="repoDrawerRef" @changed="loadDev" @open-opportunity="onRepoOpenOpportunity" />

        <el-dialog v-model="scopeVisible" title="对照合同范围" width="760px" append-to-body>
          <el-table :data="scopeItems" size="small" max-height="420">
            <el-table-column label="清单项" min-width="200">
              <template #default="{ row }">
                <span v-if="row.module_name" class="dev-tab__muted">[{{ row.module_name }}] </span>{{ row.item_name }}
              </template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="scopeStatusTag(row.status)">{{ scopeStatusLabel(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="依据 / 说明" min-width="260">
              <template #default="{ row }">{{ row.evidence || row.note || '—' }}</template>
            </el-table-column>
          </el-table>
          <el-empty v-if="!scopeItems.length" description="还没有对照结果（需要有方案功能清单 + 深度分析）" :image-size="60" />
        </el-dialog>
      </section>

      <section v-if="isGroupTab('timeline')" id="opp-section-timeline" class="opp-section">
        <div class="opp-section__head">
          <span class="opp-section__title">时间线 {{ events.length }}</span>
        </div>
        <div v-if="events.length" class="channel-timeline">
          <template v-for="group in eventGroups" :key="group.date">
            <div class="tl-date">{{ group.label }}</div>
            <div v-for="event in group.items" :key="event.id" class="tl-row">
              <div class="tl-time">{{ timeOf(event.occurredTime) }}</div>
              <div class="tl-axis">
                <span class="tl-node" :class="`is-${actionMeta(event).color}`">
                  <Icon :icon="actionMeta(event).icon" />
                </span>
              </div>
              <div class="tl-card">
                <div class="tl-head">
                  <el-tag :type="actionMeta(event).tagType" size="small" effect="light">
                    {{ actionMeta(event).label }}
                  </el-tag>
                  <span class="tl-summary">{{ event.summary }}</span>
                  <span v-if="(event as any).count > 1" class="tl-count">
                    ×{{ (event as any).count }}
                  </span>
                </div>
                <div v-if="statePairs(event).length" class="tl-states">
                  <span v-for="pair in statePairs(event)" :key="pair.label" class="tl-state">
                    <span class="tl-state-label">{{ pair.label }}</span>
                    <span class="tl-from">{{ pair.from }}</span>
                    <Icon icon="ep:right" class="tl-arrow" />
                    <span class="tl-to">{{ pair.to }}</span>
                  </span>
                </div>
                <div class="tl-meta">
                  <Icon icon="ep:user" class="mr-3px" />{{ userName(event.actorUserId) || '系统' }}
                  <span v-if="targetLabel(event.targetType)" class="tl-target">
                    {{ targetLabel(event.targetType) }}
                  </span>
                </div>
              </div>
            </div>
          </template>
        </div>
      </section>

      <section v-if="isGroupTab('assistant')" id="opp-section-assistant" class="opp-section">
        <div class="opp-section__head">
          <span class="opp-section__title">AI 助手</span>
        </div>
        <div>
          <el-divider content-position="left">跟进建议</el-divider>
          <el-button
            type="primary"
            :loading="aiLoading"
            v-hasPermi="['channel:assistant:query']"
            @click="loadAdvice"
          >
            <Icon icon="ep:magic-stick" class="mr-5px" /> 生成跟进建议
          </el-button>
          <el-alert
            v-if="advice && advice.source === 'rules'"
            type="warning"
            :closable="false"
            show-icon
            class="mt-12px"
            :title="`这段是按规则生成的，AI 没调通（${advice.fallbackReason || '原因未知'}）`"
          />
          <div v-if="advice" class="mt-12px">
            <el-alert
              :closable="false"
              type="success"
              :title="`已生成（AI 运行编号 ${advice.runId}，可追溯）`"
              class="mb-10px"
            />
            <ul class="ai-highlights">
              <li v-for="(item, index) in advice.highlights" :key="index">{{ item }}</li>
            </ul>
          </div>

          <el-divider content-position="left">沟通纪要 → 需求草稿</el-divider>
          <el-input
            v-model="minutesText"
            type="textarea"
            :rows="4"
            placeholder="粘贴会议/沟通记录，自动提取需求、待确认问题与下一步动作"
          />
          <el-button
            type="primary"
            class="mt-8px"
            :loading="minutesLoading"
            v-hasPermi="['channel:assistant:query']"
            @click="extractMinutes"
          >
            提取
          </el-button>
          <div v-if="minutes" class="mt-12px">
            <div class="ai-sub">需求 / 待确认（勾选后采纳）</div>
            <el-checkbox-group v-model="adoptKeys">
              <div v-for="(n, i) in minutes.needs" :key="'n' + i">
                <el-checkbox :label="'need-' + i">{{ n.title }}</el-checkbox>
              </div>
              <div v-for="(q, i) in minutes.questions" :key="'q' + i">
                <el-checkbox :label="'q-' + i">[待确认] {{ q.title }}</el-checkbox>
              </div>
            </el-checkbox-group>
            <template v-if="minutes.nextActions.length">
              <div class="ai-sub mt-8px">下一步动作</div>
              <ul class="ai-highlights">
                <li v-for="(a, i) in minutes.nextActions" :key="i">{{ a }}</li>
              </ul>
            </template>
            <el-button
              type="success"
              class="mt-8px"
              :loading="adoptLoading"
              v-hasPermi="['channel:requirement:create']"
              @click="adoptMinutes"
            >
              采纳选中项为需求草稿
            </el-button>
          </div>

          <el-divider content-position="left">方案助手 → 方案草稿</el-divider>
          <el-button
            type="primary"
            :loading="solutionLoading"
            v-hasPermi="['channel:assistant:query']"
            @click="genSolution"
          >
            <Icon icon="ep:magic-stick" class="mr-5px" /> 生成方案草稿
          </el-button>
          <div v-if="solution" class="mt-12px">
            <div class="ai-sub">方案标题：{{ solution.title }}</div>
            <ul class="ai-highlights">
              <li v-for="(it, i) in solution.items" :key="i"
                >{{ it.moduleName }} · {{ it.name }}</li
              >
            </ul>
            <el-button
              type="success"
              class="mt-8px"
              :loading="adoptSolLoading"
              v-hasPermi="['channel:solution-version:create']"
              @click="adoptSolutionDraft"
            >
              采纳为方案草稿
            </el-button>
          </div>

          <div class="text-12px text-[var(--el-text-color-secondary)] mt-14px">
            说明：AI 只读分析；需求/方案草稿需人工确认后才落库，操作全程留痕（ai_run /
            ai_tool_call）。
          </div>
        </div>
      </section>
    </div>
    <EvidenceDialog ref="evidenceRef" :show-price="true" @success="handleOpen" />
    <ShareLinkDialog ref="shareRef" />
    <ClueAdoptDialog ref="clueAdoptRef" @success="onClueAdopted" />
    <InvoiceUploadDrawer ref="invoiceUploadRef" @success="reload" />
    <ContractArchiveDrawer ref="contractArchiveRef" @success="reload" />
  </component>

  <!-- 工作台操作：在详情内直接新增与推进，完成后刷新详情 -->
  <FollowUpForm ref="followUpFormRef" @success="reload" />
  <RequirementForm ref="requirementFormRef" @success="reload" />
  <SolutionForm ref="solutionFormRef" @success="reload" />
  <QuoteForm ref="quoteFormRef" @success="reload" />
  <ContractForm ref="contractFormRef" @success="reload" />
  <ContractStatusDialog ref="contractStatusRef" @success="reload" />
  <ContractLinkPartyDialog ref="contractPartyRef" @success="reload" />
  <ReceivablePlanForm ref="planFormRef" @success="reload" />
  <ReceiptForm ref="receiptFormRef" @success="reload" />
  <ReceiptAllocationAllocateDialog ref="allocateRef" @success="reload" />
  <InvoiceForm ref="invoiceFormRef" @success="reload" />
  <InvoiceIssueDialog ref="invoiceIssueRef" @success="reload" />
  <MilestoneFormDrawer ref="milestoneFormRef" @success="reloadMilestones" />
  <MilestoneProgressDrawer ref="milestoneProgressRef" @success="reloadMilestones" />
  <ChannelStatusDialog
    ref="requirementStatusRef"
    title="记录需求/问题答复"
    :dict-type="DICT_TYPE.CHANNEL_REQUIREMENT_STATUS"
    :transitions="{ pending: ['confirmed', 'rejected'] }"
    :require-evidence-for="['confirmed', 'rejected']"
    :api="RequirementApi.confirmRequirement"
    @success="reload"
  />
  <ChannelStatusDialog
    ref="solutionStatusRef"
    title="方案版本发送/确认"
    :dict-type="DICT_TYPE.CHANNEL_SOLUTION_VERSION_STATUS"
    :transitions="{ draft: ['sent'], sent: ['confirmed', 'rejected'] }"
    :require-evidence-for="['confirmed', 'rejected']"
    :api="SolutionVersionApi.changeSolutionStatus"
    @success="reload"
  />
  <ChannelStatusDialog
    ref="quoteStatusRef"
    title="报价版本发送/确认"
    :dict-type="DICT_TYPE.CHANNEL_QUOTE_VERSION_STATUS"
    :transitions="{ draft: ['sent'], sent: ['confirmed', 'rejected'] }"
    :require-evidence-for="['confirmed', 'rejected']"
    :api="QuoteVersionApi.changeQuoteStatus"
    @success="reload"
  />

  <!-- 补欠款起算日：项目有欠款但没登记起算日时，账龄 / 诉讼时效算不了，从这里补 -->
  <Drawer
    v-model="debtSinceVisible"
    :title="`补欠款起算日 · ${opportunity?.name ?? ''}`"
    width="420"
  >
    <el-form label-position="top">
      <el-form-item label="欠款起算日">
        <el-date-picker
          v-model="debtSinceValue"
          type="date"
          value-format="YYYY-MM-DD"
          placeholder="选本方合同签订日，无合同取赢单日"
          class="!w-full"
        />
      </el-form-item>
      <div class="text-12px text-[var(--el-text-color-secondary)]">
        用于算欠款账龄和诉讼时效，按本方合同签订日填写；没有本方合同就填赢单日。
      </div>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="debtSinceSaving" @click="saveDebtSince">保存</el-button>
      <el-button @click="debtSinceVisible = false">取消</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { ElDrawer } from 'element-plus'
import { useWindowSize } from '@vueuse/core'
import { DICT_TYPE } from '@/utils/dict'
import {
  formatAmount,
  formatDateTime,
  formatWan,
  dateTimeFormatter,
  dateFormatter2
} from '../components/useChannelFormat'
import { OpportunityApi, Opportunity, OpportunityAmountSummary } from '@/api/channel/opportunity'
import {
  actionMeta,
  targetLabel,
  statePairs as eventStatePairs
} from '../components/useChannelEvent'
import { DevRepositoryApi } from '@/api/channel/devrepository'
import DevRepositoryDrawer from '../devrepository/DevRepositoryDrawer.vue'
import { actionLabel, matchStatusLabel, matchStatusTag, relativeTime, severityLabel, severityTag } from '../dev/devLabels'
import { DevRunLogApi } from '@/api/channel/devrunlog'
import EvidenceDialog from '../debt/EvidenceDialog.vue'
import InvoiceUploadDrawer from '../components/InvoiceUploadDrawer.vue'
import ContractArchiveDrawer from '../components/ContractArchiveDrawer.vue'
import { checkPermi } from '@/utils/permission'
import ShareLinkDialog from '../sharelink/ShareLinkDialog.vue'
import DealReferencePanel from './DealReferencePanel.vue'
import PayablePanel from './PayablePanel.vue'
import { DebtApi, CollectionFee, settlementLabel } from '@/api/channel/debt'
import { OpportunityPartyApi, OpportunityParty } from '@/api/channel/opportunityparty'
import { OpportunityMemberApi, OpportunityMember } from '@/api/channel/opportunitymember'
import { FollowUpApi, FollowUp } from '@/api/channel/followup'
import { RequirementApi, Requirement } from '@/api/channel/requirement'
import { SolutionVersionApi, SolutionVersion } from '@/api/channel/solutionversion'
import { QuoteVersionApi, QuoteVersion } from '@/api/channel/quoteversion'
import { ElMessageBox } from 'element-plus'
import { ContractApi, Contract } from '@/api/channel/contract'
import { ProjectApi, Project } from '@/api/channel/project'
import { ChangeApi, Change } from '@/api/channel/change'
import { AcceptanceApi, Acceptance } from '@/api/channel/acceptance'
import { MilestoneTemplateApi } from '@/api/channel/milestonetemplate'
import { ReceivablePlanApi, ReceivablePlan } from '@/api/channel/receivableplan'
import { ReceiptApi, Receipt } from '@/api/channel/receipt'
import { ReceiptAllocationApi, ReceiptAllocation } from '@/api/channel/receiptallocation'
import { EventApi, Event } from '@/api/channel/event'
import {
  AssistantApi,
  AssistantResult,
  MeetingMinutesResult,
  SolutionDraftResult
} from '@/api/channel/assistant'
import { useChannelNames } from '../components/useChannelNames'
import { useAgentContext, CHANNEL_DATA_CHANGED } from '../components/agent/useAgentContext'
import { ClueApi, CLUE_LABEL, type ImportClue } from '@/api/channel/import'
import ClueAdoptDialog from '../components/ClueAdoptDialog.vue'
import FollowUpForm from '../followup/FollowUpForm.vue'
import RequirementForm from '../requirement/RequirementForm.vue'
import SolutionForm from '../solutionversion/SolutionForm.vue'
import QuoteForm from '../quoteversion/QuoteForm.vue'
import ContractForm from '../contract/ContractForm.vue'
import ContractStatusDialog from '../contract/ContractStatusDialog.vue'
import ContractLinkPartyDialog from '../contract/ContractLinkPartyDialog.vue'
import ReceivablePlanForm from '../receivableplan/ReceivablePlanForm.vue'
import ReceiptForm from '../receipt/ReceiptForm.vue'
import ReceiptAllocationAllocateDialog from '../receiptallocation/ReceiptAllocationAllocateDialog.vue'
import ChannelStatusDialog from '../components/ChannelStatusDialog.vue'
import { InvoiceApi, Invoice } from '@/api/channel/invoice'
import InvoiceForm from '../invoice/InvoiceForm.vue'
import InvoiceIssueDialog from '../invoice/InvoiceIssueDialog.vue'
import MilestoneFormDrawer from '../components/MilestoneFormDrawer.vue'
import MilestoneProgressDrawer from '../components/MilestoneProgressDrawer.vue'

defineOptions({ name: 'ChannelOpportunityDetailDrawer' })

const drawerVisible = ref(false)
/** 小屏（如平板竖屏、手机）全屏展示，大屏占 70% */
const { width: windowWidth } = useWindowSize()
const drawerSize = computed(() => (windowWidth.value < 900 ? '100%' : '70%'))
const loading = ref(false)
const activeTab = ref('overview')
const opportunity = ref<Opportunity>()
const clues = ref<ImportClue[]>([])
const clueExpanded = ref(false)
const clueAdoptRef = ref()
const pendingClueCount = computed(
  () => clues.value.filter((item) => item.status === 'pending').length
)
const visibleClues = computed(() =>
  clueExpanded.value ? clues.value : clues.value.filter((item) => item.status === 'pending')
)
const loadClues = async (opportunityId?: number) => {
  if (!opportunityId) {
    clues.value = []
    return
  }
  try {
    clues.value = (await ClueApi.list({ opportunityId })) ?? []
  } catch {
    clues.value = []
  }
}
const ignoreClue = async (clue: ImportClue) => {
  await ClueApi.ignore(clue.id)
  clue.status = 'ignored'
}
const reopenClue = async (clue: ImportClue) => {
  await ClueApi.reopen(clue.id)
  clue.status = 'pending'
}
const onClueAdopted = (clue: ImportClue) => {
  const target = clues.value.find((item) => item.id === clue.id)
  if (target) {
    target.status = 'adopted'
    target.result = clue.result
  }
  emit('changed')
}
const parties = ref<OpportunityParty[]>([])
const members = ref<OpportunityMember[]>([])
const followups = ref<FollowUp[]>([])
const requirements = ref<Requirement[]>([])
const solutions = ref<SolutionVersion[]>([])
const quotes = ref<QuoteVersion[]>([])
const contracts = ref<Contract[]>([])
const changes = ref<Change[]>([])
const acceptances = ref<Acceptance[]>([])
const projects = ref<Project[]>([])
const receivablePlans = ref<ReceivablePlan[]>([])
const receipts = ref<Receipt[]>([])
const allocations = ref<ReceiptAllocation[]>([])
const events = ref<Event[]>([])
const invoices = ref<Invoice[]>([])

/** 13 个页签按业务链路收成 5 组：概览 / 谈 / 签 / 收 / 记录 */
const GROUPS = [
  { key: 'overview', label: '概览', tabs: ['overview'] },
  { key: 'talk', label: '谈', tabs: ['followup', 'requirement', 'solution', 'quote'] },
  { key: 'sign', label: '签', tabs: ['contract', 'change', 'acceptance'] },
  // 交付：项目主体 / 变更 / 验收 放在一起（样稿 03-项目详情 的「交付」一节）
  { key: 'deliver', label: '交付', tabs: ['project', 'change', 'acceptance'] },
  { key: 'collect', label: '收', tabs: ['receivable', 'invoice', 'receipt'] },
  // 研发页签原来没挂到任何分组里，等于点不到；按样稿（03-商机详情）补到「记录」组
  { key: 'record', label: '记录', tabs: ['timeline', 'dev', 'assistant'] }
]
/** 每组上次看的子页签，切回来时还在原处 */
const lastSub = reactive<Record<string, string>>({})
const currentGroup = computed(
  () => GROUPS.find((g) => g.tabs.includes(activeTab.value)) ?? GROUPS[0]
)
/** 当前分组是否包含某个小节：分组内的小节一页往下排，靠它决定哪些小节渲染 */
const isGroupTab = (tab: string) => currentGroup.value.tabs.includes(tab)
/** 交付分组：里程碑与收款节点只在这一组里展示 */
const isDeliver = computed(() => currentGroup.value.key === 'deliver')
const activeGroup = computed({
  get: () => currentGroup.value.key,
  set: (key: string) => {
    const group = GROUPS.find((g) => g.key === key) ?? GROUPS[0]
    activeTab.value = lastSub[key] ?? group.tabs[0]
  }
})
/** 点到业务链路的某一步：切到对应分组，并把该小节滚进视野 */
const jumpTo = (tab: string) => {
  activeTab.value = tab
  nextTick(() => {
    document.getElementById(`opp-section-${tab}`)?.scrollIntoView({ block: 'start' })
  })
}
watch(activeTab, (tab) => {
  lastSub[currentGroup.value.key] = tab
})
watch(
  () => currentGroup.value.key,
  (key) => {
    if (key === 'record') loadDev()
    if (key === 'deliver') {
      loadTemplateName()
      loadMilestones()
    }
  }
)
/** 研发页签按角色分组 */
const devRepoGroups = computed(() => {
  const groups = new Map<string, any[]>()
  for (const repo of devRepos.value) {
    const role = repo.role || '未分类'
    if (!groups.has(role)) {
      groups.set(role, [])
    }
    groups.get(role)!.push(repo)
  }
  return Array.from(groups.entries()).map(([role, items]) => ({ role, items }))
})

/** 挂仓库：顶部推荐 + 搜「未挂项目」的仓库，多选一起挂 */
const attachReposVisible = ref(false)
const attachReposKeyword = ref('')
const unattachedRepos = ref<any[]>([])
const attachReposSelected = ref<any[]>([])
const suggestedRepos = ref<any[]>([])
const openAttachRepos = async () => {
  attachReposVisible.value = true
  attachReposKeyword.value = ''
  attachReposSelected.value = []
  suggestedRepos.value = (await DevRepositoryApi.suggestedFor(opportunityId.value!).catch(() => [])) ?? []
  await searchUnattachedRepos()
}
const unattachedTableRef = ref()
const searchUnattachedRepos = async () => {
  const page = await DevRepositoryApi.page({
    pageNo: 1,
    pageSize: 20,
    keyword: attachReposKeyword.value
  })
  // 只列没挂项目、且还能挂的（待匹配 / 未分析）；已忽略、已搁置、内部项目不要混进来
  unattachedRepos.value = (page?.list ?? []).filter(
    (row: any) => !row.projectName && (row.matchStatus === 'pending' || row.matchStatus === 'unanalyzed')
  )
}
/** 勾一个仓库时，把它的同组仓库也勾上（表格里也要打上勾，否则用户看不出） */
const onUnattachedSelect = async (rows: any[]) => {
  const map = new Map<number, any>()
  for (const row of rows) {
    map.set(row.id, row)
  }
  const last = rows[rows.length - 1]
  if (last && last.groupSize > 1 && last.groupKey) {
    const data = await DevRepositoryApi.page({ pageNo: 1, pageSize: 100, groupKey: last.groupKey })
    const members = (data?.list ?? []).filter(
      (row: any) => !row.projectName && (row.matchStatus === 'pending' || row.matchStatus === 'unanalyzed')
    )
    for (const member of members) {
      map.set(member.id, member)
    }
    await nextTick()
    for (const member of members) {
      unattachedTableRef.value?.toggleRowSelection(member, true)
    }
  }
  attachReposSelected.value = Array.from(map.values())
}
const doAttachRepos = async () => {
  // 商机可能已经转了项目但还没挂过仓库（最常见的第一次）：直接用商机挂，后端会自动转项目
  await DevRepositoryApi.attach({
    repositoryIds: attachReposSelected.value.map((row) => row.id),
    candidateType: 'opportunity',
    candidateId: opportunityId.value!
  })
  message.success('已挂上')
  attachReposVisible.value = false
  await loadDev()
  window.dispatchEvent(new CustomEvent(CHANNEL_DATA_CHANGED))
}
const attachSuggested = async (item: any) => {
  await DevRepositoryApi.attach({
    repositoryIds: [item.repositoryId],
    candidateType: 'opportunity',
    candidateId: opportunityId.value!
  })
  message.success('已挂上')
  suggestedRepos.value = suggestedRepos.value.filter((row) => row.repositoryId !== item.repositoryId)
  await loadDev()
  window.dispatchEvent(new CustomEvent(CHANNEL_DATA_CHANGED))
}

/** 研发页签：该商机下项目挂的仓库 + 汇总 + 跨仓库最近提交 + 待处理问题 */
const devRepos = ref<any[]>([])
const devSummary = ref<Record<string, any>>({})
const devRecentCommits = ref<any[]>([])
const devIssues = ref<any[]>([])
const repoDrawerRef = ref()
const recentActions = ref<any[]>([])
const loadRecentActions = async () => {
  if (!opportunityId.value) return
  const page = await DevRunLogApi.page({ pageNo: 1, pageSize: 5, opportunityId: opportunityId.value }).catch(() => undefined)
  recentActions.value = page?.list ?? []
}
const scopeVisible = ref(false)
const scopeItems = ref<any[]>([])
const scopeSummary = ref<Record<string, number>>()
const scopeStatusLabel = (status: string) =>
  ({ implemented: '已实现', partial: '部分', missing: '没看到', extra: '超范围' })[status] ?? status
const scopeStatusTag = (status: string) =>
  status === 'implemented' ? 'success' : status === 'partial' ? 'warning' : status === 'extra' ? 'primary' : 'info'
const loadScope = async () => {
  // 用第一个仓库所属项目查对照结果
  const projectId = devRepos.value.find((item: any) => item.projectId)?.projectId
  if (!projectId) return
  const result = await DevRepositoryApi.scopeCheck(projectId).catch(() => undefined)
  if (result) {
    scopeSummary.value = result.summary
    scopeItems.value = result.items ?? []
  }
}
const openRepoDetail = (repo: any) => repoDrawerRef.value?.open(repo)
const onRepoOpenOpportunity = () => {
  // 已经在商机详情里：关掉仓库抽屉，不再打开一个同样的商机
  repoDrawerRef.value?.close?.()
}
const loadDev = async () => {
  if (!opportunityId.value) return
  try {
    const data = await DevRepositoryApi.opportunityDev(opportunityId.value)
    devRepos.value = data?.repositories ?? []
    devSummary.value = data?.summary ?? {}
    devRecentCommits.value = data?.recentCommits ?? []
    devIssues.value = data?.issues ?? []
    await loadScope()
    await loadRecentActions()
  } catch (error) {
    console.warn('加载研发信息失败', error)
    devRepos.value = []
  }
}
/** 子页签的条数；没有列表的（概览、AI 建议）返回 null，不显示数字 */
const subCount = (tab: string): number | null => {
  const lists: Record<string, { length: number }> = {
    dev: devRepos.value,
    followup: followups.value,
    requirement: requirements.value,
    solution: solutions.value,
    quote: quotes.value,
    contract: contracts.value,
    change: changes.value,
    acceptance: acceptances.value,
    project: projects.value,
    receivable: receivablePlans.value,
    invoice: invoices.value,
    receipt: receipts.value,
    timeline: events.value
  }
  return lists[tab] ? lists[tab].length : null
}
const groupCount = (group: { key: string; tabs: string[] }) =>
  group.key === 'record' ? 0 : group.tabs.reduce((sum, tab) => sum + (subCount(tab) ?? 0), 0)

/** 某期应收已开具发票金额（不含待开、作废） */
const planInvoiced = (planId?: number) =>
  invoices.value
    .filter((item) => item.receivablePlanId === planId && item.status === 'issued')
    .reduce((sum, item) => sum + Math.round(Number(item.amount ?? 0) * 100), 0) / 100

const {
  userName,
  partyName,
  contractName,
  receiptCode,
  receivablePlanName,
  loadUsers,
  loadParties,
  loadContracts
} = useChannelNames()

/** 拉取全部分页数据（每页 200 条，直到取完），避免超过 100 条后时间线/财务数据被截断 */
const pageAll = async (
  apiFn: (params: any) => Promise<{ list: any[]; total: number }>,
  params: any
): Promise<any[]> => {
  const rows: any[] = []
  for (let pageNo = 1; pageNo <= 50; pageNo++) {
    const res = await apiFn({ pageNo, pageSize: 200, ...params })
    rows.push(...(res.list ?? []))
    if (!res.list?.length || rows.length >= (res.total ?? 0)) break
  }
  return rows
}

/** ===== 时间线展示辅助 ===== */
// 事件动作 / 对象类型 / 字段变化的中文标签统一放在 components/useChannelEvent.ts
// （「设置与其他 → 系统日志」共用），这里只做一层绑定：把主体/合同名解析传进去
const statePairs = (event: Event) => eventStatePairs(event, { partyName, contractName })

const toDate = (value?: string | number | null): Date | null => {
  if (value === null || value === undefined || value === '') return null
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? null : date
}
const timeOf = (value?: string | number | null) => {
  const date = toDate(value)
  if (!date) return ''
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${pad(date.getHours())}:${pad(date.getMinutes())}`
}
const dayOf = (value?: string | number | null) => {
  const date = toDate(value)
  if (!date) return '未知'
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}
const dayLabel = (day: string) => {
  const pad = (n: number) => String(n).padStart(2, '0')
  const now = new Date()
  const today = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
  const yest = new Date(now.getTime() - 86400000)
  const yesterday = `${yest.getFullYear()}-${pad(yest.getMonth() + 1)}-${pad(yest.getDate())}`
  if (day === today) return `今天 · ${day}`
  if (day === yesterday) return `昨天 · ${day}`
  return day
}
const eventGroups = computed(() => {
  type GroupedEvent = Event & { count: number }
  const map = new Map<string, GroupedEvent[]>()
  for (const event of events.value) {
    const day = dayOf(event.occurredTime)
    if (!map.has(day)) map.set(day, [])
    const list = map.get(day)!
    // 同一天、同一动作、同一对象、同一句话的合并成一条（「创建了 4 次分享链接」）
    const same = list.find(
      (item) =>
        item.action === event.action &&
        item.targetType === event.targetType &&
        item.targetId === event.targetId &&
        item.summary === event.summary
    )
    if (same) same.count += 1
    else list.push({ ...event, count: 1 })
  }
  return Array.from(map.entries())
    .sort((a, b) => b[0].localeCompare(a[0]))
    .map(([date, items]) => ({ date, label: dayLabel(date), items }))
})

const { setOpportunity: setAgentOpportunity, current: agentCurrent } = useAgentContext()
/** 设为/取消按年合同：设为按年时确认到期日（提醒按到期日前生成）和年费 */
const toggleAnnual = async (row: Contract) => {
  if (row.annual) {
    await message.dangerConfirm('取消后不再提醒续签，合同金额和其它信息不受影响，操作会记入系统日志。', {
      title: `取消「${row.name}」的按年标记？`,
      action: '取消标记'
    })
    await ContractApi.updateAnnual({ id: row.id!, annual: false })
  } else {
    const { value } = await ElMessageBox.prompt(
      '到期日期（YYYY-MM-DD），到期前会提醒续签和开票',
      '设为按年合同',
      {
        inputValue: row.endDate || '',
        inputPattern: /^\d{4}-\d{2}-\d{2}$/,
        inputErrorMessage: '请按 2027-03-31 这样的格式填写'
      }
    )
    await ContractApi.updateAnnual({ id: row.id!, annual: true, endDate: value })
  }
  message.success('已更新')
  await reload()
}

/**
 * 打开商机详情。
 * @param tab 直接落在某个页签（如从待办「登记到账」进来落在到账页签）
 * @param action 打开后直接弹出要做的事：followup 记跟进、receipt 登记到账
 */
const open = (row: Opportunity, tab?: string, action?: 'followup' | 'receipt') => {
  opportunity.value = row
  activeTab.value = tab || 'overview'
  drawerVisible.value = true
  setAgentOpportunity(row)
  loadClues(row.id)
  if (props.inline) {
    handleOpen()
  }
  if (action) {
    nextTick(() => {
      if (action === 'followup') followUpFormRef.value?.open('create', undefined, row.id)
      else receiptFormRef.value?.open('create', undefined, { opportunityId: row.id })
    })
  }
}
/** 关闭详情时解除助手的商机上下文（仅当仍指向本商机） */
watch(drawerVisible, (value) => {
  if (!value && agentCurrent.value?.id === opportunity.value?.id) setAgentOpportunity(null)
})
/** 「更多」里的次要操作（价格与凭证 / 分享） */
const onActionCommand = (command: string) => {
  if (command === 'price') openPriceEvidence()
  else if (command === 'share') shareRef?.value?.open(opportunity.value?.id, opportunity.value?.name)
}
/** 打开合并后的「价格与凭证」抽屉（概览缺价格提示条也走这里） */
const openPriceEvidence = () => {
  evidenceRef.value?.open(opportunity.value?.id, opportunity.value?.name)
}
/** 「收」页签：上传发票照片，自动带上当前项目（商机不可改） */
const openInvoiceUpload = () => {
  invoiceUploadRef.value?.open(opportunity.value?.id, opportunity.value?.name)
}
/** 「签」页签：上传盖章合同，自动带上当前项目（本方合同限定在本项目） */
const openContractArchive = () => {
  contractArchiveRef.value?.open(opportunity.value?.id, opportunity.value?.name)
}
/** 合同行「更多」：终止前先二次确认，再走状态迁移表单（原因由表单收集） */
const onContractCommand = async (command: string, row: Contract) => {
  if (command !== 'terminate') return
  await message.dangerConfirm(
    '终止后合同不再计入有效金额，已排的应收计划和已开票不受影响。这个操作会记进系统日志。',
    { title: `终止「${row.name}」？`, action: '终止' }
  )
  contractStatusRef.value?.open(row)
}

/** ===== 工作台操作 ===== */
const message = useMessage()
const emit = defineEmits<{ changed: [] }>()

/**
 * 当前列表（用于「上一个 / 下一个」顺着列表看，样稿 04 的交互规则）。
 * 列表页把自己的 list 传进来即可，抽屉自己算相邻项。
 *
 * inline 模式（「项目详情」整页）直接给 inlineId，组件自己去取数。
 */
const props = defineProps<{
  navList?: Opportunity[]
  inline?: boolean
  inlineId?: number
  /**
   * 精简形态（「项目详情」整页用）：只留页签内容，
   * 关掉组件自带的金额卡、六步进度和字段表 —— 详情页顶部已经有自己的一排钱和阶段条。
   */
  compact?: boolean
}>()

/** 抽屉形态的 props；inline 形态渲染成普通容器，不需要这些 */
const wrapperProps = computed(() => {
  if (props.inline) {
    return {}
  }
  return {
    modelValue: drawerVisible.value,
    'onUpdate:modelValue': (value: boolean) => {
      drawerVisible.value = value
    },
    title: opportunity.value ? `商机详情 · ${opportunity.value.name}` : '商机详情',
    size: drawerSize.value,
    onOpen: handleOpen
  }
})

const opportunityId = computed(() => opportunity.value?.id)
const followUpFormRef = ref()
const requirementFormRef = ref()
const solutionFormRef = ref()
const quoteFormRef = ref()
const contractFormRef = ref()
const contractStatusRef = ref()
const contractPartyRef = ref()
const planFormRef = ref()
const receiptFormRef = ref()
const allocateRef = ref()
const invoiceFormRef = ref()
const invoiceIssueRef = ref()
const requirementStatusRef = ref()
const solutionStatusRef = ref()
const quoteStatusRef = ref()
const invoiceUploadRef = ref()
const contractArchiveRef = ref()
const milestoneFormRef = ref()
const milestoneProgressRef = ref()

/** 子操作成功后刷新详情，并通知列表页刷新 */
const reload = async () => {
  await handleOpen()
  emit('changed')
}

/** ===== 里程碑与收款节点（交付组，样稿 ⑨） ===== */
/** 里程碑模板名（页面显示「模板：xxx」），取默认模板 */
const templateName = ref('')
const loadTemplateName = async () => {
  if (templateName.value) return
  try {
    const list = (await MilestoneTemplateApi.getList()) ?? []
    templateName.value = (list.find((item) => item.isDefault) ?? list[0])?.name ?? ''
  } catch {
    templateName.value = ''
  }
}

/** 本商机下的交付项目（一个商机一个项目），里程碑都挂在它下面 */
const projectId = computed(() => projects.value[0]?.id)

/** 重新拉本项目的里程碑（覆盖原来的分页取数） */
const loadMilestones = async () => {
  const id = projectId.value
  if (!id) {
    acceptances.value = []
    return
  }
  try {
    acceptances.value = (await AcceptanceApi.listByProject(id)) ?? []
  } catch {
    acceptances.value = []
  }
}
const reloadMilestones = async () => {
  await loadMilestones()
  emit('changed')
}

/** YYYY-MM-DD / datetime → MM-DD */
const md = (value?: string | null) => {
  if (!value) return '—'
  const match = String(value).match(/(\d{4})-(\d{2})-(\d{2})/)
  return match ? `${match[2]}-${match[3]}` : '—'
}

/** 里程碑超期天数：计划日期早于今天且还没完成 */
const milestoneOverdue = (milestone?: Acceptance) => {
  if (!milestone?.plannedDate || milestone.status === 'passed') return 0
  const pad = (n: number) => String(n).padStart(2, '0')
  const now = new Date()
  const today = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
  if (milestone.plannedDate >= today) return 0
  return Math.round((Date.parse(today) - Date.parse(milestone.plannedDate)) / 86400000)
}

const milestoneDoneCount = computed(
  () => acceptances.value.filter((item) => item.status === 'passed').length
)

const milestoneStatusText = (milestone: Acceptance) => {
  if (milestone.status === 'passed') return `已完成 · ${md(milestone.completedTime)}`
  if (milestone.status === 'in_progress') {
    const overdue = milestoneOverdue(milestone)
    return overdue > 0 ? `进行中 · 超期 ${overdue} 天` : '进行中'
  }
  if (milestone.status === 'failed') return '未通过'
  return '未开始'
}
const milestoneStatusClass = (milestone: Acceptance) => {
  if (milestone.status === 'passed') return 'is-done'
  if (milestone.status === 'in_progress') return 'is-doing'
  return 'is-muted'
}
/** 进行中的那一行高亮，和样稿一致 */
const milestoneRowClass = ({ row }: { row: Acceptance }) =>
  row.status === 'in_progress' ? 'milestone-row--active' : ''

/** 本项目本方合同（收款节点、占比都按它算） */
const projectOwnContract = computed(() => {
  const ownContractId = projects.value[0]?.ownContractId
  if (ownContractId) {
    return contracts.value.find((item) => item.id === ownContractId)
  }
  return contracts.value.find((item) => item.kind === 'own')
})
const projectOwnAmount = computed(() => Number(projectOwnContract.value?.amount ?? 0))

/** 收款节点：只取本项目本方合同的那些 */
const projectReceivablePlans = computed(() =>
  receivablePlans.value.filter(
    (plan) =>
      plan.status !== 'cancelled' &&
      (!projectOwnContract.value || plan.contractId === projectOwnContract.value.id)
  )
)

/** 某期占比 = 本期金额 / 本方合同额 */
const planPercent = (plan: ReceivablePlan) => {
  const amount = Number(plan.amount ?? 0)
  if (!projectOwnAmount.value || !amount) return 0
  return Math.round((amount / projectOwnAmount.value) * 100)
}

/** 挂在某个里程碑上的收款节点 */
const linkedPlans = (acceptanceId?: number) =>
  projectReceivablePlans.value.filter(
    (plan) => plan.triggerType === 'milestone' && plan.acceptanceId === acceptanceId
  )

/** 挂的收款列：完成后 N 天到期 */
const planTermText = (plan: ReceivablePlan) =>
  plan.paymentTermDays ? `完成后 ${plan.paymentTermDays} 天到期` : '完成后到期'

/** 某期已核销到账金额 */
const planReceived = (planId?: number) =>
  allocations.value
    .filter((item) => item.receivablePlanId === planId && item.status === 'active')
    .reduce((sum, item) => sum + Math.round(Number(item.amount ?? 0) * 100), 0) / 100

/** 收款节点触发描述 */
const planTriggerText = (plan: ReceivablePlan) => {
  const percent = planPercent(plan)
  if (plan.triggerType === 'signing') return `合同签署 · ${percent}%`
  if (plan.triggerType === 'milestone') {
    const name = acceptances.value.find((item) => item.id === plan.acceptanceId)?.name ?? '里程碑'
    const days = plan.paymentTermDays ? ` ${plan.paymentTermDays} 天` : ''
    return `「${name}」完成后${days} · ${percent}%`
  }
  return `${plan.dueDate ?? '未定'} · ${percent}%`
}
/** 收款节点状态：已到账 / 到期日 / 等里程碑完成 */
const planStatusText = (plan: ReceivablePlan) => {
  if (planReceived(plan.id) >= Number(plan.amount ?? 0)) return '已到账'
  if (plan.dueDate) return `到期 ${md(plan.dueDate)}`
  return '等里程碑完成，到期日自动算'
}

/** 本方合同已签、但里程碑计划日期都为空 → 提示按签约日排日期 */
const showScheduleHint = computed(
  () =>
    contracts.value.some((item) => item.kind === 'own' && item.status === 'signed') &&
    acceptances.value.length > 0 &&
    acceptances.value.every((item) => !item.plannedDate)
)

/** 「加一个里程碑 / 改日期」 */
const openMilestoneForm = (milestone?: Acceptance) => {
  const pid = projectId.value
  if (!pid) {
    message.error('还没有交付项目，先在「交付项目」里建一个')
    return
  }
  milestoneFormRef.value?.open({ projectId: pid, milestone })
}

/** 「更新进度」：带上里程碑编号，抽屉里可直接完成 / 改期 / 记原因 */
const openMilestoneProgress = (
  milestone: Acceptance,
  defaultAction?: 'complete' | 'reschedule' | 'reason'
) => {
  milestoneProgressRef.value?.open({
    acceptanceId: milestone.id,
    name: opportunity.value?.name,
    defaultAction
  })
}

const startMilestone = async (milestone: Acceptance) => {
  if (!milestone.id) return
  await AcceptanceApi.start(milestone.id)
  message.success('已开始')
  await reloadMilestones()
}

/** 上下移动 + 整组重排 */
const moveMilestone = async (index: number, delta: number) => {
  const list = acceptances.value.slice()
  const target = index + delta
  if (target < 0 || target >= list.length) return
  const pid = projectId.value
  if (!pid) return
  ;[list[index], list[target]] = [list[target], list[index]]
  acceptances.value = list
  try {
    await AcceptanceApi.reorder(
      pid,
      list.map((item) => item.id).filter((id): id is number => id !== undefined)
    )
    emit('changed')
  } catch {
    await loadMilestones()
  }
}

/** 行内「…」：退回 / 删除 */
const onMilestoneCommand = async (command: string, milestone: Acceptance) => {
  if (command === 'reopen') {
    let reason = ''
    try {
      const result = await ElMessageBox.prompt(
        '退回后回到进行中，已触发的应收到期日会撤回；可以写一句原因。',
        `退回「${milestone.name}」？`,
        {
          confirmButtonText: '退回',
          cancelButtonText: '取消',
          inputPlaceholder: '原因（可不填）',
          inputValue: ''
        }
      )
      reason = (result.value ?? '').trim()
    } catch {
      return
    }
    await AcceptanceApi.reopen(milestone.id!, reason || undefined)
    message.success('已退回进行中')
    await reloadMilestones()
    return
  }
  if (command === 'delete') {
    try {
      await message.dangerConfirm('删除后不可恢复；如果这个里程碑挂着有效应收，会删不掉。', {
        title: `删除「${milestone.name}」？`,
        action: '删除'
      })
    } catch {
      return
    }
    try {
      await AcceptanceApi.deleteMilestone(milestone.id!)
      message.success('已删除')
      await reloadMilestones()
    } catch (error: any) {
      message.error(error?.message || '删不掉：可能挂着有效应收，先去「收」里处理')
    }
  }
}

/** 按本方合同签约日排里程碑计划日期 */
const scheduleMilestones = async () => {
  const pid = projectId.value
  if (!pid) return
  try {
    await AcceptanceApi.schedule(pid)
    message.success('已按签约日排好里程碑日期')
    await reloadMilestones()
  } catch {
    message.error('排期失败：确认本方合同已签且填了签订日')
  }
}

/** 毛利 = 结算价 - 成本；任一未知则未知（不把空当 0） */
const margin = (settlement?: number | string | null, cost?: number | string | null) => {
  if (settlement === null || settlement === undefined || cost === null || cost === undefined) {
    return null
  }
  return Math.round((Number(settlement) - Number(cost)) * 100) / 100
}

/** 到账未核销余额 */
const unallocated = (receipt: Receipt) => {
  const used = allocations.value
    .filter((item) => item.receiptId === receipt.id && item.status === 'active')
    .reduce((sum, item) => sum + Math.round(Number(item.amount ?? 0) * 100), 0)
  return Math.max(0, Math.round(Number(receipt.amount ?? 0) * 100) - used) / 100
}

const CONTRACT_ACTION: Record<string, string> = {
  draft: '提交签署',
  pending_sign: '标记签署',
  signed: '终止'
}
const contractActionLabel = (status?: string) => CONTRACT_ACTION[status ?? ''] ?? '状态'

const handleConfirmReceipt = async (receipt: Receipt) => {
  await message.confirm(
    `确认已实际收到 ${formatAmount(receipt.amount)}？确认后金额和付款方不可修改。`
  )
  await ReceiptApi.confirmReceipt({ id: receipt.id!, lockVersion: receipt.lockVersion! })
  message.success('已确认到账')
  await reload()
}

/** 概览关键金额：由后端统一口径计算（已签合同有效金额含调整；应收/已收/逾期与看板一致） */
const amounts = ref<OpportunityAmountSummary>()
const evidenceRef = ref()
const shareRef = ref()
/** 本项目的回款通道费（季总扣费），签约时扣的从实际收款差额里扣除 */
const projectFees = ref<CollectionFee[]>([])

/** 三价：商机填写优先，未填用确认报价；合同价为已签本方合同额 */
const prices = computed(() => {
  const toNum = (value: unknown) =>
    value === null || value === undefined || value === '' ? null : Number(value)
  const ownCost = toNum(opportunity.value?.costPrice)
  const ownAgreed = toNum(opportunity.value?.agreedPrice)
  const cost = ownCost ?? toNum(amounts.value?.quoteOurCostAmount)
  const agreed = ownAgreed ?? toNum(amounts.value?.quoteChannelSettlementAmount)
  const signed = Number(amounts.value?.ownContractAmount) > 0
  const contract = signed ? toNum(amounts.value?.ownContractAmount) : null
  const round = (value: number) => Math.round(value * 100) / 100
  const contractFee = projectFees.value
    .filter((item) => item.deductMode === 'contract')
    .reduce((sum, item) => sum + Number(item.amount), 0)
  return {
    cost,
    agreed,
    contract,
    costFromQuote: ownCost === null && cost !== null,
    agreedFromQuote: ownAgreed === null && agreed !== null,
    costGap: cost !== null && agreed !== null ? round(cost - agreed) : null,
    collectionGap:
      agreed !== null && contract !== null
        ? round(
            agreed -
              contract -
              (agreed - contract >= 0 ? Math.min(contractFee, agreed - contract) : 0)
          )
        : null,
    fee: round(projectFees.value.reduce((sum, item) => sum + Number(item.amount), 0))
  }
})
const gapTone = (value: number | null) =>
  value === null ? '' : value > 0 ? 'is-owed' : value < 0 ? 'is-negative' : ''

/** 本项目欠款 = 开发成本差额 + 实际收款差额 的正数部分（和欠款台账口径一致） */
const debtOwed = computed(() => {
  const cost = Math.max(Number(prices.value.costGap ?? 0), 0)
  const collection = Math.max(Number(prices.value.collectionGap ?? 0), 0)
  return cost + collection
})
/** 有欠款却没登记欠款起算日：账龄与诉讼时效都算不了，提示去补 */
const missingDebtSince = computed(() => debtOwed.value > 0 && !opportunity.value?.debtSinceDate)

/** 补欠款起算日：小抽屉，保存后刷新详情，提示自然消失 */
const debtSinceVisible = ref(false)
const debtSinceValue = ref<string>()
const debtSinceSaving = ref(false)
const openDebtSince = () => {
  debtSinceValue.value = opportunity.value?.debtSinceDate ?? undefined
  debtSinceVisible.value = true
}
const saveDebtSince = async () => {
  const current = opportunity.value
  if (!current?.id || !current.lockVersion) {
    message.warning('商机信息还没加载好，请稍后再试')
    return
  }
  if (!debtSinceValue.value) {
    message.warning('请选择欠款起算日')
    return
  }
  debtSinceSaving.value = true
  try {
    // 复用商机更新接口（后端只在此字段有值时写入，不会清空其它字段）
    await OpportunityApi.updateOpportunity({
      ...current,
      debtSinceDate: debtSinceValue.value
    })
    message.success('已保存')
    debtSinceVisible.value = false
    await reload()
  } finally {
    debtSinceSaving.value = false
  }
}

type ChainState = 'done' | 'doing' | 'todo' | 'lost'
/** 业务链路总览：商机 → 方案 → 报价 → 合同 → 开票 → 回款，点击跳到对应页签 */
const chainSteps = computed(() => {
  const stage = opportunity.value?.stage
  const versionState = (rows: { status?: string }[]): [ChainState, string] => {
    if (rows.some((row) => row.status === 'confirmed')) return ['done', '已确认']
    const active = rows.filter((row) => row.status !== 'superseded' && row.status !== 'rejected')
    if (active.length)
      return ['doing', active.some((row) => row.status === 'sent') ? '已发送待确认' : '草稿中']
    return ['todo', rows.length ? '已退回' : '未开始']
  }
  const own = contracts.value.filter((contract) => contract.kind === 'own')
  const signed = own.filter(
    (contract) => contract.status === 'signed' || contract.status === 'terminated'
  )
  const pending = own.filter(
    (contract) => contract.status === 'draft' || contract.status === 'pending_sign'
  )
  const contractTotal = Number(amounts.value?.ownContractAmount) || 0
  const progress = (value: unknown, verb: string): [ChainState, string] => {
    const done = Number(value) || 0
    if (!signed.length) return ['todo', '待签合同']
    if (done <= 0) return ['todo', `未${verb}`]
    const percent = contractTotal > 0 ? Math.min(100, Math.round((done / contractTotal) * 100)) : 0
    return [contractTotal > 0 && done >= contractTotal ? 'done' : 'doing', `已${verb} ${percent}%`]
  }
  const [solutionState, solutionHint] = versionState(solutions.value)
  const [quoteState, quoteHint] = versionState(quotes.value)
  const [invoiceState, invoiceHint] = progress(amounts.value?.invoicedAmount, '开票')
  const [receiptState, receiptHint] = progress(amounts.value?.receivedAmount, '回款')
  const opportunityState: ChainState =
    stage === 'lost' ? 'lost' : stage === 'won' ? 'done' : 'doing'
  return [
    {
      key: 'opportunity',
      title: '商机',
      tab: 'followup',
      state: opportunityState,
      hint: stage === 'lost' ? '已输单' : stage === 'won' ? '已赢单' : '跟进中'
    },
    { key: 'solution', title: '方案', tab: 'solution', state: solutionState, hint: solutionHint },
    { key: 'quote', title: '报价', tab: 'quote', state: quoteState, hint: quoteHint },
    {
      key: 'contract',
      title: '合同',
      tab: 'contract',
      state: (signed.length ? 'done' : pending.length ? 'doing' : 'todo') as ChainState,
      hint: signed.length
        ? `已签 ${signed.length} 份`
        : pending.length
          ? `${pending.length} 份待签`
          : '未建本方合同'
    },
    { key: 'invoice', title: '开票', tab: 'invoice', state: invoiceState, hint: invoiceHint },
    { key: 'receipt', title: '回款', tab: 'receivable', state: receiptState, hint: receiptHint }
  ]
})

/** AI 跟进建议（只读） */
const aiLoading = ref(false)
const advice = ref<AssistantResult>()
const loadAdvice = async () => {
  const id = opportunity.value?.id
  if (!id) return
  aiLoading.value = true
  try {
    advice.value = await AssistantApi.followUpAdvice(id)
  } finally {
    aiLoading.value = false
  }
}

/** AI 沟通纪要 → 需求草稿 */
const aiMessage = useMessage()
const minutesText = ref('')
const minutesLoading = ref(false)
const minutes = ref<MeetingMinutesResult>()
const adoptKeys = ref<string[]>([])
const adoptLoading = ref(false)
const extractMinutes = async () => {
  const id = opportunity.value?.id
  if (!id || !minutesText.value.trim()) return
  minutesLoading.value = true
  try {
    minutes.value = await AssistantApi.meetingMinutes({
      opportunityId: id,
      text: minutesText.value
    })
    adoptKeys.value = [
      ...(minutes.value.needs || []).map((_, i) => 'need-' + i),
      ...(minutes.value.questions || []).map((_, i) => 'q-' + i)
    ]
  } finally {
    minutesLoading.value = false
  }
}
const adoptMinutes = async () => {
  const id = opportunity.value?.id
  if (!id || !minutes.value) return
  const items: { kind: string; title: string; content: string }[] = []
  ;(minutes.value.needs || []).forEach((n, i) => {
    if (adoptKeys.value.includes('need-' + i))
      items.push({ kind: 'requirement', title: n.title, content: n.content || n.title })
  })
  ;(minutes.value.questions || []).forEach((q, i) => {
    if (adoptKeys.value.includes('q-' + i))
      items.push({ kind: 'question', title: q.title, content: q.content || q.title })
  })
  if (!items.length) {
    aiMessage.warning('请选择要采纳的项')
    return
  }
  adoptLoading.value = true
  try {
    await AssistantApi.adoptRequirements({ runId: minutes.value.runId, opportunityId: id, items })
    aiMessage.success('已生成需求/问题草稿')
    minutes.value = undefined
  } finally {
    adoptLoading.value = false
  }
}

/** AI 方案助手 → 方案草稿 */
const solutionLoading = ref(false)
const solution = ref<SolutionDraftResult>()
const genSolution = async () => {
  const id = opportunity.value?.id
  if (!id) return
  solutionLoading.value = true
  try {
    solution.value = await AssistantApi.solutionDraft(id)
  } finally {
    solutionLoading.value = false
  }
}
const adoptSolLoading = ref(false)
const adoptSolutionDraft = async () => {
  const id = opportunity.value?.id
  if (!id || !solution.value) return
  adoptSolLoading.value = true
  try {
    await AssistantApi.adoptSolution({
      runId: solution.value.runId,
      opportunityId: id,
      title: solution.value.title,
      items: solution.value.items.map((item) => ({
        moduleName: item.moduleName || '通用',
        name: item.name,
        description: item.description
      }))
    })
    aiMessage.success('已生成方案草稿')
    solution.value = undefined
  } finally {
    adoptSolLoading.value = false
  }
}

const handleOpen = async () => {
  const id = opportunity.value?.id
  if (!id) return
  loading.value = true
  try {
    await Promise.all([loadUsers(), loadParties(), loadContracts()])
    amounts.value = undefined
    OpportunityApi.getAmountSummary(id).then((data) => (amounts.value = data))
    projectFees.value = []
    DebtApi.fees({ opportunityId: id })
      .then((data) => (projectFees.value = data))
      .catch(() => (projectFees.value = []))
    const [
      detail,
      partyList,
      memberList,
      followUpList,
      requirementList,
      solutionList,
      quoteList,
      contractList,
      projectList,
      receiptList,
      eventList,
      invoiceList
    ] = await Promise.all([
      OpportunityApi.getOpportunity(id),
      pageAll(OpportunityPartyApi.getOpportunityPartyPage, { opportunityId: id }),
      pageAll(OpportunityMemberApi.getOpportunityMemberPage, { opportunityId: id }),
      pageAll(FollowUpApi.getFollowUpPage, { opportunityId: id }),
      pageAll(RequirementApi.getRequirementPage, { opportunityId: id }),
      pageAll(SolutionVersionApi.getSolutionVersionPage, { opportunityId: id }),
      pageAll(QuoteVersionApi.getQuoteVersionPage, { opportunityId: id }),
      pageAll(ContractApi.getContractPage, { opportunityId: id }),
      pageAll(ProjectApi.getProjectPage, { opportunityId: id }),
      pageAll(ReceiptApi.getReceiptPage, { opportunityId: id }),
      pageAll(EventApi.getEventPage, { opportunityId: id }),
      pageAll(InvoiceApi.getInvoicePage, { opportunityId: id })
    ])
    opportunity.value = detail
    setAgentOpportunity(detail)
    parties.value = partyList
    members.value = memberList
    followups.value = followUpList
    requirements.value = requirementList
    solutions.value = solutionList
    quotes.value = quoteList
    contracts.value = contractList
    receipts.value = receiptList
    events.value = eventList
    invoices.value = invoiceList

    const projectIds = (projectList as Project[]).map((project) => project.id).filter(Boolean)
    projects.value = projectList as Project[]
    const changePages = await Promise.all(
      projectIds.map((projectId) => pageAll(ChangeApi.getChangePage, { projectId }))
    )
    changes.value = changePages.flat()
    // 里程碑按项目整组取（listByProject 已按 sortNo 排好），不再走分页
    const firstProjectId = projectIds[0]
    acceptances.value = firstProjectId
      ? ((await AcceptanceApi.listByProject(firstProjectId).catch(() => [])) ?? [])
      : []

    const ownContractIds = (contractList as Contract[])
      .filter((contract) => contract.kind === 'own')
      .map((contract) => contract.id)
      .filter(Boolean)
    const planPages = await Promise.all(
      ownContractIds.map((contractId) =>
        pageAll(ReceivablePlanApi.getReceivablePlanPage, { contractId })
      )
    )
    receivablePlans.value = planPages.flat()

    const receiptIds = (receiptList as Receipt[]).map((receipt) => receipt.id).filter(Boolean)
    const allocationPages = await Promise.all(
      receiptIds.map((receiptId) =>
        pageAll(ReceiptAllocationApi.getReceiptAllocationPage, { receiptId })
      )
    )
    allocations.value = allocationPages.flat()

    events.value = [...events.value].sort(
      (a, b) => (toDate(b.occurredTime)?.getTime() ?? 0) - (toDate(a.occurredTime)?.getTime() ?? 0)
    )
    if (isDeliver.value) loadTemplateName()
  } finally {
    loading.value = false
  }
}

/** 助手执行写操作后，如果涉及当前商机则刷新详情 */
const onChannelChanged = (event: globalThis.Event) => {
  const detail = (event as CustomEvent).detail
  if (
    (drawerVisible.value || props.inline) &&
    (!detail?.opportunityId || detail.opportunityId === opportunity.value?.id)
  ) {
    handleOpen()
  }
}
onMounted(() => window.addEventListener(CHANNEL_DATA_CHANGED, onChannelChanged))
onUnmounted(() => window.removeEventListener(CHANNEL_DATA_CHANGED, onChannelChanged))

/** inline 模式（项目详情整页）：给了 opportunityId 就自己取数 */
const loadInline = async (id: number) => {
  opportunity.value = { id } as Opportunity
  activeTab.value = 'overview'
  activeGroup.value = 'overview'
  await nextTick()
  await handleOpen()
}
watch(
  () => props.inlineId,
  (id) => {
    if (props.inline && id) {
      loadInline(id)
    }
  },
  { immediate: true }
)

defineExpose({ open })
</script>

<style scoped>
.opp-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  margin-bottom: 4px;
}

.opp-actions .el-button + .el-button {
  margin-left: 0;
}

.opp-groups :deep(.el-tabs__header) {
  margin-bottom: 8px;
}

.opp-groups :deep(.el-tabs__content) {
  display: none;
}

.opp-groups__count {
  margin-left: 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

/* 分组内的小节：一页往下排，空小节只占标题这一行 */
.opp-section {
  margin-bottom: 18px;
}

.opp-section__head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
  padding-bottom: 6px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.opp-section__title {
  font-size: 14px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.opp-section__actions {
  display: flex;
  align-items: center;
  gap: 4px;
}

.opp-section__actions::before {
  content: '·';
  color: var(--el-text-color-secondary);
}

.opp-section__sub {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.opp-muted {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

/* ===== 交付：里程碑（样稿 ⑨） ===== */
.opp-milestone-alert {
  margin-bottom: 10px;
  cursor: pointer;
}

.milestone-line {
  display: flex;
  padding: 10px 0 6px;
}

.milestone-node {
  position: relative;
  flex: 1;
  min-width: 0;
  padding: 0 6px;
  text-align: center;
}

.milestone-node::before {
  position: absolute;
  top: 10px;
  left: -50%;
  z-index: 0;
  width: 100%;
  height: 2px;
  content: '';
  background: var(--el-border-color-lighter);
}

.milestone-node:first-child::before {
  display: none;
}

.milestone-node__dot {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 22px;
  height: 22px;
  margin: 0 auto;
  color: var(--el-color-white);
  background: var(--el-bg-color);
  border: 2px solid var(--el-border-color);
  border-radius: 50%;
}

.milestone-node.is-passed .milestone-node__dot {
  background: var(--el-color-success);
  border-color: var(--el-color-success);
}

.milestone-node.is-in_progress .milestone-node__dot {
  background: transparent;
  border: 3px solid var(--el-color-warning);
}

.milestone-node__name {
  margin-top: 6px;
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.milestone-node__meta {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.milestone-node__meta.is-danger {
  color: var(--el-color-danger);
}

.milestone-node__pay {
  margin-top: 4px;
  font-size: 12px;
  color: var(--el-color-success);
}

.milestone-pay-row {
  font-size: 12px;
  color: var(--el-text-color-regular);
}

.milestone-table :deep(.milestone-row--active) {
  --el-table-tr-bg-color: var(--el-color-warning-light-9);
}

.milestone-table .is-done {
  color: var(--el-color-success);
}

.milestone-table .is-doing {
  color: var(--el-color-warning);
}

.milestone-table .is-muted {
  color: var(--el-text-color-secondary);
}

/* ===== 交付：收款节点 ===== */
.collect-nodes {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.collect-node {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 8px 4px;
  font-size: 13px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.collect-node:last-child {
  border-bottom: none;
}

.collect-node__no {
  flex: 0 0 60px;
  color: var(--el-text-color-secondary);
}

.collect-node__trigger {
  flex: 1;
  min-width: 0;
  color: var(--el-text-color-primary);
}

.collect-node__amount {
  flex: 0 0 auto;
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-primary);
}

.collect-node__status {
  flex: 0 0 auto;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.collect-node__status.is-done {
  color: var(--el-color-success);
}

/* 概览顶部的缺价格提示条：整条可点，点一下去补 */
.opp-missing-alert {
  margin-bottom: 8px;
  cursor: pointer;
}

.chain-steps {
  display: flex;
  gap: 8px;
  margin-bottom: 14px;
  overflow-x: auto;
}

.chain-steps__item {
  display: flex;
  flex: 1 0 120px;
  gap: 8px;
  align-items: center;
  padding: 8px 10px;
  cursor: pointer;
  background: var(--el-fill-color-lighter);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  transition: border-color 0.15s;
}

.chain-steps__item:hover {
  border-color: var(--el-color-primary-light-5);
}

.chain-steps__dot {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 22px;
  height: 22px;
  font-size: 12px;
  color: var(--el-text-color-placeholder);
  background: var(--el-fill-color);
  border-radius: 50%;
}

.chain-steps__title {
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.chain-steps__hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  white-space: nowrap;
}

.chain-steps__item.is-done .chain-steps__dot {
  color: #fff;
  background: var(--el-color-success);
}

.chain-steps__item.is-doing {
  background: var(--el-color-warning-light-9);
  border-color: var(--el-color-warning-light-7);
}

.chain-steps__item.is-doing .chain-steps__dot {
  color: #fff;
  background: var(--el-color-warning);
}

.chain-steps__item.is-lost .chain-steps__dot {
  color: #fff;
  background: var(--el-color-danger);
}

.ai-sub {
  margin-bottom: 6px;
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-regular);
}

.ai-highlights {
  margin: 0;
  padding-left: 20px;
  line-height: 2;
}

.ai-highlights li {
  color: var(--el-text-color-primary);
}

.opp-card__hint {
  margin-top: 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.opp-card__hint.is-danger {
  color: var(--el-color-danger);
}

.opp-quote {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  margin-bottom: 12px;
  padding: 8px 12px;
  font-size: 13px;
  color: var(--el-text-color-regular);
  background: var(--el-fill-color-light);
  border-radius: 6px;
  font-variant-numeric: tabular-nums;
}

.opp-quote__title {
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.price-strip {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 18px;
  margin-bottom: 10px;
  padding: 8px 12px;
  border-radius: 8px;
  background: var(--el-fill-color-lighter);
  font-size: 12px;
}

.price-strip__item span {
  margin-right: 6px;
  color: var(--el-text-color-secondary);
}

.price-strip__item b {
  font-size: 14px;
  font-variant-numeric: tabular-nums;
}

.price-strip__item em {
  margin-left: 4px;
  font-style: normal;
  color: var(--el-text-color-placeholder);
}

.price-strip__item.is-owed b {
  color: var(--el-color-danger);
}

.price-strip__item.is-negative b {
  color: var(--el-color-success);
}

.price-strip__item.is-missing b {
  color: var(--el-color-warning-dark-2);
}

.price-strip__text {
  font-size: 13px !important;
}

.price-strip__edit {
  margin-left: auto;
}

.opp-summary {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(160px, 1fr));
  gap: 12px;
  margin-bottom: 16px;
}

.opp-card {
  padding: 14px 16px;
  background: var(--el-fill-color-light);
  border-radius: 8px;
}

.opp-card__label {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.opp-card__value {
  margin-top: 6px;
  font-size: 20px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.channel-timeline {
  padding: 4px 4px 20px;
}

.tl-date {
  margin: 16px 0 8px;
  padding-left: 4px;
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-regular);
}

.tl-date:first-child {
  margin-top: 4px;
}

.tl-row {
  display: flex;
  align-items: stretch;
  gap: 12px;
}

.tl-time {
  flex: none;
  width: 44px;
  padding-top: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.tl-axis {
  position: relative;
  display: flex;
  flex: none;
  justify-content: center;
  width: 20px;
}

.tl-axis::before {
  content: '';
  position: absolute;
  top: 0;
  bottom: 0;
  width: 2px;
  background: var(--el-border-color-lighter);
}

.tl-row:last-child .tl-axis::before {
  bottom: 50%;
}

.tl-node {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 20px;
  height: 20px;
  margin-top: 6px;
  font-size: 12px;
  color: #fff;
  background: var(--el-color-info);
  border-radius: 50%;
  box-shadow: 0 0 0 3px var(--el-bg-color);
}

.tl-node.is-primary {
  background: var(--el-color-primary);
}

.tl-node.is-success {
  background: var(--el-color-success);
}

.tl-node.is-warning {
  background: var(--el-color-warning);
}

.tl-node.is-danger {
  background: var(--el-color-danger);
}

.tl-card {
  flex: 1;
  margin-bottom: 12px;
  padding: 10px 12px;
  background: var(--el-fill-color-blank);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  transition:
    box-shadow 0.2s,
    border-color 0.2s;
}

.tl-card:hover {
  border-color: var(--el-color-primary-light-5);
  box-shadow: 0 2px 10px rgb(0 0 0 / 6%);
}

.tl-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.tl-summary {
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.tl-count {
  margin-left: 6px;
  padding: 0 6px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  background: var(--el-fill-color-light);
  border-radius: 10px;
}

.tl-states {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 16px;
  margin-top: 8px;
}

.tl-state {
  display: inline-flex;
  align-items: center;
  font-size: 13px;
}

.tl-state-label {
  margin-right: 4px;
  color: var(--el-text-color-secondary);
}

.tl-from {
  color: var(--el-text-color-secondary);
  text-decoration: line-through;
}

.tl-arrow {
  margin: 0 4px;
  color: var(--el-text-color-placeholder);
}

.tl-to {
  font-weight: 600;
  color: var(--el-color-primary);
}

.tl-meta {
  display: flex;
  align-items: center;
  margin-top: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.tl-target {
  margin-left: 10px;
  padding: 1px 8px;
  color: var(--el-text-color-regular);
  background: var(--el-fill-color-light);
  border-radius: 10px;
}
</style>
