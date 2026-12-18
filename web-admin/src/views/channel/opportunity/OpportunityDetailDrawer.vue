<template>
  <div v-if="inline" :class="{ 'opp-inline': inline }">
    <!--
      P-06：inline 嵌入项目详情时，这排「记跟进 / 登记到账 / 更多」已上移到 detail.vue 标题行右侧，
      这里不再重复渲染（原来顶栏下面隔一条线又冒出一排孤零零的按钮）。
    -->
    <div v-if="!compact" class="opp-actions">
      <!--
        九期 Phase 4：行级许可位收口 —— 写操作一律同时看「本单商务关系」与全局权限位。
        跨单 DELIVERY_ONLY 的兼职人员即使账号上有 follow-up:create / receipt:create，
        后端 lockOpportunity 也会直接 403，所以这里不渲染（不做点了才报错的死按钮）。
      -->
      <el-button
        v-if="canWriteCommercial && checkPermi(['channel:follow-up:create'])"
        size="small"
        type="primary"
        @click="followUpFormRef.open('create', undefined, opportunityId)"
      >
        <Icon icon="ep:edit-pen" class="mr-4px" /> 记跟进
      </el-button>
      <el-button
        v-if="canRegisterReceipt"
        size="small"
        @click="receiptFormRef.open('create', undefined, { opportunityId })"
      >
        <Icon icon="ep:money" class="mr-4px" /> 登记到账
      </el-button>
      <el-dropdown v-if="canFixPrice" trigger="click" @command="onActionCommand">
        <el-button size="small"> 更多<Icon icon="ep:arrow-down" class="ml-4px" /> </el-button>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item command="price">价格与凭证</el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </div>

    <!-- 按「谈 → 签 → 收」分组；组内再切具体记录 -->
    <el-tabs v-model="activeGroup" class="opp-groups">
      <el-tab-pane v-for="group in visibleGroups" :key="group.key" :name="group.key">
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
        <!--
          七期 A-06：inline 嵌进项目详情时，顶部金额带已经有一枚「+ 补齐」胶囊，
          这里不再重复「缺约定价 + 补齐」那行灰字（同一屏出现三处），
          只保留一处最关键的提醒：欠款起算日没填（金额带里没有这一格）。
        -->
        <div v-if="compact && canSecret && missingDebtSince" class="opp-missing-hint">
          <span>欠款还没起算</span>
          <span class="opp-missing-hint__why">填了起算日才会按天算逾期</span>
          <el-button v-if="canFixDebtSince" link type="primary" size="small" @click="openDebtSince">
            去补齐
          </el-button>
        </div>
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
        <!--
          九期 Phase 4：金额区整块拆到 OppOverviewMoney 子组件。
          零嵌套描边白卡（组标题 + 1px 细分割线），金额口径唯一入口 useChannelFormat / SplitAmount，
          NULL 一律显示 `—`；整块按本单关系（canSecret / canContract / DELIVERY_ONLY）显隐，
          跨单兼职人员既看不到敏感金额，也不会看到点了就 403 的「去补」。
        -->
        <OppOverviewMoney
          v-if="!compact"
          :amounts="amounts"
          :prices="prices"
          :can-secret="canSecret"
          :can-contract="canContract"
          :can-fix-price="canFixPrice"
          :collection-text="collectionText"
          @fix-price="openPriceEvidence()"
        />
        <div v-if="!compact && amounts?.confirmedQuoteVersionNo" class="opp-quote">
          <span class="opp-quote__title">确认报价 v{{ amounts.confirmedQuoteVersionNo }}</span>
          <span v-if="canSecret">我方成本 {{ formatMoneyExact(amounts.quoteOurCostAmount) }}</span>
          <span v-if="canSecret"
            >结算价 {{ formatMoneyExact(amounts.quoteChannelSettlementAmount) }}</span
          >
          <span>对外价 {{ formatMoneyExact(amounts.quoteChannelExternalAmount) }}</span>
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
            {{ formatMoneyExact(opportunity?.customerBudget) }}
          </el-descriptions-item>
          <el-descriptions-item label="中标金额">
            {{ formatMoneyExact(opportunity?.awardedAmount) }}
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

        <template v-if="checkPermi(['channel:opportunity-party:query'])">
          <el-divider content-position="left">参与方</el-divider>
          <el-table :data="parties" :stripe="true" size="small">
            <el-table-column label="主体" align="left" min-width="160">
              <template #default="scope">{{ partyName(scope.row.partyId) }}</template>
            </el-table-column>
            <el-table-column label="角色" align="center" prop="role">
              <template #default="scope">
                <dict-tag
                  :type="DICT_TYPE.CHANNEL_OPPORTUNITY_PARTY_ROLE"
                  :value="scope.row.role"
                />
              </template>
            </el-table-column>
            <el-table-column label="合作说明" align="left" prop="remark" min-width="180" />
          </el-table>
        </template>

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

      <!-- 四期：拿单把握从顶栏移入「谈」组顶部；已赢单/丢单默认收成摘要 -->
      <!-- 四期修复：拿单卡只属于「谈」组。原来挂在 requirement 上，
           无售前权的人把 requirement 放进了交付组，于是 PM/实施/研发 会触发 /opportunity/win-card 403 -->
      <ProjectWinCardPanel
        v-if="currentGroup?.key === 'talk' && isGroupTab('requirement') && opportunity?.id"
        :opportunity-id="opportunity.id"
        @changed="reload"
      />

      <ProjectFollowUpPanel
        v-if="isGroupTab('followup')"
        :followups="followups"
        :user-name="userName"
        :task-follow-up-ids="followUpTaskIds"
        :busy-id="followUpTaskBusy"
        @add="followUpFormRef.open('create', undefined, opportunityId)"
        @edit="(id) => followUpFormRef.open('update', id)"
        @to-task="toFollowUpTask"
      />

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
          <el-table-column label="操作" align="center" width="140">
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

      <ProjectSolutionPanel
        v-if="isGroupTab('solution')"
        :solutions="solutions"
        :is-group-tab="isGroupTab"
        @add="solutionFormRef.open('create', undefined, { opportunityId })"
        @edit="(id) => solutionFormRef.open('update', id)"
        @status="(row, status) => solutionStatusRef.open(row, status)"
        @quote="
          (solutionVersionId) =>
            quoteFormRef.open('create', undefined, { opportunityId, solutionVersionId })
        "
      />

      <ProjectQuotePanel
        v-if="isGroupTab('quote')"
        :quotes="quotes"
        :is-group-tab="isGroupTab"
        :opportunity-id="opportunity?.id"
        :channel-party-id="opportunity?.primaryChannelPartyId"
        :cost="prices.cost"
        :agreed="prices.agreed"
        :contract="prices.contract"
        @add="quoteFormRef.open('create', undefined, { opportunityId })"
        @edit="(id) => quoteFormRef.open('update', id)"
        @status="(row, status) => quoteStatusRef.open(row, status)"
        @contract="
          (quoteVersionId, channelPartyId) =>
            contractFormRef.open('create', undefined, {
              opportunityId,
              quoteVersionId,
              settlementChannelPartyId: channelPartyId
            })
        "
      />

      <ProjectContractPanel
        v-if="isGroupTab('contract')"
        :contracts="contracts"
        :is-group-tab="isGroupTab"
        :show-archive="currentGroup.key === 'sign'"
        @add="(kind) => contractFormRef.open('create', undefined, { opportunityId, kind })"
        @edit="(id) => contractFormRef.open('update', id)"
        @party="(row) => contractPartyRef.open(row)"
        @status="(row) => contractStatusRef.open(row)"
        @add-plan="
          (contractId) =>
            planFormRef.open('create', undefined, {
              contractId,
              ownerUserId: opportunity?.ownerUserId
            })
        "
        @annual="toggleAnnual"
        @command="onContractCommand"
        @archive="openContractArchive"
        @open-side="openContractLedger"
      />

      <!-- 交付：里程碑（样稿 ⑨） -->
      <ProjectMilestonePanel
        v-if="isDeliver && checkPermi(['channel:acceptance:query'])"
        :acceptances="acceptances"
        :visible="isDeliver && checkPermi(['channel:acceptance:query'])"
        :template-name="templateName"
        :show-schedule-hint="showScheduleHint"
        :plans="projectReceivablePlans"
        :contract-amount="projectOwnAmount"
        :plan-received="planReceived"
        @billing="openBillingFromMilestone"
        @add="openMilestoneForm()"
        @edit="(milestone) => openMilestoneForm(milestone)"
        @start="startMilestone"
        @progress="openMilestoneProgress"
        @command="onMilestoneCommand"
        @move="moveMilestone"
        @schedule="scheduleMilestones"
      />

      <ProjectDeliveryItemPanel v-if="isDeliver && projects[0]?.id" :project-id="projects[0]?.id" />

      <!-- 交付：收款节点 -->
      <section v-if="isDeliver && canContract" id="opp-section-collect-nodes" class="opp-section">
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

      <ProjectChangePanel
        v-if="isGroupTab('change')"
        :changes="changes"
        :project-id="projects[0]?.id"
        @add="(id) => changeFormRef.open('create', undefined, id)"
        @edit="(id) => changeFormRef.open('update', id)"
        @status="(row, status) => changeStatusRef.open(row, status)"
      />

      <ProjectAcceptancePanel
        v-if="isGroupTab('acceptance') && !isDeliver"
        :acceptances="acceptances"
      />

      <ProjectDeliveryPanel v-if="isGroupTab('project')" :projects="projects" />

      <ProjectReceivablePanel
        v-if="isGroupTab('receivable')"
        :receivable-plans="receivablePlans"
        :contract-name="contractName"
        @collection="(row, tab) => collectionRef.open(row, opportunityId, tab)"
        @edit="(id) => planFormRef.open('update', id)"
        @invoice="
          (row) =>
            invoiceFormRef.open('create', undefined, {
              receivablePlanId: row.id,
              contractId: row.contractId
            })
        "
        @instruction="(row, type) => openInstruction(row, type)"
        @chase="openChase"
      />

      <section v-if="isGroupTab('invoice')" id="opp-section-invoice" class="opp-section">
        <div class="opp-section__head">
          <span class="opp-section__title">开票 {{ invoices.length }}</span>
          <span class="opp-section__actions">
            <el-button
              v-if="canWriteFinance || canWriteCommercial"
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
            <template #default="scope">{{ scope.row.invoiceNo || '—' }}</template>
          </el-table-column>
          <el-table-column label="金额" align="right" min-width="110">
            <template #default="scope">{{ formatMoneyExact(scope.row.amount) }}</template>
          </el-table-column>
          <el-table-column label="开票日期" width="110">
            <template #default="scope">{{ scope.row.issuedDate || '—' }}</template>
          </el-table-column>
          <el-table-column label="状态" align="center" width="100">
            <template #default="scope">
              <dict-tag :type="DICT_TYPE.CHANNEL_INVOICE_STATUS" :value="scope.row.status" />
            </template>
          </el-table-column>
          <el-table-column label="操作" align="center" width="120">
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
              <el-button
                v-if="scope.row.status === 'issued'"
                v-hasPermi="['channel:invoice:void']"
                link
                type="warning"
                @click="redOffsetRef.open(scope.row)"
                >红冲</el-button
              >
            </template>
          </el-table-column>
        </el-table>
      </section>

      <!-- E-77：「收」页签头的收款进度环（只对能看合同金额的人显示） -->
      <ReceiptArc
        v-if="isGroupTab('receipt') && canContract"
        :contract="Number(amounts?.ownContractAmount ?? 0)"
        :invoiced="Number(amounts?.invoicedAmount ?? 0)"
        :received="Number(amounts?.receivedAmount ?? 0)"
      />
      <section v-if="isGroupTab('receipt')" id="opp-section-receipt" class="opp-section">
        <div class="opp-section__head">
          <span class="opp-section__title">到账/核销 {{ receipts.length }}</span>
          <span class="opp-section__actions">
            <el-button
              link
              type="primary"
              v-if="canWriteFinance || canWriteCommercial"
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
            <template #default="scope">{{ formatMoneyExact(scope.row.amount) }}</template>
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
            <template #default="scope">{{ formatMoneyExact(unallocated(scope.row)) }}</template>
          </el-table-column>
          <el-table-column label="操作" align="center" width="150">
            <template #default="scope">
              <el-button
                v-if="scope.row.status === 'draft' && (canWriteFinance || canWriteCommercial)"
                link
                type="success"
                v-hasPermi="['channel:receipt:confirm']"
                @click="handleConfirmReceipt(scope.row)"
              >
                确认到账
              </el-button>
              <el-button
                v-if="
                  scope.row.status === 'confirmed' &&
                  unallocated(scope.row) > 0 &&
                  (canWriteFinance || canWriteCommercial)
                "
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
              <template #default="scope">{{ formatMoneyExact(scope.row.amount) }}</template>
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
          v-if="opportunity?.id && canCostAccounting && checkPermi(['channel:payable:query'])"
          :opportunity-id="opportunity.id"
        />
      </section>

      <ProjectDevPanel
        v-if="isGroupTab('dev')"
        :is-group-tab="isGroupTab"
        :dev-repos="devRepos"
        :dev-summary="devSummary"
        :dev-recent-commits="devRecentCommits"
        :dev-issues="devIssues"
        :recent-actions="recentActions"
        :scope-summary="scopeSummary"
        @attach="openAttachRepos"
        @repo="openRepoDetail"
        @scope="scopeVisible = true"
      />
      <el-dialog v-model="attachReposVisible" title="挂仓库到这个商机" width="640px" append-to-body>
        <div v-if="suggestedRepos.length" class="mb-12px">
          <div class="dev-tab__block-title">可能属于这个商机的仓库</div>
          <div v-for="item in suggestedRepos" :key="item.repositoryId" class="dev-attach__suggest">
            <span>{{ item.repositoryName }}</span>
            <el-tag v-if="item.role" size="small">{{ item.role }}</el-tag>
            <span class="text-[var(--el-text-color-secondary)]">
              把握度
              {{
                item.confidence != null ? (Number(item.confidence) * 100).toFixed(0) + '%' : '规则'
              }}
            </span>
            <el-button size="small" type="primary" @click="attachSuggested(item)">一键挂</el-button>
          </div>
        </div>
        <el-input
          v-model="attachReposKeyword"
          placeholder="搜未挂项目的仓库"
          @keyup.enter="searchUnattachedRepos"
        >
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

      <DevRepositoryDrawer
        ref="repoDrawerRef"
        @changed="loadDev"
        @open-opportunity="onRepoOpenOpportunity"
      />

      <el-dialog v-model="scopeVisible" title="对照合同范围" width="760px" append-to-body>
        <el-table :data="scopeItems" size="small" max-height="420">
          <el-table-column label="清单项" min-width="200">
            <template #default="{ row }">
              <span v-if="row.module_name" class="dev-tab__muted">[{{ row.module_name }}] </span
              >{{ row.item_name }}
            </template>
          </el-table-column>
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag size="small" :type="scopeStatusTag(row.status)">{{
                scopeStatusLabel(row.status)
              }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="依据 / 说明" min-width="260">
            <template #default="{ row }">{{ row.evidence || row.note || '—' }}</template>
          </el-table-column>
        </el-table>
        <el-empty
          v-if="!scopeItems.length"
          description="还没有对照结果（需要有方案功能清单 + 深度分析）"
          :image-size="60"
        />
      </el-dialog>

      <!-- 四期：成本与利润（损益 + 谁干了多少），仅总控/财务/PM 可见 -->
      <template v-if="isGroupTab('profit')">
        <div v-if="!projectId && !loading" class="opp-section__empty">
          这一单还没有交付项目，所以还算不出成本与利润。先在上面「交付」里立个项，这里就有数了。
        </div>
        <ProjectPnlPanel v-if="projectId" :project-id="projectId" />
        <ProjectMemberSharePanel v-if="projectId" :project-id="projectId" />
      </template>

      <ProjectTimelinePanel
        v-if="isGroupTab('timeline')"
        :events="events"
        :user-name="userName"
        :party-name="partyName"
        :contract-name="contractName"
      />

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
    <ClueAdoptDialog ref="clueAdoptRef" @success="onClueAdopted" />
    <InvoiceUploadDrawer ref="invoiceUploadRef" @success="reload" />
    <ContractArchiveDrawer ref="contractArchiveRef" @success="reload" />
  </div>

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
  <PlanCollectionDrawer ref="collectionRef" @success="reload" />
  <InvoiceRedOffsetDrawer ref="redOffsetRef" @success="reload" />
  <!-- 二期：给财务下指令（通知开票 / 请查到账） -->
  <el-dialog
    v-model="instructionVisible"
    :title="instructionForm.type === 'issue_invoice' ? '通知财务开票' : '请财务查是否到账'"
    width="440px"
    append-to-body
  >
    <el-form label-position="top">
      <el-form-item label="项目">{{ opportunity?.name }}</el-form-item>
      <el-form-item label="应收期次">{{ instructionPlanLabel }}</el-form-item>
      <el-form-item
        :label="instructionForm.type === 'issue_invoice' ? '申请开票金额' : '报称到账金额'"
        required
      >
        <el-input v-model="instructionForm.amount" class="!w-220px"
          ><template #append>元</template></el-input
        >
      </el-form-item>
      <el-form-item label="补充说明">
        <el-input
          v-model="instructionForm.note"
          type="textarea"
          :rows="2"
          :placeholder="
            instructionForm.type === 'issue_invoice'
              ? '如：客户要求本周内开票'
              : '如：季总说刚打了 20 万到公户'
          "
        />
      </el-form-item>
    </el-form>
    <div class="text-12px text-[var(--el-text-color-secondary)]">
      财务在工作台处理完会自动回推结果，开票附件也会回到这里。
    </div>
    <template #footer>
      <el-button @click="instructionVisible = false">取消</el-button>
      <el-button type="primary" :loading="instructionSaving" @click="submitInstruction"
        >发给财务</el-button
      >
    </template>
  </el-dialog>

  <ChangeForm ref="changeFormRef" @success="reload" />
  <ChannelStatusDialog
    ref="changeStatusRef"
    title="处理项目变更"
    :dict-type="DICT_TYPE.CHANNEL_CHANGE_STATUS"
    :transitions="{
      draft: ['assessing'],
      assessing: ['pending_confirmation'],
      pending_confirmation: ['confirmed', 'rejected'],
      confirmed: ['implemented']
    }"
    :require-evidence-for="['confirmed']"
    :api="ChangeApi.changeChangeStatus"
    enable-change-settlement
    @success="reload"
  />
  <InvoiceForm ref="invoiceFormRef" @success="reload" />
  <ReceivableLedgerChaseDrawer ref="chaseDrawerRef" @log="onChaseLog" />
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
import ProjectReceivablePanel from '../project/detail/ProjectReceivablePanel.vue'
import ReceivableLedgerChaseDrawer from '../receivableledger/ReceivableLedgerChaseDrawer.vue'
import ProjectTimelinePanel from '../project/detail/ProjectTimelinePanel.vue'
import ProjectDeliveryPanel from '../project/detail/ProjectDeliveryPanel.vue'
import ProjectAcceptancePanel from '../project/detail/ProjectAcceptancePanel.vue'
import ProjectChangePanel from '../project/detail/ProjectChangePanel.vue'
import ProjectFollowUpPanel from '../project/detail/ProjectFollowUpPanel.vue'
import ProjectSolutionPanel from '../project/detail/ProjectSolutionPanel.vue'
import ProjectQuotePanel from '../project/detail/ProjectQuotePanel.vue'
import ProjectContractPanel from '../project/detail/ProjectContractPanel.vue'
import ProjectMilestonePanel from '../project/detail/ProjectMilestonePanel.vue'
import ProjectDevPanel from '../project/detail/ProjectDevPanel.vue'
import ProjectDeliveryItemPanel from '../project/detail/ProjectDeliveryItemPanel.vue'
import ProjectWinCardPanel from '../project/detail/ProjectWinCardPanel.vue'
import ProjectPnlPanel from '../project/detail/ProjectPnlPanel.vue'
import ProjectMemberSharePanel from '../project/detail/ProjectMemberSharePanel.vue'
import ReceiptArc from './ReceiptArc.vue'
import ChangeForm from '../change/ChangeForm.vue'
import PlanCollectionDrawer from '../project/detail/PlanCollectionDrawer.vue'
import InvoiceRedOffsetDrawer from '../invoice/InvoiceRedOffsetDrawer.vue'
import { useChannelPerm } from '../components/useChannelPerm'
import { useUserStore } from '@/store/modules/user'
import { DICT_TYPE } from '@/utils/dict'
import { dateTimeFormatter, formatAmount, formatDateTime, formatMoneyExact, formatWan, sumAmounts } from '../components/useChannelFormat'
import { OpportunityApi, Opportunity, OpportunityAmountSummary } from '@/api/channel/opportunity'
import { DevRepositoryApi } from '@/api/channel/devrepository'
import DevRepositoryDrawer from '../devrepository/DevRepositoryDrawer.vue'
import { DevRunLogApi } from '@/api/channel/devrunlog'
import EvidenceDialog from '../debt/EvidenceDialog.vue'
import InvoiceUploadDrawer from '../components/InvoiceUploadDrawer.vue'
import ContractArchiveDrawer from '../components/ContractArchiveDrawer.vue'
import { checkPermi } from '@/utils/permission'
import { FinanceInstructionApi } from '@/api/channel/financeinstruction'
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
import {
  useAgentContext,
  CHANNEL_DATA_CHANGED,
  CHANNEL_DATA_VIEW,
  matchesChannelData
} from '../components/agent/useAgentContext'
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
import OppOverviewMoney from './components/OppOverviewMoney.vue'
import { scopeStatusLabel, scopeStatusTag, toDate, md } from './opportunityDetailHelpers'

defineOptions({ name: 'ChannelOpportunityDetailDrawer' })

const { canSecret, canPresales, canContract, canCostAccounting } = useChannelPerm()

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

/** 13 个页签按业务链路收成 6 组：概览 / 谈 / 签 / 交付 / 收 / 记录 */
/**
 * 四期 §5.1：分组按「最小挪位」重组。
 *  - 概览组保留（参与方 / 缺价补录入口都在这一段里，删掉就等于把这些功能弄丢了）；
 *  - 拿单卡只挂在「谈」组顶部；「成本与利润」独立成组；
 *  - 无售前权的人（PM / 实施 / 研发）不显示「谈」组，需求只读挂到「交付」组。
 */
const GROUPS = computed(() => {
  const presales = canPresales.value
  return [
    { key: 'overview', label: '概览', tabs: ['overview'] },
    {
      key: 'talk',
      label: '谈',
      tabs: presales ? ['followup', 'requirement', 'solution', 'quote'] : []
    },
    { key: 'sign', label: '签', tabs: ['contract'] },
    // 交付：项目主体 / 变更 / 验收 + 只读需求（无售前权的人在这里看）
    {
      key: 'deliver',
      label: '交付',
      tabs: presales
        ? ['project', 'change', 'acceptance']
        : ['requirement', 'project', 'change', 'acceptance']
    },
    { key: 'collect', label: '收', tabs: ['receivable', 'invoice', 'receipt'] },
    { key: 'profit', label: '成本与利润', tabs: ['profit'] },
    { key: 'record', label: '记录', tabs: ['timeline', 'dev'] }
  ]
})
/** 每组上次看的子页签，切回来时还在原处 */
const lastSub = reactive<Record<string, string>>({})
const visibleGroups = computed(() =>
  GROUPS.value
    .map((group) => ({
      ...group,
      tabs: group.tabs.filter((tab) => {
        if (tab === 'overview') {
          return (
            checkPermi(['channel:opportunity-party:query']) ||
            canContract.value ||
            canPresales.value ||
            canSecret.value
          )
        }
        if (['followup', 'solution', 'quote'].includes(tab)) return canPresales.value
        if (['contract', 'receivable', 'invoice', 'receipt'].includes(tab)) return canContract.value
        if (tab === 'assistant') return checkPermi(['channel:assistant:query'])
        if (tab === 'timeline') return checkPermi(['channel:event:query'])
        if (tab === 'dev') return checkPermi(['channel:project-dev:query'])
        if (tab === 'profit') {
          // 四期修复：原来用全局角色 isProjectManager（有 PM 角色就算），
          // 于是「挂着 PM 角色、但这一单 PM 是别人」的员工也能点开，一调 /project/pnl 就 403。
          // 改为：总控 / 财务，或「本项目」的交付负责人。
          return canSecret.value || canCostAccounting.value || isCurrentProjectOwner.value
        }
        if (tab === 'acceptance') return checkPermi(['channel:acceptance:query'])
        if (tab === 'requirement') return checkPermi(['channel:requirement:query'])
        if (tab === 'change') return checkPermi(['channel:change:query'])
        return true
      })
    }))
    .filter((group) => group.tabs.length > 0)
    .filter((group) => {
      // 四期（W-7）：按「本单关系」收口。纯交付协助（DELIVERY_ONLY）只能看交付与记录；
      // 只有财务关系的人看「收」与「成本与利润」。商务关系不受影响。
      if (opportunity.value?.relation === 'DELIVERY_ONLY') {
        return ['deliver', 'record'].includes(group.key)
      }
      if (opportunity.value?.relation === 'FINANCE') {
        return ['collect', 'profit', 'record'].includes(group.key)
      }
      return true
    })
)
/**
 * 四期：当前登录人是不是「这一单」的交付负责人。
 *
 * <p>与全局 PM 角色无关——兼职人员挂着 PM 角色、但当前项目 PM 是别人时，不该看到成本与利润。
 */
const userStore = useUserStore()
const router = useRouter()
const currentUserId = computed(() => Number(userStore.user?.id ?? 0))
const isCurrentProjectOwner = computed(() =>
  projects.value.some((project) => Number(project.ownerUserId) === currentUserId.value)
)

const currentGroup = computed(
  () =>
    visibleGroups.value.find((group) => group.tabs.includes(activeTab.value)) ??
    visibleGroups.value[0]
)
/** 当前分组是否包含某个小节：分组内的小节一页往下排，靠它决定哪些小节渲染 */
const isGroupTab = (tab: string) => currentGroup.value.tabs.includes(tab)
/** 交付分组：里程碑与收款节点只在这一组里展示 */
const isDeliver = computed(() => currentGroup.value.key === 'deliver')
const activeGroup = computed({
  get: () => currentGroup.value.key,
  set: (key: string) => {
    const group = visibleGroups.value.find((g) => g.key === key) ?? visibleGroups.value[0]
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
    if (key === 'record' && checkPermi(['channel:project-dev:query'])) loadDev()
    if (key === 'deliver') {
      loadTemplateName()
      loadMilestones()
    }
  }
)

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
  suggestedRepos.value =
    (await DevRepositoryApi.suggestedFor(opportunityId.value!).catch(() => [])) ?? []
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
    (row: any) =>
      !row.projectName && (row.matchStatus === 'pending' || row.matchStatus === 'unanalyzed')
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
      (row: any) =>
        !row.projectName && (row.matchStatus === 'pending' || row.matchStatus === 'unanalyzed')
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
  notifyDevChanged()
}
const attachSuggested = async (item: any) => {
  await DevRepositoryApi.attach({
    repositoryIds: [item.repositoryId],
    candidateType: 'opportunity',
    candidateId: opportunityId.value!
  })
  message.success('已挂上')
  suggestedRepos.value = suggestedRepos.value.filter(
    (row) => row.repositoryId !== item.repositoryId
  )
  await loadDev()
  notifyDevChanged()
}

/**
 * 挂上仓库后只需要通知「这一单的研发块」刷新：
 * 原来发一个不带范围的全量变更事件，本页自己的监听会因此重拉整条商机（十几个接口）。
 */
const notifyDevChanged = () => {
  const id = opportunityId.value
  window.dispatchEvent(
    new CustomEvent(CHANNEL_DATA_CHANGED, {
      detail: id ? { opportunityId: id, view: CHANNEL_DATA_VIEW.dev, id } : undefined
    })
  )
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
  const page = await DevRunLogApi.page({
    pageNo: 1,
    pageSize: 5,
    opportunityId: opportunityId.value
  }).catch(() => undefined)
  recentActions.value = page?.list ?? []
}
const scopeVisible = ref(false)
const scopeItems = ref<any[]>([])
const scopeSummary = ref<Record<string, number>>()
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

const { setOpportunity: setAgentOpportunity } = useAgentContext()
/** 设为/取消按年合同：设为按年时确认到期日（提醒按到期日前生成）和年费 */
const toggleAnnual = async (row: Contract) => {
  if (row.annual) {
    await message.dangerConfirm(
      '取消后不再提醒续签，合同金额和其它信息不受影响，操作会记入系统日志。',
      {
        title: `取消「${row.name}」的按年标记？`,
        action: '取消标记'
      }
    )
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

/** 「更多」里的次要操作（价格与凭证 / 分享） */
const onActionCommand = (command: string) => {
  if (command === 'price') openPriceEvidence()
}
/** 打开合并后的「价格与凭证」抽屉（概览缺价格提示条也走这里） */
const openPriceEvidence = () => {
  evidenceRef.value?.open(opportunity.value?.id, opportunity.value?.name)
}

/** 二期：给财务下指令（通知开票 / 请查到账），财务在工作台处理完自动回推 */
const instructionVisible = ref(false)
const instructionSaving = ref(false)
const instructionForm = reactive<{
  type: 'issue_invoice' | 'check_receipt'
  planId?: number
  contractId?: number
  amount: number
  note: string
}>({ type: 'issue_invoice', amount: 0, note: '' })
const instructionPlanLabel = ref('')

const openInstruction = (row: ReceivablePlan, type: 'issue_invoice' | 'check_receipt') => {
  const remaining = Math.max(0, Number(row.amount ?? 0) - Number(row.invoicedAmount ?? 0))
  Object.assign(instructionForm, {
    type,
    planId: row.id,
    contractId: row.contractId,
    amount: remaining || Number(row.amount ?? 0),
    note: ''
  })
  instructionPlanLabel.value = `第 ${row.installmentNo} 期 ${row.name ?? ''}`
  instructionVisible.value = true
}

const submitInstruction = async () => {
  if (!opportunity.value?.id || !instructionForm.contractId) {
    message.warning('缺少合同信息，请刷新后重试')
    return
  }
  const amount = Number(String(instructionForm.amount).replace(/,/g, ''))
  if (Number.isNaN(amount) || amount <= 0) {
    message.warning('请填写本次金额')
    return
  }
  instructionSaving.value = true
  try {
    await FinanceInstructionApi.create({
      instructionType: instructionForm.type,
      opportunityId: opportunity.value.id,
      contractId: instructionForm.contractId,
      receivablePlanId: instructionForm.planId,
      requestedAmount: amount,
      requesterNote: instructionForm.note || null
    })
    message.success(instructionForm.type === 'issue_invoice' ? '已通知财务开票' : '已请财务查账')
    instructionVisible.value = false
  } finally {
    instructionSaving.value = false
  }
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
/** E-30：上下游对照里点任一侧，去合同台账按这一单筛 */
const openContractLedger = () => {
  // 合同台账已收进「台账明细 › 合同与交付 › 合同」，旧 /channel/contract 路径已无路由
  router.push({
    path: '/channel/ledger-detail/contract',
    query: { opportunityId: String(opportunity.value?.id ?? '') }
  })
}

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

const opportunityId = computed(() => opportunity.value?.id)
const followUpFormRef = ref()

// E-61：哪几条跟进已经生成过待办（只在本页会话里记，刷新后重新点也会因幂等只生成一条）
const followUpTaskIds = ref<number[]>([])
const followUpTaskBusy = ref<number>()
const toFollowUpTask = async (id: number) => {
  followUpTaskBusy.value = id
  try {
    const taskId = await FollowUpApi.toTask(id)
    if (taskId) {
      followUpTaskIds.value = [...followUpTaskIds.value, id]
      message.success('已生成待办，按计划日期提醒你')
    } else {
      message.info('这条跟进没有下一步，先补一句再生成')
    }
  } finally {
    followUpTaskBusy.value = undefined
  }
}
const collectionRef = ref()
const changeFormRef = ref()
const changeStatusRef = ref()
const redOffsetRef = ref()
const requirementFormRef = ref()
const solutionFormRef = ref()
const quoteFormRef = ref()
const contractFormRef = ref()
const contractStatusRef = ref()
const contractPartyRef = ref()
const planFormRef = ref()
const chaseDrawerRef = ref()
/** 项目详情「收」面板行尾一键催办：按合同生成话术，商务也能用（不依赖左栏财务菜单） */
const openChase = (row: ReceivablePlan) => {
  if (!row.contractId) return
  chasePlan.value = row
  // 催完能顺手记一笔：打开同一期的催收抽屉，由那个弹层负责落库
  chaseDrawerRef.value?.setLogEnabled?.(true)
  chaseDrawerRef.value?.open(row.contractId, opportunity.value?.name)
}
/** 「催完记一笔」落到哪一期：从「收」面板点进来时就在这里 */
const chasePlan = ref<ReceivablePlan>()
const onChaseLog = () => {
  if (chasePlan.value) collectionRef.value?.open(chasePlan.value, opportunityId)
}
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

/**
 * E-67：里程碑验收通过后「去开票」——直接打开开票表单，带上这单已签的本方合同与第一条未开满的期次，
 * 财务/商务不用再自己找合同、找期次。
 */
const openBillingFromMilestone = () => {
  const plan = projectReceivablePlans.value.find(
    (item) =>
      item.status === 'active' && Number(item.invoicedAmount ?? 0) < Number(item.amount ?? 0)
  )
  if (!plan) return
  invoiceFormRef.value?.open('create', undefined, {
    receivablePlanId: plan.id,
    contractId: plan.contractId
  })
}

/** 子操作成功后刷新详情，并通知列表页刷新 */
const reload = async () => {
  await handleOpen()
  emit('changed')
}

/** ===== 里程碑与收款节点（交付组，样稿 ⑨） ===== */
/** 里程碑模板名（页面显示「模板：xxx」），取默认模板 */
const templateName = ref('')
const loadTemplateName = async () => {
  if (templateName.value || !checkPermi(['channel:acceptance:query'])) return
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
  if (!id || !checkPermi(['channel:acceptance:query'])) {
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

/** 毛利计算已随报价段拆到 ProjectQuotePanel */

/** 到账未核销余额 */
const unallocated = (receipt: Receipt) => {
  const used = allocations.value
    .filter((item) => item.receiptId === receipt.id && item.status === 'active')
    .reduce((sum, item) => sum + Math.round(Number(item.amount ?? 0) * 100), 0)
  return Math.max(0, Math.round(Number(receipt.amount ?? 0) * 100) - used) / 100
}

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
  // 按分累加：几笔带小数的签约扣费加起来出现 0.01 尾差，会把「刚好抵平」算成还欠一点点
  const contractFee = sumAmounts(
    projectFees.value.filter((item) => item.deductMode === 'contract').map((item) => item.amount)
  )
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
    fee: sumAmounts(projectFees.value.map((item) => item.amount))
  }
})
/**
 * 九期 Phase 4：行级许可位收口（一人多职防串单）。
 *
 * <p>后端 `ChannelPriceMasker.maskFor` 下发两个字段：
 *   - `relation`：本单有效关系 COMMERCIAL / FINANCE / DELIVERY_ONLY；
 *   - `canEditCommercial`：本单商务资料能不能改（只有 COMMERCIAL 且有售前/底账能力才为 true）。
 *
 * <p>写操作的后端守卫是 `ChannelBusinessGuard.lockOpportunity`（按关系判写权限），
 * 所以按钮显隐一律「全局权限位 × 本单关系」，缺一把就不渲染 ——
 * 不做「亮着按钮点下去才 403」的死按钮，也不做互斥分支（能力取并集）。
 */
/** 本单商务资料能不能改（行级许可位：只有 COMMERCIAL 且写守卫放行才为 true，read 协作者为 false） */
const canEditCommercial = computed(() => opportunity.value?.canEditCommercial === true)
/**
 * 能不能写这一单的商务类操作（记跟进 / 登记到账）。
 *
 * <p>F-13：优先用后端下发的行级「可写」位（`canWriteCommercial`，已与写守卫一致，read 协作者为 false）；
 * 老后端没有该字段时退回 `canEditCommercial`（同样按本单写权限算）。绝不只看「不是 DELIVERY_ONLY」——
 * 否则 read 协作者会亮出写按钮、点下去 403。
 */
const canWriteCommercial = computed(() => {
  const backend = (opportunity.value as any)?.canWriteCommercial
  if (typeof backend === 'boolean') {
    return backend
  }
  return canEditCommercial.value
})
/**
 * P1#4：纯财务的行级「可做财务写操作」许可位（后端 canWriteFinance：已签/终止合同或 pending 指令）。
 * 与 relation 无关，直接读后端下发位，避免用 relation==='FINANCE' 点亮死按钮。
 */
const canWriteFinance = computed(() => (opportunity.value as any)?.canWriteFinance === true)
/**
 * 能不能「登记到账」：商务可写，或纯财务可做财务写。纯交付协助 / read 协作者都不亮。
 */
const canRegisterReceipt = computed(
  () =>
    (canWriteCommercial.value || canWriteFinance.value) && checkPermi(['channel:receipt:create'])
)
/**
 * 能不能开「价格与凭证」抽屉：抽屉打开时会同时打三个接口
 * （商机详情 / 凭证列表 `channel:debt:query` / 保存价格 `channel:opportunity:update`），
 * 三把权限缺一把就是 403，所以这里取交集，不取并集。
 */
const canFixPrice = computed(
  () =>
    canEditCommercial.value &&
    checkPermi(['channel:opportunity:update']) &&
    checkPermi(['channel:debt:query'])
)
/**
 * 「补欠款起算日」是账务补数，走的是商机更新接口（同样要 `lockOpportunity`），
 * 所以它和补价格共用同一把行级许可位。
 */
const canFixDebtSince = computed(
  () => canEditCommercial.value && checkPermi(['channel:opportunity:update'])
)
/** 回款通道文案：经某某回款 / 结算方式；两者都没有就留空 */
const collectionText = computed(() => {
  if (opportunity.value?.collectionPartyId) {
    return `经${partyName(opportunity.value.collectionPartyId)}`
  }
  return settlementLabel(opportunity.value?.settlementMethod) || ''
})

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

/**
 * 四期（W-4）：请求序号。
 *
 * <p>详情页会并发拉十几个接口，还要按项目 / 合同 / 到账再串几轮。
 * 用户点「上一个/下一个」切到别的商机时，旧商机的慢请求返回后会把新商机的数据覆盖掉——
 * 标题是 B，金额和页签却是 A。每次加载递增序号，返回时不是最新一次就整体丢弃。
 */
let openSeq = 0

const handleOpen = async () => {
  const id = opportunity.value?.id
  if (!id) return
  const seq = ++openSeq
  loading.value = true
  try {
    await Promise.all([
      loadUsers(),
      checkPermi(['channel:party:query']) && loadParties(),
      canContract.value && loadContracts()
    ])
    amounts.value = undefined
    OpportunityApi.getAmountSummary(id)
      .then((data) => {
        if (seq === openSeq) amounts.value = data
      })
      .catch(() => {
        if (seq === openSeq) amounts.value = undefined
      })
    projectFees.value = []
    if (canSecret.value)
      DebtApi.fees({ opportunityId: id })
        .then((data) => {
          if (seq === openSeq) projectFees.value = data
        })
        .catch(() => {
          if (seq === openSeq) projectFees.value = []
        })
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
      checkPermi(['channel:opportunity-party:query'])
        ? pageAll(OpportunityPartyApi.getOpportunityPartyPage, { opportunityId: id })
        : Promise.resolve([]),
      checkPermi(['channel:opportunity-member:query'])
        ? pageAll(OpportunityMemberApi.getOpportunityMemberPage, { opportunityId: id })
        : Promise.resolve([]),
      checkPermi(['channel:follow-up:query'])
        ? pageAll(FollowUpApi.getFollowUpPage, { opportunityId: id })
        : Promise.resolve([]),
      checkPermi(['channel:requirement:query'])
        ? pageAll(RequirementApi.getRequirementPage, { opportunityId: id })
        : Promise.resolve([]),
      checkPermi(['channel:solution-version:query'])
        ? pageAll(SolutionVersionApi.getSolutionVersionPage, { opportunityId: id })
        : Promise.resolve([]),
      checkPermi(['channel:quote-version:query'])
        ? pageAll(QuoteVersionApi.getQuoteVersionPage, { opportunityId: id })
        : Promise.resolve([]),
      checkPermi(['channel:contract:query'])
        ? pageAll(ContractApi.getContractPage, { opportunityId: id })
        : Promise.resolve([]),
      pageAll(ProjectApi.getProjectPage, { opportunityId: id }),
      checkPermi(['channel:receipt:query'])
        ? pageAll(ReceiptApi.getReceiptPage, { opportunityId: id })
        : Promise.resolve([]),
      checkPermi(['channel:event:query'])
        ? pageAll(EventApi.getEventPage, { opportunityId: id })
        : Promise.resolve([]),
      checkPermi(['channel:invoice:query'])
        ? pageAll(InvoiceApi.getInvoicePage, { opportunityId: id })
        : Promise.resolve([])
    ])
    if (seq !== openSeq) return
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
      projectIds.map((projectId) =>
        checkPermi(['channel:change:query'])
          ? pageAll(ChangeApi.getChangePage, { projectId })
          : Promise.resolve([])
      )
    )
    if (seq !== openSeq) return
    changes.value = changePages.flat()
    // 里程碑按项目整组取（listByProject 已按 sortNo 排好），不再走分页
    const firstProjectId = projectIds[0]
    acceptances.value =
      firstProjectId && checkPermi(['channel:acceptance:query'])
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
    if (seq !== openSeq) return
    receivablePlans.value = planPages.flat()

    const receiptIds = (receiptList as Receipt[]).map((receipt) => receipt.id).filter(Boolean)
    const allocationPages = await Promise.all(
      receiptIds.map((receiptId) =>
        pageAll(ReceiptAllocationApi.getReceiptAllocationPage, { receiptId })
      )
    )
    if (seq !== openSeq) return
    allocations.value = allocationPages.flat()

    events.value = [...events.value].sort(
      (a, b) => (toDate(b.occurredTime)?.getTime() ?? 0) - (toDate(a.occurredTime)?.getTime() ?? 0)
    )
    if (isDeliver.value) loadTemplateName()
  } finally {
    // 只有最新一次加载才有权关掉 loading，避免旧的请求把新加载的转圈关掉
    if (seq === openSeq) {
      loading.value = false
    }
  }
}

/** 助手执行写操作后，如果涉及当前商机则刷新详情 */
const onChannelChanged = (event: globalThis.Event) => {
  const detail = (event as CustomEvent).detail
  if (!props.inline) return
  const id = opportunity.value?.id
  // 本页自己挂过仓库 / 采纳过提醒：那一块已经就地刷过，不再重拉整条商机（十几个接口）
  if (
    matchesChannelData(detail, CHANNEL_DATA_VIEW.dev, id) ||
    matchesChannelData(detail, CHANNEL_DATA_VIEW.clue, id)
  ) {
    return
  }
  if (!detail?.opportunityId || detail.opportunityId === id) {
    handleOpen()
  }
}
onMounted(() => window.addEventListener(CHANNEL_DATA_CHANGED, onChannelChanged))
onUnmounted(() => window.removeEventListener(CHANNEL_DATA_CHANGED, onChannelChanged))

/**
 * inline 模式下正在进行的取数。
 *
 * <p>深链带 action（从项目看板点「记跟进」直接跳进来）时，open() 会先于这里落定被调用；
 * 若不等它，canWriteCommercial 还是初始的 false，表单就永远弹不出来。
 */
let inlineLoading: Promise<void> | undefined

/** inline 模式（项目详情整页）：给了 opportunityId 就自己取数 */
const loadInline = (id: number) => {
  opportunity.value = { id } as Opportunity
  activeTab.value = 'overview'
  activeGroup.value = 'overview'
  loadClues(id)
  inlineLoading = nextTick().then(() => handleOpen())
  return inlineLoading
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

const open = async (_row: Opportunity, tab?: string, action?: 'followup' | 'receipt') => {
  // 深链带 action 时 open() 可能早于 inline 取数落定，先等这一轮取完再判行级许可位
  if (inlineLoading) await inlineLoading.catch(() => undefined)
  if (tab && visibleGroups.value.some((group) => group.tabs.includes(tab))) jumpTo(tab)
  await nextTick()
  // 行级许可位：跨单 DELIVERY_ONLY 不出写操作入口（后端 lockOpportunity 会 403）
  if (!canWriteCommercial.value) return
  if (action === 'followup' && checkPermi(['channel:follow-up:create'])) {
    followUpFormRef.value?.open('create', undefined, opportunityId.value)
  } else if (action === 'receipt' && checkPermi(['channel:receipt:create'])) {
    receiptFormRef.value?.open('create', undefined, { opportunityId: opportunityId.value })
  }
}
/** P-06：项目详情抬头借这组方法，把「记跟进 / 登记到账 / 价格与凭证」放在标题行 */
defineExpose({
  open,
  /** 行级许可位：能不能写这一单的商务资料（跨单交付成员为 false） */
  canEditCommercial,
  canFixPrice,
  openFollowUp: () =>
    canWriteCommercial.value && checkPermi(['channel:follow-up:create'])
      ? followUpFormRef.value?.open('create', undefined, opportunityId.value)
      : undefined,
  openReceipt: () =>
    canRegisterReceipt.value
      ? receiptFormRef.value?.open('create', undefined, { opportunityId: opportunityId.value })
      : undefined,
  openPriceEvidence: () => canFixPrice.value && openPriceEvidence()
})
</script>

<style scoped src="../project/detail/section.css"></style>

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

.opp-section__sub {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.opp-muted {
  font-size: 13px;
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

/* 确认报价条：去掉灰底卡，改成「标题 + 1px 细分割线」的一行 */
.opp-quote {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 16px;
  margin-bottom: 12px;
  padding: 8px 0;
  font-size: 13px;
  color: var(--el-text-color-regular);
  border-top: 1px solid var(--el-border-color-lighter);
  font-variant-numeric: tabular-nums;
}

.opp-quote__title {
  font-weight: 600;
  color: var(--el-text-color-primary);
}

/* 「欠款还没起算」提示条：一行文字 + 一个可点的动作，不套描边卡 */
.opp-missing-hint {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 10px;
  align-items: baseline;
  margin-bottom: 12px;
  padding: 8px 0;
  font-size: 13px;
  color: var(--el-text-color-regular);
  border-top: 1px solid var(--el-border-color-lighter);
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.opp-missing-hint__why {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

/* 成本与利润：还没立项时给一句话说明，不留整块空白 */
.opp-section__empty {
  padding: 20px 14px;
  font-size: 13px;
  line-height: 1.6;
  color: var(--el-text-color-secondary);
  border: 1px dashed var(--el-border-color-lighter);
  border-radius: 8px;
}
</style>

<!--
  九期 Phase 4：liquid 模式收口（classic 老版零污染）。
  这一段故意不用 scoped：本组件 inline 嵌在项目详情里，Element Plus 内部节点拿不到 scope 属性，
  用 :global() 包裹整条选择器反而会被拆成「前半全局 + 后半带 scope」而失效。
  所有选择器都带本组件专属的 .opp- 前缀或 html[data-ui-edition='liquid'] 根，不会串到别处。
-->
<style>
html[data-ui-edition='liquid'] .opp-inline .opp-section__head {
  padding-bottom: 6px;
  border-bottom: 1px solid var(--line);
}

html[data-ui-edition='liquid'] .opp-inline .opp-section__title {
  font-size: 13px;
  font-weight: 600;
  color: var(--tx);
}

html[data-ui-edition='liquid'] .opp-inline .opp-section__sub,
html[data-ui-edition='liquid'] .opp-inline .opp-muted,
html[data-ui-edition='liquid'] .opp-inline .opp-groups__count {
  color: var(--tx3);
}

html[data-ui-edition='liquid'] .opp-inline .opp-quote {
  color: var(--tx2);
  border-top: 1px solid var(--line);
}

html[data-ui-edition='liquid'] .opp-inline .opp-quote__title {
  color: var(--tx);
}

html[data-ui-edition='liquid'] .opp-inline .opp-missing-hint {
  color: var(--tx);
  border-top: 1px solid var(--line);
  border-bottom: 1px solid var(--line);
}

html[data-ui-edition='liquid'] .opp-inline .opp-missing-hint__why {
  color: var(--tx3);
}

/* 业务链路六步：去掉描边卡，改成「序号点 + 文字」+ 格间 1px 竖切线 */
html[data-ui-edition='liquid'] .opp-inline .chain-steps {
  gap: 0;
}

html[data-ui-edition='liquid'] .opp-inline .chain-steps__item {
  padding: 8px 14px;
  background: transparent;
  border: 0;
  border-left: 1px solid var(--line);
  border-radius: 0;
  transition: background-color 0.16s ease;
}

html[data-ui-edition='liquid'] .opp-inline .chain-steps__item:first-child {
  padding-left: 0;
  border-left: 0;
}

html[data-ui-edition='liquid'] .opp-inline .chain-steps__item:hover {
  background: var(--hov);
}

html[data-ui-edition='liquid'] .opp-inline .chain-steps__title {
  color: var(--tx);
}

html[data-ui-edition='liquid'] .opp-inline .chain-steps__hint {
  color: var(--tx3);
}

/* 序号点：单色炭黑实心 = 已完成，描边 = 未开始；只在语义需要时用色 */
html[data-ui-edition='liquid'] .opp-inline .chain-steps__dot {
  color: var(--tx3);
  background: transparent;
  box-shadow: inset 0 0 0 1px var(--line2);
}

html[data-ui-edition='liquid'] .opp-inline .chain-steps__item.is-done .chain-steps__dot,
html[data-ui-edition='liquid'] .opp-inline .chain-steps__item.is-doing .chain-steps__dot {
  color: var(--ink-ctl-tx);
  background: var(--ink-ctl);
  box-shadow: none;
}

html[data-ui-edition='liquid'] .opp-inline .chain-steps__item.is-doing {
  background: transparent;
}

html[data-ui-edition='liquid'] .opp-inline .chain-steps__item.is-lost .chain-steps__dot {
  color: var(--bad);
  background: var(--bad-s);
  box-shadow: none;
}

/* 收款节点：行与行之间只留 1px 细分割线，金额等宽右对齐 */
html[data-ui-edition='liquid'] .opp-inline .collect-node {
  border-bottom: 1px solid var(--line);
}

html[data-ui-edition='liquid'] .opp-inline .collect-node__no,
html[data-ui-edition='liquid'] .opp-inline .collect-node__status {
  color: var(--tx3);
}

html[data-ui-edition='liquid'] .opp-inline .collect-node__trigger,
html[data-ui-edition='liquid'] .opp-inline .collect-node__amount {
  color: var(--tx);
}

html[data-ui-edition='liquid'] .opp-inline .collect-node__status.is-done {
  color: var(--ok);
}

/* 字段表：label 不再用灰底块，改成无底色 + 1px 细线 */
html[data-ui-edition='liquid'] .opp-inline .el-descriptions__body {
  background: transparent;
}

html[data-ui-edition='liquid'] .opp-inline .el-descriptions__cell {
  border-color: var(--line);
}

html[data-ui-edition='liquid'] .opp-inline .el-descriptions__label {
  color: var(--tx3);
  background: transparent;
}

html[data-ui-edition='liquid'] .opp-inline .el-descriptions__content {
  color: var(--tx);
}

/* 分组小标题（参与方 / 核销记录）：去背景块，改成三级灰小标题 */
html[data-ui-edition='liquid'] .opp-inline .el-divider {
  border-top-color: var(--line);
}

html[data-ui-edition='liquid'] .opp-inline .el-divider__text {
  color: var(--tx3);
  background: transparent;
}

/* AI 助手段：说明文字走三级灰 */
html[data-ui-edition='liquid'] .opp-inline .ai-sub {
  color: var(--tx2);
}

html[data-ui-edition='liquid'] .opp-inline .ai-highlights li {
  color: var(--tx);
}

/* 跟进时间线（ProjectFollowUpPanel）：层级强化 + 单色微标 */
html[data-ui-edition='liquid'] .opp-inline .fu-next__done {
  color: var(--ok);
  background: var(--ok-s);
  border-radius: 999px;
}

html[data-ui-edition='liquid'] .opp-inline .fu-next__when {
  color: var(--tx3);
}

/* 统一时间线（ProjectTimelinePanel）：轴线收成 1px，节点与卡片去描边白卡 */
html[data-ui-edition='liquid'] .opp-inline .tl-filter {
  color: var(--tx2);
  background: transparent;
  border: 1px solid var(--line2);
  border-radius: 999px;
}

html[data-ui-edition='liquid'] .opp-inline .tl-filter.is-active {
  font-weight: 600;
  color: var(--ink-ctl-tx);
  background: var(--ink-ctl);
  border-color: var(--ink-ctl);
}

html[data-ui-edition='liquid'] .opp-inline .tl-date {
  color: var(--tx3);
}

html[data-ui-edition='liquid'] .opp-inline .tl-time {
  color: var(--tx3);
}

html[data-ui-edition='liquid'] .opp-inline .tl-axis::before {
  width: 1px;
  background: var(--line2);
}

/* 节点：单色炭黑实心（默认），只在语义需要时用色；外圈换成底纸色不露白边 */
html[data-ui-edition='liquid'] .opp-inline .tl-node {
  color: var(--ink-ctl-tx);
  background: var(--ink-ctl);
  box-shadow: 0 0 0 3px var(--bg1);
}

html[data-ui-edition='liquid'] .opp-inline .tl-node.is-success {
  background: var(--ok);
}

html[data-ui-edition='liquid'] .opp-inline .tl-node.is-warning {
  background: var(--warn);
}

html[data-ui-edition='liquid'] .opp-inline .tl-node.is-danger {
  background: var(--bad);
}

/* 时间线条目：零描边白卡，改成「标题行 + 1px 细分割线」；每天第一行不出线 */
html[data-ui-edition='liquid'] .opp-inline .tl-card {
  margin-bottom: 0;
  padding: 10px 0;
  background: transparent;
  border: 0;
  border-top: 1px solid var(--line);
  border-radius: 0;
}

html[data-ui-edition='liquid'] .opp-inline .tl-date + .tl-row .tl-card {
  border-top: 0;
}

html[data-ui-edition='liquid'] .opp-inline .tl-summary {
  color: var(--tx);
}

html[data-ui-edition='liquid'] .opp-inline .tl-count {
  color: var(--tx3);
  background: var(--ink-ctl-s);
  border-radius: 999px;
}

html[data-ui-edition='liquid'] .opp-inline .tl-state-label,
html[data-ui-edition='liquid'] .opp-inline .tl-from,
html[data-ui-edition='liquid'] .opp-inline .tl-arrow,
html[data-ui-edition='liquid'] .opp-inline .tl-meta {
  color: var(--tx3);
}

html[data-ui-edition='liquid'] .opp-inline .tl-to {
  color: var(--tx);
}

html[data-ui-edition='liquid'] .opp-inline .tl-target {
  color: var(--tx2);
  background: var(--ink-ctl-s);
  border-radius: 999px;
}

html[data-ui-edition='liquid'] .opp-inline .tl-avatar {
  color: var(--ink-ctl-tx);
  background: var(--ink-ctl);
}

/* ------------------------------------------------------------------ */
/* 九期 Phase 4 补充：抽屉/弹层外框与内部面板玻璃化收口                  */
/*   本组件挂的 el-dialog / Drawer 均 append-to-body，外框由           */
/*   element-bridge.scss 第 9 节统一接管（--pop-glass-bg + blur + 圆角， */
/*   全部 !important），这里只收内部面板与控件的单色化：                 */
/*   1. 页签组标题计数、分段快筛与行内小按钮不刷死白/死黑实底；          */
/*   2. 字段表 border 模式的 label 格不继承 Element 灰底；               */
/*   3. 主操作按钮统一单色炭黑（bridge 第 8 节已管 body 级，这里兜底      */
/*      scoped 里 size=small 的默认按钮，保持玻璃上半透明压印）。          */
/* ------------------------------------------------------------------ */
html[data-ui-edition='liquid']
  .opp-inline
  .opp-actions
  .el-button--default:not(.is-link):not(.is-text) {
  color: var(--tx);
  background: var(--ink-ctl-s);
  border-color: transparent;
  box-shadow: none;
}

html[data-ui-edition='liquid']
  .opp-inline
  .opp-actions
  .el-button--default:not(.is-link):not(.is-text):hover {
  color: var(--tx);
  background: var(--ink-ctl-s2);
  border-color: transparent;
}

html[data-ui-edition='liquid']
  .opp-inline
  .opp-section__actions
  .el-button--default:not(.is-link):not(.is-text) {
  color: var(--tx);
  background: var(--ink-ctl-s);
  border-color: transparent;
  box-shadow: none;
}

html[data-ui-edition='liquid']
  .opp-inline
  .opp-section__actions
  .el-button--default:not(.is-link):not(.is-text):hover {
  color: var(--tx);
  background: var(--ink-ctl-s2);
  border-color: transparent;
}

/* border 描述表：label 格只留 1px 细线，不刷 Element 灰底（classic 零污染） */
html[data-ui-edition='liquid'] .opp-inline .el-descriptions__label.is-bordered-label {
  color: var(--tx3);
  background: transparent;
  border-color: var(--line);
}

html[data-ui-edition='liquid'] .opp-inline .el-descriptions__content.is-bordered-content {
  color: var(--tx);
  border-color: var(--line);
}
</style>
