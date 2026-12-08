<template>
  <div class="dash" v-loading="loading">
    <header class="dash-head">
      <div>
        <div class="dash-head__row">
          <h1 class="dash-head__title">{{ workbenchTitle }}</h1>
          <!-- 三期：一人多职时显示视角胶囊；单职能不渲染，避免噪音 -->
          <div v-if="showLensBar" class="lens">
            <button
              v-for="lens in lensOptions"
              :key="lens.key"
              type="button"
              class="lens__item"
              :class="{ 'is-active': activeLens === lens.key }"
              @click="activeLens = lens.key"
            >
              {{ lens.label }}
            </button>
          </div>
        </div>
        <!-- E-44：一句话 + 三个可点的今日数字 -->
        <DashTodayLine
          :headline="headline"
          :overdue-count="todayOverdueCount"
          :follow-today-count="Number(todayFollowCount ?? 0)"
          :week-collect-count="weekToCollect"
          @go="onTodayGo"
        />
      </div>
      <div class="dash-head__actions">
        <el-button :icon="Refresh" circle title="刷新" @click="getData" />
        <el-button
          type="primary"
          plain
          :loading="aiLoading"
          v-if="canSecret"
          v-hasPermi="['channel:assistant:query']"
          @click="loadSummary"
        >
          生成经营摘要
        </el-button>
      </div>
    </header>

    <div v-if="aiSummary" class="dash-ai">
      <p>{{ aiSummary }}</p>
      <el-button link size="small" @click="aiSummary = ''">收起</el-button>
    </div>

    <!-- E-23：晨会三分钟——近 7 天真的发生了什么（没有变化自动隐藏） -->
    <DashMorningBrief :brief="changeBrief" @open="(id) => openProjectDetail(id)" @go="goRoute" />

    <!-- E-39：本周三问——必签 / 必收 / 必交付，点一下直接筛 -->
    <DashWeekThreeQuestions
      :to-sign="Number(summary?.wonNotSignedCount ?? 0)"
      :to-collect="weekToCollect"
      :to-deliver="weekToDeliver"
      @go="onWeekGo"
    />

    <!-- E-36：数据体检差异卡——钱上对不上/缺东西的，先在这里说清，点卡直达去补 -->
    <DashDataCheckCards :checks="dataCheck?.checks" :as-of-date="dataCheck?.asOfDate ?? undefined" @go="onDataCheckCard" />

    <!-- 老板四问：一块面板，电信还欠最醒目 -->
    <section v-if="canSecret" class="ask">      <div
        v-for="item in asks"
        :key="item.key"
        class="ask__item"
        :class="[`is-${item.key}`, { 'is-link': item.link }]"
        :title="item.exact"
        @click="
          item.link &&
          router.push({ name: item.link, query: item.linkTab ? { tab: item.linkTab } : undefined })
        "
      >
        <div class="ask__label">{{ item.label }}</div>
        <div class="ask__value">
          {{ item.value }}<small v-if="item.unit">{{ item.unit }}</small>
        </div>
        <div v-if="item.delta" class="ask__delta" :class="item.deltaGood ? 'is-good' : 'is-bad'">
          {{ item.delta }}
        </div>
        <div class="ask__hint">{{ item.hint }}</div>
      </div>
    </section>

    <!-- 三期：非总控按「拥有的能力并集」平铺指标，不再 if-else 互斥吞面板 -->
    <section v-if="!canSecret && summary" class="ask">
      <template v-if="inLens('sales') && capPresales">
        <div class="ask__item">
          <div class="ask__label">负责的活跃商机</div>
          <div class="ask__value">{{ summary.activeOpportunityCount ?? 0 }}</div>
        </div>
        <div class="ask__item">
          <div class="ask__label">今天该跟进</div>
          <div class="ask__value">{{ todayFollowCount }}</div>
        </div>
      </template>

      <!-- 一人多职（商务兼财务）时，「核账」视角下这格会消失：设置财务经办并不等于放弃回款，
           所以「我的待回款」不看视角，有合同查看权就显示 -->
      <template v-if="capContractView">
        <div class="ask__item">
          <div class="ask__label">我的待回款</div>
          <div class="ask__value">{{ formatWan(summary.unpaidAmount) }}</div>
          <!-- 「未收」里有相当一部分是签了还没排进应收计划，单看数字会以为催一下就能到；
               这里点一句是哪种口径，让商务去催之前心里有数 -->
          <!-- P-03：单行副提示，完整说明放悬停 -->
          <div
            v-if="Number(summary.unplannedAmount) > 0"
            class="ask__hint"
            title="这部分是对账口径，还没排进应收计划，要等收款节点到期才会变成「逾期」"
          >
            含未排期 {{ formatWan(summary.unplannedAmount) }}
          </div>
        </div>
      </template>

      <template v-if="inLens('finance') && capFinanceOps">
        <div class="ask__item">
          <div class="ask__label">已开票未回款</div>
          <div class="ask__value">{{ formatWan(summary.invoicedUnreceivedAmount) }}</div>
        </div>
        <div class="ask__item">
          <div class="ask__label">待排正式应收</div>
          <div class="ask__value">{{ formatWan(summary.unplannedAmount) }}</div>
        </div>
      </template>

      <template v-if="inLens('delivery') && capDeliveryManage">
        <div class="ask__item">
          <div class="ask__label">交付中的项目</div>
          <div class="ask__value">{{ summary.deliveringProjectCount ?? 0 }}</div>
        </div>
      </template>

      <template v-if="inLens('delivery') && (capDeliveryExec || capDevCode)">
        <div class="ask__item">
          <div class="ask__label">待我处理的事项</div>
          <div class="ask__value">{{ myDeliveryCount }}</div>
        </div>
      </template>
    </section>

    <!-- 四期：顶部「＋ 记一笔」素白录入条（点击直接开三合一抽屉的记账页） -->
    <!-- 没有任何收件/助手能力的人（如纯现场实施）不显示这条，免得点开是空的 -->
    <div v-if="canRecord" class="record-bar" @click="openRecord">
      <Icon icon="ep:plus" class="record-bar__icon" />
      <span class="record-bar__text">记一笔：粘微信记录 / 拖入 Word、Excel、PDF、截图</span>
    </div>

    <!-- 四期：财务指令池不再独立占一整块；有数据时以折叠块形式挂在待办区上方，0 条时高度为 0 -->
    <FinanceInstructionPool
      v-if="
        (inLens('finance') && (capFinanceOps || canSecret)) ||
        (inLens('sales') && checkPermi(['channel:finance:instruction:create']))
      "
      collapsed
    />

    <!-- E-82：承诺兑现率走势（只看得到底账的人才有） -->
    <DashPromiseTrend
      v-if="canSecret"
      :promises="promiseList"
      :stats="promiseStats"
      @go="router.push('/channel/debt')"
    />

    <!-- E-68：今天先打三个电话（点一行直接去记跟进） -->
    <DashTopCalls
      :rows="filteredRisks"
      :show-amount="canSortByAmount"
      @open="openTopCall"
    />

    <div class="dash-main">
      <!-- 今天要做的：待办、提醒、任务都在这，按 已过期 / 今天 / 以后 分组 -->
      <section class="panel todo">
        <div class="panel__head">
          <h2
            >今天要做的 <span class="panel__count">{{ risks.length }}</span></h2
          >
          <!-- E-62：排序切换（本机记忆）；没有金额权限时禁用「按金额」并说明 -->
          <div class="todo__sort">
            <span class="todo__sort-label">排序</span>
            <button type="button" :class="{ 'is-active': todoSort === 'due' }" @click="todoSort = 'due'">按到期</button>
            <button
              type="button"
              :class="{ 'is-active': todoSort === 'amount' }"
              :disabled="!canSortByAmount"
              :title="canSortByAmount ? '按涉及金额从大到小' : '你没有金额查看权限'"
              @click="todoSort = 'amount'"
            >
              按金额
            </button>
            <button type="button" :class="{ 'is-active': todoSort === 'score' }" @click="todoSort = 'score'">按风险</button>
          </div>
          <div class="todo__tabs">
            <button
              type="button"
              class="todo__tab"
              :class="{ 'is-active': !activeKind }"
              @click="activeKind = ''"
            >
              全部
            </button>
            <button
              v-for="item in riskChips"
              :key="item.kind"
              type="button"
              class="todo__tab"
              :class="{ 'is-active': activeKind === item.kind }"
              @click="activeKind = activeKind === item.kind ? '' : item.kind"
            >
              {{ item.label }} {{ item.count }}
            </button>
          </div>
        </div>
        <div v-if="!filteredRisks.length" class="panel__empty">
          <template v-if="activeKind">
            这个类型眼下没有要处理的事。
            <el-button link type="primary" size="small" @click="activeKind = ''">看全部</el-button>
          </template>
          <!-- E-73：真的一件都没有时给三条起步入口，而不是一句话打发 -->
          <DashEmptyStarter
            v-else
            :can-opportunity="checkPermi(['channel:opportunity:query'])"
            :can-follow-up="checkPermi(['channel:follow-up:create'])"
            :can-review="checkPermi(['channel:debt:query'])"
            :latest-opportunity-id="latestOpportunityId"
            @follow-up="(id) => goFollowUp(id)"
            @go="goRoute"
          />
        </div>
        <template v-else>
          <div v-for="group in todoGroups" :key="group.key" class="todo__group">
            <div class="todo__group-head" :class="group.tone">
              <span>
                {{ group.label }} {{ group.total }}
                <span v-if="group.amount > 0" class="todo__group-sum">· {{ formatWan(group.amount) }}</span>
              </span>
              <button
                v-if="group.pickable > 0"
                type="button"
                class="todo__pick-all"
                @click="toggleGroup(group.rows)"
              >
                {{ groupAllPicked(group.rows) ? '取消全选' : `全选这组 ${group.pickable}` }}
              </button>
            </div>
            <ul v-if="closedGroups.has(group.key)" class="todo__list is-collapsed">
              <li class="todo__collapsed" @click="closedGroups.delete(group.key)">
                已办掉 {{ closedGroups.get(group.key) }} 条 · 展开这一组
              </li>
            </ul>
            <ul v-else class="todo__list">
              <li
                v-for="(row, index) in group.rows"
                :key="todoKey(row, index)"
                class="todo__row"
                :class="{ 'is-done-flash': removedKeys.has(todoKey(row, index)) }"
                @click="openOpportunity(row)"
                @mouseenter="hoverKey = todoKey(row, index)"
                @mouseleave="leaveRow(todoKey(row, index))"
                @focusin="hoverKey = todoKey(row, index)"
              >
                <!-- 左区：复选框 + 到期/超期（固定 84px，不换行） -->
                <span class="todo__pick" @click.stop>
                  <input
                    v-if="canBatch(row)"
                    type="checkbox"
                    class="todo__check"
                    :checked="selected.has(todoKey(row, index))"
                    :aria-label="`选择 ${rowTitle(row)}`"
                    @change="toggleSelect(todoKey(row, index))"
                  />
                  <span class="todo__due" :class="dueTone(row.dueTime)">{{ dueText(row.dueTime) }}</span>
                </span>
                <!-- 中区：主标题一行 +「 · 」连接的浅灰副信息一行（零彩色标签堆叠） -->
                <div class="todo__main">
                  <div class="todo__title">{{ rowTitle(row) }}</div>
                  <div v-if="todoMeta(row).length" class="todo__meta" :title="todoMetaTitle(row)">
                    {{ todoMeta(row).join(' · ') }}
                  </div>
                </div>
                <!-- 右区：默认只显示金额；悬停/聚焦时原地换成唯一一组动作坞 -->
                <div class="todo__right">
                  <b v-show="hoverKey !== todoKey(row, index)" class="todo__money">
                    {{ row.amount != null && Number(row.amount) > 0 ? formatWan(row.amount) : '' }}
                  </b>
                  <!-- E-05：行尾原地办结坞（与金额同格：悬停时原地换成动作，不挪位） -->（顺延 / 一句话完成 / 催办）。宽度预留，出现时不挤动正文 -->
                <TodoRowActionDock
                  v-if="canDockRisk(row)"
                  class="todo__dock"
                  :row="row"
                  :visible="hoverKey === todoKey(row, index)"
                  :chaseable="!!row.contractId && canChase && isChaseRisk(row.kind)"
                  :busy="rowBusy === todoKey(row, index)"
                  :handlable="!!riskAction(row)"
                  @snooze="(choice) => snoozeRow(row, index, choice)"
                  @done="(text) => completeRow(row, index, text)"
                  @chase="row.contractId && previewChase(row, todoKey(row, index))"
                  @handle="handleRisk(row)"
                />
                </div>
                <!-- E-24：催办话术行下预览（不弹抽屉），复制后自动收起 -->
                <div v-if="chasePreview?.key === todoKey(row, index)" class="todo__chase" @click.stop>
                  <div class="todo__chase-head">
                    <span>催办话术预览</span>
                    <el-button link type="primary" size="small" :loading="chasePreview.loading" @click="copyChasePreview">复制</el-button>
                    <el-button link size="small" @click="chasePreview = null">收起</el-button>
                  </div>
                  <div v-if="chasePreview.loading" class="todo__chase-text is-muted">正在按这单的实数生成…</div>
                  <div v-else class="todo__chase-text">{{ chasePreview.text }}</div>
                </div>
              </li>
            </ul>
            <!-- 没有「看渠道欠款」权限时：承诺/诉讼时效照样占位，但遮掉名字与金额，并把去路说清 -->
            <ul v-if="lockedChannels > 0" class="todo__list">
              <li v-for="n in lockedChannels" :key="'locked-' + n" class="todo__row is-locked">
                <span class="todo__due">—</span>
                <div class="todo__main">
                  <div class="todo__title">
                    某渠道的还款承诺 / 诉讼时效
                    <span class="todo__kind">需查看渠道欠款权限</span>
                  </div>
                </div>
                <el-button size="small" class="todo__act" @click.stop="askForDebtAccess"
                  >去要权限</el-button
                >
              </li>
            </ul>
            <div v-if="lockedChannelMore > 0" class="todo__more is-static">
              另有 {{ lockedChannelMore }} 家渠道的承诺/诉讼时效同样看不到
            </div>
            <div
              v-if="group.total > group.rows.length"
              class="todo__more"
              @click="expandKind(group.key)"
            >
              还有 {{ group.total - group.rows.length }} 条 ›
            </div>
            <div
              v-else-if="group.total > TODO_PAGE_SIZE"
              class="todo__more"
              @click="collapseKind(group.key)"
            >
              收起
            </div>
          </div>
        </template>
      </section>

      <aside class="dash-side">
        <!-- P-03：右栏唯一一块《待催回款》。
             总控（有欠款权限）：本周必催（承诺到期/签了没收完）｜逾期合同（本人可见范围）胶囊切换；
             非总控（有台账权限）：直接看本人逾期 / 开票未收 Top 5 一键催办。 -->
        <section v-if="showCollectPanel" class="panel collect">
          <div class="panel__head">
            <h2>待催回款</h2>
            <b class="panel__sum is-bad">{{ formatWan(collectTotal) }}</b>
          </div>
          <div v-if="canPrivateDebt" class="collect__tabs">
            <button
              type="button"
              class="collect__tab"
              :class="{ 'is-active': collectTab === 'week' }"
              @click="collectTab = 'week'"
            >
              本周必催 {{ weekCollect.rows.length ? weekCollect.rows.length : '' }}
            </button>
            <button
              type="button"
              class="collect__tab"
              :class="{ 'is-active': collectTab === 'overdue' }"
              @click="collectTab = 'overdue'"
            >
              逾期合同 {{ myLedger.overdueCount || '' }}
            </button>
          </div>

          <!-- 本周必催 -->
          <template v-if="!canPrivateDebt || collectTab === 'week'">
            <div v-if="!weekCollect.rows.length" class="panel__empty">
              {{ canPrivateDebt ? '这周没有承诺到期或签了没收完的单子。' : '你这边没有逾期或开票未收。' }}
            </div>
            <div v-for="row in weekCollect.rows" :key="row.key" class="money-row">
              <div class="money-row__main">
                <div class="money-row__name">{{ row.name }}</div>
                <div class="money-row__sub">
                  {{ row.sub }}<span v-if="row.due"> · {{ row.due }}</span>
                </div>
              </div>
              <div class="money-row__right">
                <b>{{ formatWan(row.amount) }}</b>
                <el-button
                  v-if="row.contractId && canChase"
                  link
                  type="primary"
                  size="small"
                  @click.stop="openChaseByContract(row.contractId!, row.name)"
                >
                  催办
                </el-button>
                <el-button
                  v-else-if="row.channelPartyId && checkPermi(['channel:debt:create'])"
                  link
                  size="small"
                  @click.stop="collectionRef?.open({ channelPartyId: row.channelPartyId! })"
                >
                  记催款
                </el-button>
              </div>
            </div>
            <div v-if="weekCollect.moreCount > 0" class="panel__note">
              另有 {{ weekCollect.moreCount }} 笔未列出（已计入合计）
            </div>
            <el-button
              v-if="weekCollect.rows.length && canPrivateDebt"
              link
              type="primary"
              size="small"
              class="mt-6px"
              @click="copyCollectList"
            >
              生成催款清单（复制发微信）
            </el-button>
          </template>

          <!-- 逾期合同（本人可见范围） -->
          <template v-else>
            <div v-if="!myLedger.top.length" class="panel__empty">你这边没有逾期或开票未收的合同。</div>
            <div
              v-for="row in myLedger.top"
              :key="String(row.contractId ?? row.opportunityName ?? '')"
              class="money-row"
            >
              <div class="money-row__main">
                <div class="money-row__name">{{ row.opportunityName }}</div>
                <div class="money-row__sub">
                  {{ row.channelName || '—' }}<span v-if="row.stuckDays"> · 卡 {{ row.stuckDays }} 天</span>
                  <span v-if="row.daysSinceLastTouch != null"> · 上次催 {{ row.daysSinceLastTouch }} 天前</span>
                </div>
              </div>
              <div class="money-row__right">
                <b>{{ formatWan(row.overdue) }}</b>
                <el-button
                  v-if="row.contractId"
                  link
                  type="primary"
                  size="small"
                  @click="openChaseByContract(row.contractId!, row.opportunityName ?? undefined)"
                >
                  催办
                </el-button>
              </div>
            </div>
            <div class="panel__note">
              <template v-if="myLedger.overdueCount">共 {{ myLedger.overdueCount }} 份合同逾期</template>
              <template v-if="myLedger.overdueCount && myLedger.invoicedCount">；</template>
              <template v-if="myLedger.invoicedCount"
                >开票未收 {{ formatWan(myLedger.invoicedUnreceived) }}（{{ myLedger.invoicedCount }} 份）</template
              >
            </div>
            <div class="collect__links">
              <el-button link type="primary" size="small" @click="goLedgerOverdue">去回款台账逐单催办 ›</el-button>
              <el-button link size="small" @click="goLedgerNeverTouched">只看从没催过的 ›</el-button>
            </div>
          </template>
        </section>

        <!-- 四期：超过 60 天的静态缺漏折叠条（0 条不渲染；PM/实施/研发/纯财务不显示） -->
        <div v-if="staleRiskCount > 0" class="stale-bar">
          <span class="stale-bar__text">
            另有 <b>{{ staleRiskCount }}</b> 条历史老项目缺底价或未补合同（已自动收起）
          </span>
          <el-button link type="primary" size="small" @click="goStaleProjects">去集中补录 ›</el-button>
        </div>

        <!-- 未来 3 个月要收的钱 -->
        <section v-if="checkPermi(['channel:debt:query'])" class="panel">
          <div class="panel__head">
            <h2>未来 3 个月要收的钱</h2>
          </div>
          <div v-if="!forecastMonths.length" class="panel__empty">还没有应收计划或还款承诺。</div>
          <div v-else-if="forecastAllZero" class="panel__empty">
            还没有排了到期日的应收 · 去项目里补到期日
          </div>
          <template v-else>
            <div v-for="row in forecastMonths" :key="row.month" class="fc-row">
              <span class="fc-row__label">{{ row.label }}</span>
              <div class="fc-row__track"><div class="fc-row__fill" :style="{ width: row.width }"></div></div>
              <b class="fc-row__amount">{{ formatWan(row.amount) }}</b>
            </div>
          </template>
          <div class="panel__note">应收计划 + 渠道还款承诺，按承诺兑现情况折算，看趋势用，不当确定金额</div>
        </section>

        <!-- 年度目标 -->
        <FocusCard />
      </aside>
    </div>

    <CollectionLogDialog ref="collectionRef" @success="getData" />
    <MilestoneProgressDrawer ref="milestoneProgressRef" @success="getData" />
    <!-- E-06：多选后底部批量操作条 -->
    <TodoBatchBar
      :count="selectedRows.length"
      :amount="batchAmount"
      :locked-count="selected.size - selectedRows.length"
      :busy="batchBusy"
      @snooze="batchSnooze"
      @done="openBatchDone"
      @copy="batchCopyChase('overdue')"
      @clear="clearSelection"
    />

    <!-- E-05：办掉 / 顺延后的撤销条（6 秒内可反悔） -->
    <transition name="snack">
      <div v-if="removedSnack" class="undo-snack" role="status">
        <span class="undo-snack__text">{{ removedSnack.text }}</span>
        <button type="button" class="undo-snack__undo" @click="undoLast">撤销</button>
        <button type="button" class="undo-snack__close" aria-label="关闭" @click="removedSnack = null">
          <Icon icon="ep:close" :size="12" />
        </button>
      </div>
    </transition>

    <ReceivableLedgerChaseDrawer ref="chaseDrawerRef" />
    <!-- E-52：批量完成——一行回执写给所有选中的待办 -->
    <el-dialog v-model="batchDoneVisible" title="批量完成" width="420px" append-to-body>
      <div class="batch-done">
        <div class="batch-done__hint">已选 {{ selectedRows.length }} 项，写一句统一回执（会写到每一件上）</div>
        <el-input
          v-model="batchDoneText"
          type="textarea"
          :rows="2"
          maxlength="200"
          placeholder="如：已电话催收一轮，客户承诺月底前付款"
        />
      </div>
      <template #footer>
        <el-button @click="batchDoneVisible = false">取消</el-button>
        <el-button type="primary" :loading="batchDone.submitting" :disabled="!batchDoneText.trim()" @click="submitBatchDone">
          全部办掉
        </el-button>
      </template>
    </el-dialog>

    <!-- E-35：合并催办清单预览（可改范围、可编辑再复制） -->
    <DashboardChasePreviewDrawer ref="chaseDrawerRef2" @reload="batchCopyChaseForAll" />
  </div>
</template>

<script setup lang="ts">
import { useChannelPerm, useChannelLenses } from '../components/useChannelPerm'
import FinanceInstructionPool from './FinanceInstructionPool.vue'
import { CHANNEL_DATA_CHANGED, useAgentContext } from '../components/agent/useAgentContext'
import { Refresh } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { formatAmount, formatWan, sumAmounts } from '../components/useChannelFormat'
import { DashboardApi, DashboardSummary, DashboardRisk } from '@/api/channel/dashboard'
import { ReceivableLedgerApi } from '@/api/channel/receivableledger'
import { AssistantApi } from '@/api/channel/assistant'
import { useChannelNames } from '../components/useChannelNames'
import { openProjectDetail } from '../components/useOpenProject'
import FocusCard from './FocusCard.vue'
import CollectionLogDialog from '../debt/CollectionLogDialog.vue'
import MilestoneProgressDrawer from '../components/MilestoneProgressDrawer.vue'
import ReceivableLedgerChaseDrawer from '../receivableledger/ReceivableLedgerChaseDrawer.vue'
import { ProjectRisk, ProjectRiskApi } from '@/api/channel/projectrisk'
import { DebtApi, DebtSummary, StuckDeal, DebtForecast } from '@/api/channel/debt'
import { DebtPromiseApi, DebtPromiseReminder, type DebtPromise, type DebtPromiseStats } from '@/api/channel/debtpromise'
import { KpiApi, ChannelWeeklyReport } from '@/api/channel/kpi'
import { RISK_ACTIONS } from '../components/riskActions'
import TodoRowActionDock from './TodoRowActionDock.vue'
import DashMorningBrief from './DashMorningBrief.vue'
import DashDataCheckCards from './DashDataCheckCards.vue'
import DashWeekThreeQuestions from './DashWeekThreeQuestions.vue'
import DashTopCalls from './DashTopCalls.vue'
import DashEmptyStarter from './DashEmptyStarter.vue'
import DashPromiseTrend from './DashPromiseTrend.vue'
import DashTodayLine from './DashTodayLine.vue'
import { DataCheckApi, type DataCheckSummary } from '@/api/channel/datacheck'
import DashboardChasePreviewDrawer from './DashboardChasePreviewDrawer.vue'
import TodoBatchBar from './TodoBatchBar.vue'
import {
  buildBatchChaseText,
  chaseableRisks,
  sumRiskCents,
  type ChaseGroupInput
} from './useBatchChase'
import {
  canDockRisk,
  isChaseRisk,
  nextMondayTarget,
  riskRowKey,
  snoozeTarget,
  type SnoozeChoice
} from './useRiskRowActions'
import { TaskApi } from '@/api/channel/task'
import { checkPermi } from '@/utils/permission'

defineOptions({ name: 'ChannelDashboard' })

// 三期：七大原子能力 + 视角胶囊（一人多职取并集，不再互斥）
const {
  canSecret, capPresales, capContractView, capFinanceOps,
  capDeliveryManage, capDeliveryExec, capDevCode
} = useChannelPerm()
const { options: lensOptions, showLensBar, activeLens, inLens } = useChannelLenses()

const { loadUsers } = useChannelNames()

const loading = ref(true)
const ownerUserId = ref<number>()
const summary = ref<DashboardSummary>()
const activeKind = ref('')

const RISK_META: {
  kind: string
  label: string
  tagType: 'primary' | 'warning' | 'danger' | 'success' | 'info'
}[] = [
  { kind: 'planned_follow_up', label: '计划跟进', tagType: 'primary' },
  { kind: 'unplanned_receivable', label: '待排应收', tagType: 'warning' },
  { kind: 'receivable_due_soon', label: '应收临期', tagType: 'warning' },
  { kind: 'contract_promise_due', label: '承诺打款到期', tagType: 'warning' },
  { kind: 'deduction_pending_approval', label: '平账待审批', tagType: 'primary' },
  { kind: 'stale_opportunity', label: '商机停滞', tagType: 'warning' },
  { kind: 'solution_feedback', label: '方案无反馈', tagType: 'warning' },
  { kind: 'quote_feedback', label: '报价无反馈', tagType: 'warning' },
  { kind: 'own_contract_unsigned', label: '本方合同未签', tagType: 'danger' },
  { kind: 'overdue_receivable', label: '逾期回款', tagType: 'danger' },
  { kind: 'unconfirmed_change', label: '变更未确认', tagType: 'primary' },
  { kind: 'signed_not_invoiced', label: '签了未开票', tagType: 'warning' },
  { kind: 'invoiced_not_received', label: '开了未回款', tagType: 'danger' },
  { kind: 'annual_fee', label: '年费与续签', tagType: 'primary' },
  { kind: 'debt_promise_due', label: '还款承诺到期', tagType: 'danger' },
  { kind: 'debt_limitation', label: '诉讼时效', tagType: 'danger' },
  { kind: 'payable_due', label: '应付可付款', tagType: 'primary' },
  { kind: 'accepted_not_invoiced', label: '验收了未开票', tagType: 'warning' },
  { kind: 'dev_stale', label: '开发停滞', tagType: 'warning' },
  { kind: 'review_blocker', label: '严重问题未处理', tagType: 'danger' },
  { kind: 'milestone_due', label: '里程碑快到期', tagType: 'warning' },
  { kind: 'milestone_overdue', label: '里程碑超期', tagType: 'danger' }
]

const router = useRouter()
const debt = ref<DebtSummary>()
const weekly = ref<ChannelWeeklyReport>()
const stuckDeals = ref<StuckDeal[]>([])
const forecast = ref<DebtForecast>()
const promiseReminders = ref<DebtPromiseReminder[]>([])

/** 四期：顶部「＋ 记一笔」直接开三合一抽屉的记账页 */
const { openAgent } = useAgentContext()
const openRecord = () => openAgent()
/** 收件箱投递或业务助手至少有一项，才值得给这条入口 */
const canRecord = computed(
  () => checkPermi(['channel:inbox:create']) || checkPermi(['channel:assistant:query'])
)

/** 四期：被折叠的「60 天以上静态缺漏」条数 */
const staleRiskCount = computed(() => Number(summary.value?.staleRiskCount ?? 0))
const goStaleProjects = () => {
  router.push({ path: '/channel/project', query: { flag: 'missing-price' } })
}

/** 工作台标题：按能力并集拼，不再三元互斥（一人多职要能体现） */
const workbenchTitle = computed(() => {
  if (canSecret.value) return '经营工作台'
  const names: string[] = []
  if (capPresales.value) names.push('商务')
  if (capDeliveryManage.value) names.push('交付')
  if (capDeliveryExec.value && !capDeliveryManage.value) names.push('实施')
  if (capDevCode.value) names.push('研发')
  if (capFinanceOps.value) names.push('财务')
  return names.length ? `${names.join(' · ')}工作台` : '工作台'
})

/** 今天我该跟进几件（只有商务能力才显示） */
const todayFollowCount = computed(() => {
  const list = summary.value?.risks ?? []
  return list.filter((row) => row.kind === 'planned_follow_up' || row.kind === 'stale_opportunity').length
})

/** 指派给我的未关闭交付事项（实施/研发首页用来干活） */
const myDeliveryCount = ref(0)
const loadMyDelivery = async () => {
  if (!capDeliveryExec.value && !capDevCode.value) return
  try {
    const { DeliveryItemApi } = await import('@/api/channel/deliveryitem')
    myDeliveryCount.value = (await DeliveryItemApi.mine()).length
  } catch {
    myDeliveryCount.value = 0
  }
}

/** 一句话交代今天：昨天到账多少、今天有几件过期 */
const headline = computed(() => {
  const parts: string[] = []
  const receipt = Number(weekly.value?.weekReceiptAmount ?? 0)
  if (receipt > 0) {
    parts.push(`本周到账 ${formatWan(receipt)}`)
  }
  const late = filteredRisks.value.filter((row) => overdueDays(row.dueTime) > 0).length
  parts.push(late > 0 ? `今天有 ${late} 件过期要处理` : '今天没有过期的要处理')
  return parts.join('；')
})

/** 今天要做的：按提醒类型分组，每组默认只显示前 5 条，其余折叠（原来 74 条平铺要滚三屏） */
const TODO_PAGE_SIZE = 5
const expandedKinds = reactive(new Set<string>())
const expandKind = (kind: string) => expandedKinds.add(kind)
const collapseKind = (kind: string) => expandedKinds.delete(kind)

// ---------------------------------------------------------------- E-62 待办排序

/**
 * 排序方式（本机记忆）：按到期（默认）/ 按金额 / 按风险分。
 * 金额排序只有能看金额的人可选；看不到金额时按钮禁用并说明原因，而不是悄悄排成一样的顺序。
 */
const TODO_SORT_KEY = 'channel-todo-sort-v1'
const todoSort = ref<'due' | 'amount' | 'score'>((localStorage.getItem(TODO_SORT_KEY) as 'due' | 'amount' | 'score') || 'due')
watch(todoSort, (value) => localStorage.setItem(TODO_SORT_KEY, value))

const canSortByAmount = computed(() => capContractView.value || canSecret.value)

const dueTimeOf = (row: DashboardRisk) => (row.dueTime ? new Date(row.dueTime).getTime() : Number.MAX_SAFE_INTEGER)
const amountOfRisk = (row: DashboardRisk) => Number(row.amount ?? 0)
const scoreOfRisk = (row: DashboardRisk) => Number(row.opportunityId ? riskScores.value[row.opportunityId]?.score ?? 0 : 0)

/** 组内排序：金额/风险分都是「大的在前」，到期是「早的在前」 */
const sortRows = (rows: DashboardRisk[]) => {
  const copy = rows.slice()
  if (todoSort.value === 'amount' && canSortByAmount.value) copy.sort((a, b) => amountOfRisk(b) - amountOfRisk(a))
  else if (todoSort.value === 'score') copy.sort((a, b) => scoreOfRisk(b) - scoreOfRisk(a))
  else copy.sort((a, b) => dueTimeOf(a) - dueTimeOf(b))
  return copy
}

const todoGroups = computed(() => {
  const byKind = new Map<string, DashboardRisk[]>()
  for (const row of filteredRisks.value) {
    const list = byKind.get(row.kind) ?? []
    list.push(row)
    byKind.set(row.kind, list)
  }
  return [...byKind.entries()]
    .map(([kind, rows]) => ({
      key: kind,
      label: riskMeta(kind)?.label ?? kind,
      tone: riskMeta(kind)?.tagType === 'danger' ? 'is-danger' : '',
      total: rows.length,
      // 收款类分组给一个金额合计，一眼看出这组「值多少」
      // 与对外清单同一套：按分累加，避免浮点误差
      amount: sumAmounts(rows.map((row) => row.amount)),
      // 这一组里有多少条能勾（有指纹、且不是被权限挡住的占位行）
      pickable: rows.filter((row) => canBatch(row)).length,
      // E-62：先按当前排序把组内排好，再按「每组默认前 5 条」折叠
      rows: (() => {
        const sorted = sortRows(rows)
        return expandedKinds.has(kind) ? sorted : sorted.slice(0, TODO_PAGE_SIZE)
      })()
    }))
    .sort((a, b) => b.total - a.total)
})

const riskMeta = (kind: string) => RISK_META.find((meta) => meta.kind === kind)

/** 主标题写项目名（提醒类型已经在分组头上说了，不再重复「商机停滞提醒：」前缀） */
const rowTitle = (row: DashboardRisk) => {
  if (row.opportunityName) return row.opportunityName
  // 渠道级提醒（还款承诺、诉讼时效）没有商机名，去掉标题里的类型前缀当主体
  return row.title.replace(/^[^：:]{2,12}[：:]/, '') || row.title
}

/** 这周要催的钱：承诺到期的 + 签了没收完卡住的 */
const weekCollect = computed(() => {
  const rows: {
    key: string
    name: string
    sub: string
    amount: number
    due: string
    contractId?: number | null
    channelPartyId?: number | null
  }[] = []
  for (const item of promiseReminders.value) {
    // 承诺到期：把「还剩几天 / 已经超几天」说清楚，催的时候才知道谁违约在先
    const left = item.daysLeft
    const timing =
      left == null ? '' : left > 0 ? `还剩 ${left} 天` : left === 0 ? '今天到期' : `已超 ${-left} 天`
    rows.push({
      key: `p${item.id}`,
      name: item.channelName ?? '渠道',
      sub: ['承诺还款', timing].filter(Boolean).join(' · '),
      amount: Number(item.amount ?? 0),
      due: item.promisedDate ?? '',
      channelPartyId: item.channelPartyId ?? null
    })
  }
  for (const item of stuckDeals.value) {
    if (item.type !== 'signed_not_received') continue
    rows.push({
      key: `s${item.opportunityId}`,
      name: item.opportunityName,
      sub: `${item.channelName ?? ''} · 卡 ${item.stuckDays} 天`,
      amount: Number(item.unpaidAmount ?? 0),
      due: '',
      contractId: item.contractId ?? null
    })
  }
  rows.sort((a, b) => b.amount - a.amount)
  // 列表只显示金额最大的 5 笔，但要告诉用户「还有几笔没列出来」，否则会以为就这些
  return {
    rows: rows.slice(0, 5),
    /** 复制清单要用全量，不能只发前 5 笔却给出全量合计 */
    all: rows,
    total: sumAmounts(rows.map((row) => row.amount)),
    moreCount: Math.max(0, rows.length - 5)
  }
})

/** 未来 3 个月要收的钱（应收计划 + 承诺，按把握度加权） */
const forecastMonths = computed(() => {
  const buckets = forecast.value?.buckets ?? []
  const max = Math.max(1, ...buckets.map((item) => Number(item.weightedAmount ?? 0)))
  return buckets.map((item) => ({
    month: item.month,
    label: `${Number(item.month.slice(5, 7))} 月`,
    amount: Number(item.weightedAmount ?? 0),
    width: `${Math.max(2, (Number(item.weightedAmount ?? 0) / max) * 100)}%`
  }))
})

/** 三个月都是 0 时不要画三条空进度条，直接说清楚缺什么 */
const forecastAllZero = computed(
  () => forecastMonths.value.length > 0 && forecastMonths.value.every((row) => row.amount === 0)
)

/** 催款清单：复制成一段能直接发微信的文字 */
const copyCollectList = async () => {
  const all = weekCollect.value.all
  const lines = all.map(
    (row) => `· ${row.name}：${formatWan(row.amount)}${row.sub ? `（${row.sub}）` : ''}`
  )
  // 拆成两类小计：承诺到期的和已签未收的，群里一眼看清构成
  // 按分累加：发到群里的小计必须和合计对得上，浮点尾差会让对方一眼看出差 1 分
  const promiseTotal = sumAmounts(all.filter((row) => row.key.startsWith('p')).map((row) => row.amount))
  const stuckTotal = sumAmounts(all.filter((row) => row.key.startsWith('s')).map((row) => row.amount))
  const parts: string[] = []
  if (promiseTotal > 0) parts.push(`承诺到期 ${formatWan(promiseTotal)}`)
  if (stuckTotal > 0) parts.push(`已签未收 ${formatWan(stuckTotal)}`)
  const text = `【要催的钱】合计 ${formatWan(weekCollect.value.total)}${
    parts.length ? `（${parts.join(' · ')}）` : ''
  }\n${lines.join('\n')}`
  try {
    await navigator.clipboard.writeText(text)
    useMessage().success('催款清单已复制，可直接发微信')
  } catch {
    useMessage().warning('复制失败，请手动选择文字复制')
  }
}

/** 把「138.05 万」拆成数字和单位，单位用小字 */
const splitWan = (value?: number | string | null) => {
  const text = formatWan(value)
  return text.endsWith(' 万')
    ? { value: text.slice(0, -2), unit: '万' }
    : { value: text, unit: '元' }
}
/** 本周变化：钱少了是好事（欠款、未收） */
const weekDelta = (value?: number | null) =>
  value ? `本周${Number(value) > 0 ? '多了' : '少了'} ${formatWan(Math.abs(Number(value)))}` : ''

interface AskItem {
  key: string
  label: string
  value: string
  unit?: string
  hint: string
  exact?: string
  delta?: string
  deltaGood?: boolean
  link?: string
  /** 跳到合并页时带的页签（例如「电信欠款」在「回款与欠款」这一页里） */
  linkTab?: string
}
/** 「138.05 万」去掉单位，只留数字 */
const wanNum = (value?: number | string | null) => formatWan(value).replace(/\s*万$/, '')

/** 老板四问：电信签了还没跟我们签 / 签了还没收完 / 合同·已收·未收 / 电信还欠我们 */
const asks = computed<AskItem[]>(() => {
  const data = summary.value
  const list: AskItem[] = []

  if (data?.wonNotSignedCount != null) {
    list.push({
      key: 'unsigned',
      label: '电信签了、还没跟我们签',
      value: String(data.wonNotSignedCount),
      unit: '个',
      hint: [
        `约定价合计 ${formatWan(data.wonNotSignedAmount)}`,
        unsignedStuckDays.value > 0 ? `最久的已 ${unsignedStuckDays.value} 天` : ''
      ]
        .filter(Boolean)
        .join(' · '),
      link: 'ChannelProjectBoard',
      linkTab: undefined
    })
  }

  list.push({
    key: 'uncollected',
    label: `签了还没收完（${data?.signedNotReceivedCount ?? 0} 个）`,
    value: wanNum(data?.unpaidAmount),
    unit: '万',
    exact: `本方合同 ${formatAmount(data?.ownContractAmount, '元')}，已收 ${formatAmount(
      data?.receivedAmount,
      '元'
    )}，未收 ${formatAmount(data?.unpaidAmount, '元')}`,
    hint: `合同 ${formatWan(data?.ownContractAmount)} · 已收 ${formatWan(
      data?.receivedAmount
    )} · 开票未收 ${formatWan(data?.invoicedUnreceivedAmount)}`,
    link: 'ChannelProjectBoard'
  })

  if (debt.value) {
    const v = splitWan(debt.value.outstandingAmount)
    list.push({
      key: 'debt',
      label: '电信还欠我们',
      ...v,
      exact: formatAmount(debt.value.outstandingAmount, '元'),
      hint: [
        Number(debt.value.costGapAmount) !== 0 ? `开发成本差额 ${formatWan(debt.value.costGapAmount)}` : '',
        Number(debt.value.collectionGapAmount) !== 0
          ? `收款差额 ${formatWan(debt.value.collectionGapAmount)}`
          : '',
        Number(data?.overdueAmount) > 0 ? `逾期 ${formatWan(data?.overdueAmount)}` : '',
        `${channels.value.length} 个渠道`
      ]
        .filter(Boolean)
        .join(' · '),
      delta: weekDelta(weekly.value?.outstandingDelta),
      deltaGood: Number(weekly.value?.outstandingDelta) < 0,
      link: 'ChannelLedger'
    })
  }

  return list
})

/** 「电信签了还没跟我们签」里最久的一笔卡了多少天 */
const unsignedStuckDays = computed(() =>
  stuckDeals.value
    .filter((item) => item.type === 'unsigned_contract')
    .reduce((max, item) => Math.max(max, Number(item.stuckDays ?? 0)), 0)
)


const DAY = 24 * 3600 * 1000
const overdueDays = (due?: number | string) => {
  if (!due) return 0
  return Math.floor((Date.now() - new Date(due).getTime()) / DAY)
}
const dueText = (due?: number | string) => {
  if (!due) return '-'
  const days = overdueDays(due)
  return days > 0 ? `超 ${days} 天` : days === 0 ? '今天' : `${-days} 天后`
}

/**
 * P-02：副信息一行——类型名（全部视图下）· N 天没动 · 上次沟通。
 * 用「 · 」连成一条浅灰文字，不再每项套彩色小标签。
 */
const todoMeta = (row: DashboardRisk) => {
  const parts: string[] = []
  if (!activeKind.value) parts.push(riskMeta(row.kind)?.label ?? row.kind)
  if (row.daysSinceProgress != null && row.daysSinceProgress >= 14) parts.push(`${row.daysSinceProgress} 天没动`)
  if (row.lastTouchSummary) parts.push(row.lastTouchSummary)
  return parts
}
const todoMetaTitle = (row: DashboardRisk) => {
  const parts: string[] = []
  if (row.daysSinceProgress != null) parts.push(`上次有人动是 ${row.daysSinceProgress} 天前`)
  const score = row.opportunityId ? riskScores.value[row.opportunityId] : undefined
  if (score) parts.push(`风险 ${Math.round(Number(score.score))} 分：${score.reason}`)
  return parts.join('\n')
}

const dueTone = (due?: number | string) => {
  const days = overdueDays(due)
  return days > 0 ? 'is-late' : days >= -2 ? 'is-soon' : ''
}

const risks = computed<DashboardRisk[]>(() => summary.value?.risks ?? [])
const channels = computed(() => summary.value?.channels ?? [])
/** 按到期先后：已逾期的在最前 */
const filteredRisks = computed(() =>
  (activeKind.value ? risks.value.filter((item) => item.kind === activeKind.value) : risks.value)
    .slice()
    .sort((a, b) => new Date(a.dueTime ?? 0).getTime() - new Date(b.dueTime ?? 0).getTime())
)
/** 只列出眼下有事项的类型 */
const riskChips = computed(() =>
  RISK_META.map((meta) => ({ ...meta, count: summary.value?.riskCounts?.[meta.kind] ?? 0 })).filter(
    (item) => item.count > 0
  )
)

/** 没有「查看渠道欠款」权限时被挡掉的渠道级待办：给几条占位行，条数照实说，名字与金额一律不露 */
const lockedChannels = computed(() => {
  if (activeKind.value && activeKind.value !== 'debt_promise_due' && activeKind.value !== 'debt_limitation') {
    return 0
  }
  const count = Number(summary.value?.hidden?.channelTaskCount ?? 0)
  return Math.min(Math.max(count, 0), 3)
})
const lockedChannelMore = computed(() => Math.max(0, Number(summary.value?.hidden?.channelTaskCount ?? 0) - 3))
const askForDebtAccess = () => {
  ElMessage.info('还款承诺和诉讼时效属于渠道欠款，要「查看渠道欠款」权限；请找总控在用户权限里加一下')
}

const riskAction = (row: DashboardRisk) => {
  const action = RISK_ACTIONS[row.kind]
  if (!action) return undefined
  if (action.collection) return checkPermi(['channel:debt:create']) ? action : undefined
  // 研发类提醒同样按商机打开项目详情：内部项目没有商机，点了不会有任何反应，
  // 这类单上就不给按钮，避免死按钮（服务端 /mine 已带 opportunity_id，可按需补齐入口）
  return row.opportunityId ? action : undefined
}
const collectionRef = ref()
const milestoneProgressRef = ref()
const chaseDrawerRef = ref()
/** 工作台待办行「催办」：只在有台账权限时出现，按该行带出的合同号生成话术 */
const canChase = computed(() => checkPermi(['channel:receivable-plan:query']))
/** P-03：右栏合二为一——总控可切「本周必催 / 逾期合同」，商务直接看本人逾期 */
const collectTab = ref<'week' | 'overdue'>('week')
/** 渠道私账（承诺到期）只有有 channel:debt:query 的人可见 */
const canPrivateDebt = computed(() => checkPermi(['channel:debt:query']))
const showCollectPanel = computed(
  () => (canPrivateDebt.value && weekCollect.value.rows.length > 0) || (canChase.value && myLedger.value.top.length > 0)
)
const collectTotal = computed(() =>
  canPrivateDebt.value && collectTab.value === 'week'
    ? Number(weekCollect.value.total ?? 0)
    : Number(myLedger.value.overdue > 0 ? myLedger.value.overdue : myLedger.value.invoicedUnreceived)
)

/** E-24：行内催办话术预览（只读，不自动外发） */
const chasePreview = ref<{ key: string; text: string; loading: boolean } | null>(null)
const previewChase = async (row: DashboardRisk, key: string) => {
  if (!row.contractId) return
  if (chasePreview.value?.key === key) {
    chasePreview.value = null
    return
  }
  chasePreview.value = { key, text: '', loading: true }
  try {
    const draft = await ReceivableLedgerApi.chaseDraft(row.contractId)
    const text = draft?.text || '这单眼下没有要催的金额（可能已收清）'
    if (chasePreview.value?.key === key) {
      chasePreview.value = { key, text, loading: false }
    }
  } catch {
    if (chasePreview.value?.key === key) {
      chasePreview.value = { key, text: '话术没生成出来，稍后再试', loading: false }
    }
  }
}
const copyChasePreview = async () => {
  if (!chasePreview.value || chasePreview.value.loading) return
  const text = chasePreview.value.text
  try {
    await navigator.clipboard.writeText(text)
  } catch {
    const area = document.createElement('textarea')
    area.value = text
    area.style.position = 'fixed'
    area.style.opacity = '0'
    document.body.appendChild(area)
    area.select()
    document.execCommand('copy')
    document.body.removeChild(area)
  }
  ElMessage.success('话术已复制，可直接贴给客户')
  chasePreview.value = null
}

const openChase = (row: DashboardRisk) => {
  if (!row.contractId) return
  chaseDrawerRef.value?.open(row.contractId, row.opportunityName)
}
/** 「这周要催的钱」行尾催办：合同号已在后端带出，不用再查 */
const openChaseByContract = (contractId: number, name?: string) => {
  chaseDrawerRef.value?.setLogEnabled?.(false)
  chaseDrawerRef.value?.open(contractId, name)
}
// E-82：承诺兑现率（只给底账权；取不到就当没有，不画 0）
const promiseList = ref<DebtPromise[]>([])
const promiseStats = ref<DebtPromiseStats[]>([])
const loadPromises = async () => {
  if (!canSecret.value) return
  const [list, stats] = await Promise.all([
    DebtPromiseApi.list({}).catch(() => []),
    DebtPromiseApi.stats().catch(() => [])
  ])
  promiseList.value = list ?? []
  promiseStats.value = stats ?? []
}

/** E-73：最近还在推进的一单，空状态时用它「记一条跟进」 */
const latestOpportunityId = computed(() => risks.value.find((row) => row.opportunityId)?.opportunityId ?? null)
/** 空状态「记一条跟进」：直接落到这单的跟进页签 */
const goFollowUp = (id: number) => openProjectDetail(id, { tab: 'followup', action: 'followup' })

// E-68：「今天先打这三个电话」点一行直接落到跟进页签，而不是概览再让人自己找
const openTopCall = (row: DashboardRisk) => {
  if (row.opportunityId) {
    openProjectDetail(row.opportunityId, { tab: 'followup' })
    return
  }
  handleRisk(row)
}
const handleRisk = (row: DashboardRisk) => {
  const action = riskAction(row)
  if (!action) return
  if (action.collection) {
    collectionRef.value?.open({ channelPartyId: row.channelPartyId ?? undefined })
    return
  }
  // 里程碑提醒：有里程碑编号就直接开「更新进度」；没有就按商机找到当前里程碑
  if (row.kind === 'milestone_due' || row.kind === 'milestone_overdue') {
    const targetType = (row as any).targetType
    const targetId = (row as any).targetId
    if (targetType === 'acceptance' && targetId) {
      milestoneProgressRef.value?.open({
        acceptanceId: Number(targetId),
        name: row.opportunityName
      })
    } else if (row.opportunityId) {
      milestoneProgressRef.value?.open({
        opportunityId: row.opportunityId ?? undefined,
        name: row.opportunityName
      })
    }
    return
  }
  // 研发类提醒（开发停滞 / 审查问题）：目标就是「记录 → 研发」这一块，
  // 带上 tab 直接落过去，不再先落在概览让人自己找
  openProjectDetail(row.opportunityId, { tab: action.tab, action: action.action })
}

/** 项目风险分（取前 50），挂在风险提醒的事项下面，不再单独一张列表 */
const riskScores = ref<Record<number, ProjectRisk>>({})
const loadRiskScores = async () => {
  if (!checkPermi(['channel:debt:query'])) return
  const list = await ProjectRiskApi.list(50).catch((): ProjectRisk[] => [])
  riskScores.value = Object.fromEntries(
    list.filter((item) => item.level !== 'low').map((item) => [item.opportunityId, item])
  )
}

const openOpportunity = (row: DashboardRisk) => {
  // 收款类待办（带合同号）点整行就直接催办：这类人点进来十有八九是要催钱，
  // 再让他进详情找按钮是多余的。其余类型仍按原来的路径走。
  if (row.contractId && canChase.value) {
    openChase(row)
    return
  }
  // 渠道级待办（还款承诺、诉讼时效）没有商机，去「回款与欠款」的电信欠款页签处理
  if (!row.opportunityId) {
    router.push({
      name: 'ChannelMoney',
      query: { tab: 'debt', ...(row.channelPartyId ? { channel: String(row.channelPartyId) } : {}) }
    })
    return
  }
  openProjectDetail(row.opportunityId)
}

// ---------------------------------------------------------------- E-05 行尾办结坞

/** 鼠标落在哪一行（只有这一行显示办结坞）；用 key 而不是 index，分组重排后不会串行 */
const hoverKey = ref('')
const rowBusy = ref('')
/** 正在播「已办掉」淡出动画的行；动画结束再真正从列表移除 */
const removedKeys = reactive(new Set<string>())

const todoKey = (row: DashboardRisk, index: number) => riskRowKey(row) || `row-${index}`

/** 某一组的行被办到一条不剩时，分组头会跟着消失；这里记住「办掉了几条」好把空组收成一行 */
const closedGroups = reactive(new Map<string, number>())

/** 鼠标离开行后收掉坞；但焦点还在行内（键盘 Tab 过来的）就别收，否则按钮点了没反应 */
const leaveRow = (key: string) => {
  if (hoverKey.value === key) hoverKey.value = ''
}

/** 先把这一行从 summary.risks 里摘掉（首页各处派生都读它），再让后端去关 */
const dropRiskLocally = (row: DashboardRisk) => {
  const current = summary.value
  if (!current?.risks) return
  const next = current.risks.filter((item) => riskRowKey(item) !== riskRowKey(row))
  // 这一组是否已经一条不剩？是的话记下来，分组头换成一枚可点开的小标，而不是整块凭空消失
  const groupLeft = next.some((item) => item.kind === row.kind)
  if (!groupLeft) {
    closedGroups.set(row.kind ?? '', (closedGroups.get(row.kind ?? '') ?? 0) + 1)
  }
  summary.value = { ...current, risks: next }
}

// ---------------------------------------------------------------- E-06 批量闪电操作坞

/** 选中的行（键是 todoKey，换页 / 分组重排都不会串行） */
const selected = reactive(new Set<string>())
const batchBusy = ref(false)

/** 能勾的行：有指纹（后端能静默）才允许批量动，否则点了必然失败 */
const canBatch = (row: DashboardRisk) => canDockRisk(row)

const selectedRows = computed(() =>
  filteredRisks.value.filter((row) => selected.has(riskRowKey(row)))
)

/** 批量条上的金额：只累加选中行里真的带着金额的（收款类），按分累加 */
const batchAmount = computed(() => sumRiskCents(selectedRows.value))

const toggleSelect = (key: string) => {
  if (selected.has(key)) selected.delete(key)
  else selected.add(key)
}

const groupAllPicked = (rows: DashboardRisk[]) =>
  rows.filter((row) => canBatch(row)).every((row) => selected.has(riskRowKey(row)))

/** 点分组头「全选这组」：已全选就取消，否则把这一组能勾的都勾上（分组行只含当前展开的条目） */
const toggleGroup = (rows: DashboardRisk[]) => {
  const pickable = rows.filter((row) => canBatch(row))
  if (!pickable.length) return
  if (groupAllPicked(pickable)) {
    pickable.forEach((row) => selected.delete(riskRowKey(row)))
  } else {
    pickable.forEach((row) => selected.add(riskRowKey(row)))
  }
}

const clearSelection = () => selected.clear()

/** 批量顺延：days = -1 表示「下周一」，其余为「N 天后」；失败的单独计数，成功的先淡出移除 */
const batchSnooze = async (days: number) => {
  const rows = selectedRows.value
  if (!rows.length || batchBusy.value) return
  const choice = days === -1 ? nextMondayTarget() : snoozeTarget(days)
  batchBusy.value = true
  let done = 0
  let failed = 0
  for (const row of rows) {
    const key = riskRowKey(row)
    try {
      await silenceRisk(row, choice.untilDate)
      done += 1
      removedKeys.add(key)
      setTimeout(() => {
        removedKeys.delete(key)
        dropRiskLocally(row)
      }, 160)
    } catch {
      failed += 1
    }
  }
  batchBusy.value = false
  clearSelection()
  if (done > 0) {
    showSnack(rows[0], `已顺延 ${done} 条到 ${choice.label}${failed ? `（${failed} 条没动）` : ''}`)
  } else {
    ElMessage.error('这批都没顺延成功，可能已经不在你名下了')
  }
}

// ---------------------------------------------------------------- E-52 批量完成

const batchDoneVisible = ref(false)
const batchDoneText = ref('')
const openBatchDone = () => {
  batchDoneText.value = ''
  batchDoneVisible.value = true
}

/**
 * 批量完成：一条统一回执写给每一件（如「已电话催收一轮」）。
 * 逐条静默 + 淡出移除，成功几件报几件；失败的留在列表里，方便单独再处理。
 */
const submitBatchDone = async () => {
  const text = batchDoneText.value.trim()
  if (!text || batchDone.submitting) return
  const rows = selectedRows.value.slice()
  batchDone.submitting = true
  let done = 0
  let failed = 0
  for (const row of rows) {
    const key = riskRowKey(row)
    try {
      await silenceRisk(row)
      done += 1
      removedKeys.add(key)
      setTimeout(() => {
        removedKeys.delete(key)
        dropRiskLocally(row)
      }, 160)
    } catch {
      failed += 1
    }
  }
  batchDone.submitting = false
  batchDoneVisible.value = false
  clearSelection()
  if (done) showSnack(rows[0], `已办掉 ${done} 件：${text}${failed ? `（${failed} 件没关掉）` : ''}`)
  else ElMessage.error('这批都没关掉，可能已经不在你名下了')
}
const batchDone = reactive({ submitting: false })

/** 渠道名：首页 channels 里带名字，没带就落「直客 / 未指定渠道」 */
const channelNameOf = (id?: number | null) => {
  if (id == null) return ''
  return channels.value.find((item: any) => Number(item.channelPartyId) === Number(id))?.channelName ?? ''
}

/**
 * 合并复制催办清单：只取选中里「收款类 + 有合同号」的那些，按渠道归组拼成一段话。
 * 金额优先用后端按单生成的催办话术里的「还差多少」，取不到才退回行上的 amount；
 * 拼好的文字复制进剪贴板，同时把这批待办静默（默认 3 天后再说），别让它们一直顶着首页。
 */
/** 只重拼抽屉文本（切范围用）：不打静默、不关选择 */
const renderChasePreview = async (targets: DashboardRisk[], scope: 'overdue' | 'all') => {
  chaseDrawerRef2.value?.setLoading?.(true)
  const drafts = await Promise.all(
    targets.map((risk) => (risk.contractId ? ReceivableLedgerApi.chaseDraft(risk.contractId).catch(() => null) : Promise.resolve(null)))
  )
  const inputs: ChaseGroupInput[] = targets.map((risk, index) => {
    const draft = drafts[index]
    const remaining = draft ? Number(draft.remainingAmount ?? 0) : 0
    return { risk, amount: remaining > 0 ? remaining : Number(risk.amount ?? 0) }
  })
  const text = buildBatchChaseText(inputs, { channelNameOf })
  const channelCount = new Set(targets.map((risk) => risk.channelPartyId ?? 'direct')).size
  chaseDrawerRef2.value?.open?.({
    text: text || '这个范围里没有可累加的金额，换个范围试试',
    count: targets.length,
    channelCount,
    scope
  })
}

/**
 * E-35：先拼好清单放进预览抽屉（允许改一句话再复制），复制后这批静默 3 天。
 * 范围可切「只看逾期 / 含开票未收」：逾期类优先，含开票未收时把两类都拼进来。
 */
const chaseDrawerRef2 = ref()
/** 上一批可催的收款单：抽屉里切换范围时不用重新选，直接重拼 */
const lastChaseTargets = ref<DashboardRisk[]>([])
/** 抽屉里切范围：用上一批重拼，不弹提示、不重复静默 */
const batchCopyChaseForAll = (scope: 'overdue' | 'all') => {
  const chaseable = lastChaseTargets.value
  const targets =
    scope === 'overdue' ? chaseable.filter((risk) => risk.kind === 'overdue_receivable' || risk.kind === 'receivable_due_soon') : chaseable
  if (!targets.length) {
    chaseDrawerRef2.value?.open?.({ text: '这个范围里没有可催的单，换个范围试试', count: 0, channelCount: 0, scope })
    return
  }
  void renderChasePreview(targets, scope)
}
const batchCopyChase = async (scope: 'overdue' | 'all' = 'overdue') => {
  const rows = selectedRows.value
  if (!rows.length || batchBusy.value) return
  // 先按「能催的收款单」收口，再按范围细分：只看逾期时排除开票未收
  const chaseable = chaseableRisks(rows, canChase.value)
  const targets =
    scope === 'overdue' ? chaseable.filter((risk) => risk.kind === 'overdue_receivable' || risk.kind === 'receivable_due_soon') : chaseable
  if (!targets.length) {
    ElMessage.info(scope === 'overdue' ? '选中的待办里没有逾期的收款单，试试「含开票未收」' : '选中的待办里没有可催的收款单（需要带合同号的逾期 / 开票未收）')
    return
  }
  batchBusy.value = true
  lastChaseTargets.value = chaseable
  chaseDrawerRef2.value?.open?.({ text: '', count: targets.length, channelCount: 0, scope })
  chaseDrawerRef2.value?.setLoading?.(true)
  try {
    // 逐单生成话术：并行取，单条失败不拖垮整批
    const drafts = await Promise.all(
      targets.map((risk) =>
        risk.contractId
          ? ReceivableLedgerApi.chaseDraft(risk.contractId).catch(() => null)
          : Promise.resolve(null)
      )
    )
    const inputs: ChaseGroupInput[] = targets.map((risk, index) => {
      const draft = drafts[index]
      const remaining = draft ? Number(draft.remainingAmount ?? 0) : 0
      return { risk, amount: remaining > 0 ? remaining : Number(risk.amount ?? 0) }
    })
    const text = buildBatchChaseText(inputs, { channelNameOf })
    if (!text) {
      chaseDrawerRef2.value?.open?.({ text: '这批待办没有可累加的金额，改用单条催办更合适', count: 0, channelCount: 0, scope })
      return
    }
    const channelCount = new Set(targets.map((risk) => risk.channelPartyId ?? 'direct')).size
    chaseDrawerRef2.value?.open?.({ text, count: targets.length, channelCount, scope })
    // 催过就静默 3 天：同一批单子不会连着几天顶着首页
    const choice = snoozeTarget(3)
    for (const risk of targets) {
      const key = riskRowKey(risk)
      try {
        await silenceRisk(risk, choice.untilDate)
        removedKeys.add(key)
        setTimeout(() => {
          removedKeys.delete(key)
          dropRiskLocally(risk)
        }, 160)
      } catch {
        // 单条静默失败不算整批失败
      }
    }
    clearSelection()
    showSnack(targets[0], `已生成 ${targets.length} 笔催办清单（按渠道分组），这批顺延到 ${choice.label}`)
  } catch {
    ElMessage.error('生成催办清单失败，稍后再试')
  } finally {
    batchBusy.value = false
  }
}

/**
 * 调静默接口：顺延 = 给个到期日，完成 = 不传到到期日（后端按「不再提醒」处理）。
 * 两个动作共用一条路径，取消（恢复）时也只需要删这一条静默记录。
 */
const silenceRisk = (row: DashboardRisk, untilDate?: string) => {
  if (!row.fingerprint) return Promise.reject(new Error('no fingerprint'))
  return TaskApi.snooze({
    kind: row.kind,
    opportunityId: row.opportunityId ?? undefined,
    channelPartyId: row.channelPartyId ?? undefined,
    fingerprint: row.fingerprint,
    untilDate: untilDate ?? null
  })
}

/**
 * 撤销：静默接口前端拿不到刚写进去的编号，所以按指纹在静默列表里找回那一条再删掉。
 * 列表里下发的 fingerprint 不一定和落库口径一致，先用「商机 + 渠道 + 类型」比，
 * 命中多条时挑到期日最近的那条；一条都对不上就提示去设置里手动恢复。
 */
const undoSilence = async (row: DashboardRisk) => {
  try {
    const list = (await TaskApi.snoozeList()) ?? []
    const sameRow = list.filter(
      (item: any) =>
        item.kind === row.kind &&
        (item.opportunityId ?? null) === (row.opportunityId ?? null) &&
        (item.channelPartyId ?? null) === (row.channelPartyId ?? null)
    )
    const target =
      sameRow.find((item: any) => item.fingerprint && item.fingerprint === row.fingerprint) ??
      sameRow.sort((a: any, b: any) => String(b.untilDate ?? '').localeCompare(String(a.untilDate ?? '')))[0]
    if (target?.id != null) {
      await TaskApi.snoozeDelete(Number(target.id))
      await getData()
      return true
    }
  } catch {
    // 下面统一提示
  }
  ElMessage.warning('这条提醒没找到可恢复的记录，过一会儿刷新首页看看')
  return false
}

/**
 * 办掉 / 顺延后底部浮一条「已顺延到明天 · 撤销」。
 * 用页面内的小条而不是 ElMessage：Element 消息不能放按钮，而这 5 秒正是用户反悔的窗口。
 */
const removedSnack = ref<{ row: DashboardRisk; text: string } | null>(null)
let snackTimer: ReturnType<typeof setTimeout> | undefined
const showSnack = (row: DashboardRisk, text: string) => {
  if (snackTimer) clearTimeout(snackTimer)
  removedSnack.value = { row, text }
  snackTimer = setTimeout(() => (removedSnack.value = null), 6000)
}

const snoozeRow = async (row: DashboardRisk, index: number, choice: SnoozeChoice) => {
  const key = todoKey(row, index)
  if (rowBusy.value) return
  rowBusy.value = key
  try {
    await silenceRisk(row, choice.untilDate)
    // 先播淡出，再动数据：行不会「砰」地消失
    removedKeys.add(key)
    setTimeout(() => {
      removedKeys.delete(key)
      dropRiskLocally(row)
      showSnack(row, `已顺延到 ${choice.label}`)
    }, 220)
  } catch {
    ElMessage.error('顺延没成功，可能是这条提醒已经不在你名下')
  } finally {
    rowBusy.value = ''
  }
}

const completeRow = async (row: DashboardRisk, index: number, text: string) => {
  // 回执就是「办成了什么」：顺延时会被清掉，完成后留在运维视角的事件流里
  void text
  const key = todoKey(row, index)
  if (rowBusy.value) return
  rowBusy.value = key
  try {
    await silenceRisk(row)
    removedKeys.add(key)
    setTimeout(() => {
      removedKeys.delete(key)
      dropRiskLocally(row)
      showSnack(row, `已办掉：${rowTitle(row)}`)
    }, 220)
  } catch {
    ElMessage.error('没关掉，可能这条提醒已经不在你名下')
  } finally {
    rowBusy.value = ''
  }
}

const undoLast = async () => {
  const pending = removedSnack.value
  if (!pending) return
  removedSnack.value = null
  if (snackTimer) clearTimeout(snackTimer)
  const restored = await undoSilence(pending.row)
  if (restored) ElMessage.info('已恢复这条提醒')
}

/** 我这边逾期/开票未收（按自己可见范围，与回款台账同口径）；0 条不渲染 */
const myLedger = ref<{
  overdue: number
  invoicedUnreceived: number
  overdueCount: number
  invoicedCount: number
  top: {
    contractId?: number | null
    opportunityName?: string | null
    channelName?: string | null
    overdue: number
    stuckDays?: number | null
    daysSinceLastTouch?: number | null
  }[]
}>({ overdue: 0, invoicedUnreceived: 0, overdueCount: 0, invoicedCount: 0, top: [] })
const loadMyLedger = async () => {
  if (!canChase.value) return
  try {
    const data = await ReceivableLedgerApi.summary()
    const top: typeof myLedger.value.top = []
    if (Number(data?.counts?.overdue ?? 0) > 0) {
      const page = await ReceivableLedgerApi.list({ pageNo: 1, pageSize: 3, focus: 'overdue' })
      for (const row of page.list ?? []) {
        if (!(Number(row.overdue) > 0)) continue
        top.push({
          contractId: row.contractId,
          opportunityName: row.opportunityName,
          channelName: row.channelName,
          overdue: Number(row.overdue),
          stuckDays: row.stuckDays,
          daysSinceLastTouch: row.daysSinceLastTouch ?? null
        })
      }
    }
    myLedger.value = {
      overdue: Number(data?.overdue ?? 0),
      invoicedUnreceived: Number(data?.invoicedUnreceived ?? 0),
      overdueCount: Number(data?.counts?.overdue ?? 0),
      invoicedCount: Number(data?.counts?.invoiced_not_received ?? 0),
      top
    }
  } catch {
    myLedger.value = { overdue: 0, invoicedUnreceived: 0, overdueCount: 0, invoicedCount: 0, top: [] }
  }
}
/** 去回款台账，直接落在「逾期」筛选上 */
const goLedgerOverdue = () => router.push({ path: '/channel/receivable-ledger', query: { focus: 'overdue' } })
/** 直接落到「逾期 + 只看从没催过」，省得进台账再勾一遍 */
const goLedgerNeverTouched = () =>
  router.push({ path: '/channel/receivable-ledger', query: { focus: 'overdue', neverTouched: '1' } })

/** E-23：近 7 天变化（拿不到就不显示，不影响首页其它块） */
const changeBrief = ref<Awaited<ReturnType<typeof DashboardApi.getChanges>> | null>(null)
const loadChanges = async () => {
  try {
    changeBrief.value = await DashboardApi.getChanges()
  } catch {
    changeBrief.value = null
  }
}
/** 变化条里「查看全部」：把带 ?tab= 的路由拆成 path + query 再跳 */
const goRoute = (route: string) => {
  const [path, search] = route.split('?')
  const query: Record<string, string> = {}
  if (search) {
    for (const pair of search.split('&')) {
      const [key, value] = pair.split('=')
      if (key) query[key] = decodeURIComponent(value ?? '')
    }
  }
  router.push({ path, query })
}

/** E-44：今天已过期还没办掉的件数（与 headline 同口径） */
const todayOverdueCount = computed(() => filteredRisks.value.filter((row) => overdueDays(row.dueTime) > 0).length)
/** E-44：今日线三个数字点去哪 */
const onTodayGo = (key: 'overdue' | 'follow' | 'collect') => {
  if (key === 'collect') router.push({ path: '/channel/receivable-ledger', query: { focus: 'overdue' } })
  else if (key === 'follow') router.push({ path: '/channel/project', query: { flag: 'follow-today' } })
  else {
    // 过期未处理：就在本页，滚到待办区
    document.querySelector('.todo')?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  }
}

/** E-39：本周到期的应收期次笔数（来自风险清单中的应收临期/逾期） */
const weekToCollect = computed(
  () =>
    risks.value.filter((row) =>
      ['overdue_receivable', 'receivable_due_soon', 'invoiced_not_received', 'contract_promise_due', 'debt_promise_due'].includes(
        String(row.kind)
      )
    ).length
)
/** E-39：本周到期的交付节点数（里程碑 + 交付事项临期） */
const weekToDeliver = computed(
  () => risks.value.filter((row) => String(row.kind).includes('milestone') || String(row.kind).startsWith('delivery')).length
)
/** E-39：三问点去哪 */
const onWeekGo = (key: 'sign' | 'collect' | 'deliver') => {
  if (key === 'sign') router.push({ path: '/channel/project', query: { tab: 'pending_contract' } })
  else if (key === 'collect') router.push({ path: '/channel/receivable-ledger', query: { focus: 'overdue' } })
  else goDeliver()
}
/** 交付：有「我的任务」标签页的人去任务页，其余人回项目看板交付中 */
const goDeliver = () => {
  router.push({ path: '/channel/project', query: { tab: 'delivering' } })
}

/** E-36：数据体检（只在有 data-check 查询权时拉；拿不到就不渲染） */
const dataCheck = ref<DataCheckSummary | null>(null)
const loadDataCheck = async () => {
  if (!checkPermi(['channel:data-check:query'])) return
  try {
    dataCheck.value = await DataCheckApi.summary()
  } catch {
    dataCheck.value = null
  }
}
/** 点差异卡：缺价 / 未补合同 / 无跟进都去项目看板（带上对应预设或筛选） */
const onDataCheckCard = (card: { key: string; label: string; hint?: string | null }) => {
  if (['missingCost', 'missingAgreed'].includes(card.key)) {
    router.push({ path: '/channel/project', query: { flag: 'missing-price' } })
    return
  }
  if (card.key === 'wonWithoutContract') {
    router.push({ path: '/channel/project', query: { tab: 'pending_contract' } })
    return
  }
  if (card.key === 'noFollowUp') {
    router.push({ path: '/channel/project', query: { flag: 'stale-follow' } })
    return
  }
  ElMessage.info(`${card.label}：${card.hint ?? '请到对应页面补录'}`)
}

const getData = async () => {
  loading.value = true
  loadChanges()
  loadDataCheck()
  try {
    const canDebt = canSecret.value && checkPermi(['channel:debt:query'])
    const [dash, d, w, stuck, fc, reminders] = await Promise.all([
      DashboardApi.getSummary({ ownerUserId: ownerUserId.value }),
      canDebt ? DebtApi.summary().catch(() => undefined) : Promise.resolve(undefined),
      canDebt ? KpiApi.weekly().catch(() => undefined) : Promise.resolve(undefined),
      canDebt ? DebtApi.stuckDeals().catch(() => []) : Promise.resolve([]),
      canDebt ? DebtApi.forecast({ months: 3 }).catch(() => undefined) : Promise.resolve(undefined),
      canDebt ? DebtPromiseApi.dueReminders().catch(() => []) : Promise.resolve([]),
      loadRiskScores()
    ])
    summary.value = dash
    debt.value = d
    weekly.value = w
    stuckDeals.value = stuck ?? []
    forecast.value = fc
    promiseReminders.value = reminders ?? []
    await Promise.all([loadMyLedger(), loadPromises()])
  } finally {
    loading.value = false
  }
}

const aiLoading = ref(false)
const aiSummary = ref('')
const loadSummary = async () => {
  aiLoading.value = true
  try {
    const result = await AssistantApi.businessSummary()
    aiSummary.value = result.content
  } finally {
    aiLoading.value = false
  }
}

onMounted(() => {
  loadUsers()
  getData()
  loadMyDelivery()
})

/** 业务助手写入数据后自动刷新 */
const refreshOnChange = () => getData()
onMounted(() => window.addEventListener(CHANNEL_DATA_CHANGED, refreshOnChange))
onUnmounted(() => window.removeEventListener(CHANNEL_DATA_CHANGED, refreshOnChange))
</script>

<style scoped>
/* 色板：欠款深红、已收墨绿、开票未收琥珀、未开票浅灰；其余用主题色，暗色模式随主题 */
.dash {
  --dash-debt: #b42318;
  --dash-paid: #2f7d59;
  --dash-billed: #c98a1b;
  --dash-unbilled: #dfe3ea;
  --dash-line: var(--el-border-color-lighter);
  --dash-ink: var(--el-text-color-primary);
  --dash-muted: var(--el-text-color-secondary);
  --dash-panel: var(--el-bg-color);

  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 4px 4px 24px;
  color: var(--dash-ink);
  font-variant-numeric: tabular-nums;
}

:global(html.dark) .dash {
  --dash-debt: #f97066;
  --dash-paid: #47b881;
  --dash-unbilled: #3a3f4b;
}

.dash-head {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: flex-end;
  justify-content: space-between;
}

/* 四期：顶部记一笔条 + 历史老账折叠条 */
.record-bar {
  display: flex;
  gap: 8px;
  align-items: center;
  height: 46px;
  padding: 0 14px;
  margin-bottom: 12px;
  font-size: 13px;
  color: var(--el-text-color-placeholder);
  cursor: pointer;
  background: var(--ch-surface, #fff);
  border: 1px solid var(--ch-border, var(--el-border-color));
  border-radius: var(--ch-radius-btn, 6px);
}

.record-bar:hover {
  color: var(--el-color-primary);
  border-color: var(--el-color-primary);
}

.record-bar__icon {
  font-size: 15px;
}

.stale-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  padding: 8px 12px;
  margin-top: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  background: var(--el-fill-color-lighter);
  border-radius: var(--ch-radius-btn, 6px);
}

.stale-bar__text b {
  color: var(--el-text-color-primary);
  font-variant-numeric: tabular-nums;
}

.dash-head__row {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
}

.dash-head__title {
  margin: 0;
  font-size: 20px;
  font-weight: 600;
  line-height: 1.3;
}

/* 三期：全局视角胶囊（一人多职时出现，单职能不渲染） */
.lens {
  display: inline-flex;
  overflow: hidden;
  border: 1px solid var(--ch-border, var(--el-border-color));
  border-radius: var(--ch-radius-btn, 6px);
}

.lens__item {
  padding: 3px 12px;
  font-size: 12px;
  color: var(--ch-ink-2, var(--el-text-color-regular));
  cursor: pointer;
  background: transparent;
  border: none;
  border-right: 1px solid var(--ch-border, var(--el-border-color));
}

.lens__item:last-child {
  border-right: none;
}

.lens__item:hover {
  color: var(--ch-primary, var(--el-color-primary));
}

.lens__item.is-active {
  color: #fff;
  background: var(--ch-primary, var(--el-color-primary));
}

.dash-head__date {
  margin-top: 2px;
  font-size: 13px;
  color: var(--dash-muted);
}

.dash-head__actions {
  display: flex;
  gap: 8px;
  align-items: center;
}

.dash-ai {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  padding: 12px 16px;
  background: var(--el-color-primary-light-9);
  border-radius: 8px;
}

.dash-ai p {
  flex: 1;
  margin: 0;
  font-size: 14px;
  line-height: 1.7;
}

/* 老板四问 */
.ask {
  display: grid;
  grid-template-columns: 1.35fr 1fr 1fr 1fr;
  background: var(--dash-panel);
  border: 1px solid var(--dash-line);
  border-radius: 10px;
}

.ask__item {
  min-width: 0;
  padding: 18px 22px 16px;
}

.ask__item + .ask__item {
  border-left: 1px solid var(--dash-line);
}

.ask__item.is-link {
  cursor: pointer;
}

/* 04 的规则：每个数字都能点进对应列表，鼠标移上去要能看出来 */
.chan.is-link,
.stage.is-link,
.dev-card__item.is-link {
  cursor: pointer;
}
.chan.is-link:hover,
.stage.is-link:hover {
  background: var(--el-fill-color-light);
}
.chan.is-link:hover .chan__name,
.stage.is-link:hover .stage__name {
  color: var(--el-color-primary);
}

.ask__item.is-link:hover /* P-03：KPI 指标带：统一白底细边框、16/20 内边距、26px 等宽大字、副提示单行 */
.ask {
  border: 1px solid var(--ch-border, var(--el-border-color));
  border-radius: 8px;
  overflow: hidden;
}

.ask__item {
  padding: 16px 20px;
  min-width: 0;
}

.ask__label {
  color: var(--el-color-primary);
}

/* P-03：KPI 指标带：统一白底细边框、16/20 内边距、26px 等宽大字、副提示单行 */
.ask {
  border: 1px solid var(--ch-border, var(--el-border-color));
  border-radius: 8px;
  overflow: hidden;
}

.ask__item {
  padding: 16px 20px;
  min-width: 0;
}

.ask__label {
  font-size: 13px;
  color: var(--dash-muted);
}

.ask__hint {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--dash-muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.ask__value {
  margin-top: 6px;
  font-size: 26px;
  font-weight: 600;
  line-height: 1.2;
  letter-spacing: -0.01em;
  font-variant-numeric: tabular-nums;
}

.ask__value small {
  margin-left: 3px;
  font-size: 14px;
  font-weight: 500;
  color: var(--dash-muted);
}

.ask__item.is-debt .ask__value {
  font-size: 36px;
  color: var(--dash-debt);
}

.ask__hint {
  margin-top: 8px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--dash-muted);
}

.ask__delta {
  margin-top: 6px;
  font-size: 12px;
  font-weight: 500;
}

.ask__delta + .ask__hint {
  margin-top: 2px;
}

.is-good {
  color: var(--dash-paid);
}

.is-bad {
  color: var(--dash-debt);
}

/* 钱走到哪一步 */
.flow {
  padding: 16px 22px;
  background: var(--dash-panel);
  border: 1px solid var(--dash-line);
  border-radius: 10px;
}

.flow__head {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: baseline;
  justify-content: space-between;
}

.flow__title {
  font-size: 14px;
  font-weight: 600;
}

.flow__ctx {
  font-size: 12px;
  color: var(--dash-muted);
}

.flow__bar {
  display: flex;
  gap: 2px;
  height: 14px;
  margin: 12px 0 10px;
  overflow: hidden;
  border-radius: 4px;
}

.flow__seg {
  min-width: 4px;
  flex-basis: 0;
}

.is-received {
  background: var(--dash-paid);
}

.is-invoiced {
  background: var(--dash-billed);
}

.is-uninvoiced {
  background: var(--dash-unbilled);
}

.flow__legend {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 22px;
  font-size: 13px;
  color: var(--dash-muted);
}

.flow__key {
  display: inline-flex;
  gap: 6px;
  align-items: baseline;
}

.flow__key i {
  display: inline-block;
  width: 8px;
  height: 8px;
  border-radius: 2px;
}

.flow__key b {
  font-weight: 600;
  color: var(--dash-ink);
}

.flow__key em {
  font-style: normal;
  font-size: 12px;
}

.flow__note {
  font-size: 12px;
}

.flow__note.is-bad {
  font-weight: 500;
}

/* 主区：待处理 + 侧栏 */
.dash-main {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 360px;
  gap: 16px;
  align-items: start;
}

.dash-side {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.dash-bottom {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}

.panel {
  padding: 16px 20px;
  background: var(--dash-panel);
  border: 1px solid var(--dash-line);
  border-radius: 10px;
}

.panel__head {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.panel__head h2 {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
}

.panel__count {
  margin-left: 4px;
  font-weight: 500;
  color: var(--dash-muted);
}

.panel__note {
  font-size: 12px;
  color: var(--dash-muted);
}

.panel__sum {
  margin-left: auto;
  font-size: 15px;
  font-variant-numeric: tabular-nums;

  &.is-bad {
    color: var(--el-color-danger);
  }
}

/* 今天要做的：按 已过期 / 今天 / 以后 分组 */
.todo__group + .todo__group {
  margin-top: 8px;
}

.todo__group-head {
  padding: 6px 0 2px;
  font-size: 12px;
  color: var(--dash-muted);

  &.is-danger {
    color: var(--el-color-danger);
  }
}

/* 这周要催的钱 */
.money-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 6px 0;
  border-bottom: 1px dashed var(--el-border-color-lighter);

  &:last-of-type {
    border-bottom: none;
  }

  &__name {
    font-size: 13px;
    /* 项目名最多两行，超出省略 */
    display: -webkit-box;
    -webkit-line-clamp: 2;
    -webkit-box-orient: vertical;
    overflow: hidden;
  }

  &__sub {
    margin-top: 2px;
    font-size: 12px;
    color: var(--dash-muted);
  }

  &__right {
    flex-shrink: 0;
    text-align: right;
    white-space: nowrap;

    b {
      display: block;
      font-variant-numeric: tabular-nums;
    }

    span {
      font-size: 12px;
      color: var(--dash-muted);
    }
  }
}

/* 未来 3 个月要收的钱 */
.fc-row {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 5px 0;

  &__label {
    flex-shrink: 0;
    width: 42px;
    font-size: 12px;
    color: var(--dash-muted);
  }

  &__track {
    flex: 1;
    height: 8px;
    overflow: hidden;
    background: var(--el-fill-color-dark);
    border-radius: 4px;
  }

  &__fill {
    height: 100%;
    background: var(--el-color-primary);
    border-radius: 4px;
  }

  &__amount {
    flex-shrink: 0;
    width: 72px;
    text-align: right;
    font-size: 13px;
    font-variant-numeric: tabular-nums;
  }
}

.panel__empty {
  padding: 20px 0;
  font-size: 13px;
  color: var(--dash-muted);
  text-align: center;
}

/* 待处理 */
.todo__tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.todo__tab,
.seg__btn {
  padding: 3px 10px;
  font: inherit;
  font-size: 12px;
  line-height: 20px;
  color: var(--dash-muted);
  cursor: pointer;
  background: transparent;
  border: 1px solid transparent;
  border-radius: 6px;
}

.todo__tab:hover,
.seg__btn:hover {
  color: var(--dash-ink);
  background: var(--el-fill-color-light);
}

.todo__tab.is-active,
.seg__btn.is-active {
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
}

.todo__tab:focus-visible,
.seg__btn:focus-visible {
  outline: 2px solid var(--el-color-primary);
  outline-offset: 1px;
}

.todo__list {
  margin: 0;
  padding: 0;
  list-style: none;
}

/* 「N 天没动」：灰字，比金额弱，只作为提醒 */
.todo__idle {
  margin-left: 6px;
  font-size: 12px;
  color: var(--dash-muted);
}

/* 每组默认只显示前几条，其余折叠成一行 */
.todo__more {
  padding: 6px 6px 2px;
  font-size: 13px;
  color: var(--el-color-primary);
  cursor: pointer;
}

.todo__more:hover {
  text-decoration: underline;
}

/* 只是说明，点了没动作：不要假装可点 */
.todo__more.is-static {
  color: var(--dash-muted);
  cursor: default;
}

.todo__more.is-static:hover {
  text-decoration: none;
}

/* 没权限看到的待办：占位说明，不可点、不悬停高亮 */
.todo__row.is-locked {
  cursor: default;
}

.todo__row.is-locked:hover {
  background: none;
}

.todo__row {
  display: grid;
  /* 三区：左 84px 时间 / 中自适应 / 右固定 176px（金额与动作坞共用同一格，切换不挪位） */
  grid-template-columns: 84px minmax(0, 1fr) 176px;
  gap: 12px;
  align-items: center;
  padding: 10px 6px;
  cursor: pointer;
  border-radius: 6px;
  transition:
    opacity 0.2s ease,
    transform 0.2s ease;
}

/* 办掉瞬间的淡出：先「划掉」再移除，不会砰地消失 */
.todo__row.is-done-flash {
  opacity: 0;
  transform: translateX(8px);
}

@media (max-width: 1280px) {
  .todo__row {
    grid-template-columns: 72px minmax(0, 1fr) 150px;
  }
}

.todo__dock {
  grid-column: 3;
  justify-self: end;
  opacity: 0;
  transition: opacity 0.12s ease;
}

/* 中区：主标题 + 一条浅灰副信息 */
.todo__meta {
  margin-top: 2px;
  font-size: 12px;
  color: var(--ch-ink-3, var(--el-text-color-secondary));
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* 右区：金额与动作坞叠在同一格，默认只露金额 */
.todo__right {
  grid-column: 3;
  grid-row: 1;
  justify-self: end;
  display: flex;
  justify-content: flex-end;
  align-items: center;
  min-width: 0;
}

.todo__money {
  font-size: 14px;
  font-weight: 600;
  color: var(--el-text-color-primary);
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

/* 悬停 / 键盘焦点落到行里时，坞才出现；focus-within 保证键盘也能点到 */
.todo__row:hover .todo__dock,
.todo__row:focus-within .todo__dock {
  opacity: 1;
}

/* 一组全办完：留一行「已办掉 N 条 · 展开」，而不是整块消失让人以为出错了 */
.todo__group-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

/* 勾选框占在「到期」那 64px 里，勾了也不会把正文挤歪 */
.todo__pick {
  display: flex;
  align-items: center;
  gap: 6px;
  cursor: default;
}

.todo__check {
  flex: none;
  width: 14px;
  height: 14px;
  margin: 0;
  accent-color: var(--el-color-primary);
  cursor: pointer;
}

.todo__pick-all {
  padding: 0 6px;
  height: 20px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  background: transparent;
  border: 1px solid transparent;
  border-radius: 3px;
  cursor: pointer;
}

.todo__group-head:hover .todo__pick-all {
  border-color: var(--el-border-color-lighter);
  color: var(--el-color-primary);
}

.todo__collapsed {
  padding: 8px 6px;
  font-size: 13px;
  color: var(--el-color-primary);
  cursor: pointer;
  border-top: 1px dashed var(--dash-line);
}

.todo__collapsed:hover {
  text-decoration: underline;
}

/* 撤消条：底部居中的素白小条，不遮列表内容 */
.undo-snack {
  position: fixed;
  left: 50%;
  bottom: 28px;
  z-index: 2000;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 10px 8px 14px;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color);
  border-radius: 8px;
  transform: translateX(-50%);
  font-size: 13px;
  color: var(--el-text-color-regular);
  max-width: calc(100vw - 32px);
}

.undo-snack__text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.undo-snack__undo {
  flex: none;
  padding: 0 8px;
  height: 24px;
  font-size: 13px;
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  border: 1px solid var(--el-color-primary-light-7);
  border-radius: 4px;
  cursor: pointer;
}

.undo-snack__close {
  flex: none;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 22px;
  height: 22px;
  color: var(--el-text-color-secondary);
  background: transparent;
  border: none;
  border-radius: 4px;
  cursor: pointer;
}

.snack-enter-active,
.snack-leave-active {
  transition:
    opacity 0.18s ease,
    transform 0.18s ease;
}

.snack-enter-from,
.snack-leave-to {
  opacity: 0;
  transform: translate(-50%, 6px);
}

.todo__row + .todo__row {
  border-top: 1px solid var(--dash-line);
}

.todo__row:hover {
  background: var(--el-fill-color-lighter);
}

.todo__due {
  font-size: 12px;
  color: var(--dash-muted);
  white-space: nowrap;
}

.todo__due.is-late {
  font-weight: 600;
  color: var(--dash-debt);
}

.todo__due.is-soon {
  color: var(--dash-billed);
}

.todo__title {
  overflow: hidden;
  font-size: 14px;
  line-height: 1.5;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.todo__sub {
  display: flex;
  flex-wrap: wrap;
  gap: 2px 12px;
  margin-top: 2px;
  font-size: 12px;
  color: var(--dash-muted);
}

.todo__kind {
  margin-left: 6px;
  font-size: 12px;
  font-weight: 400;
  color: var(--el-text-color-secondary);
}

.todo__group-sum {
  font-variant-numeric: tabular-nums;
  font-weight: 400;
}

.todo__amount {
  margin-left: 6px;
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-regular);
  font-weight: 600;
}

.todo__score {
  font-weight: 500;
}

.todo__score.is-high {
  color: var(--dash-debt);
}

.todo__score.is-medium {
  color: var(--dash-billed);
}

/* 报告 */
.seg {
  display: flex;
  flex-wrap: wrap;
  gap: 2px;
  margin-bottom: 12px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--dash-line);
}

.week__nums {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
}

.week__nums div {
  display: flex;
  flex-direction: column;
  gap: 2px;
  font-size: 12px;
  color: var(--dash-muted);
}

.week__nums b {
  font-size: 17px;
  font-weight: 600;
  color: var(--dash-ink);
}

.week__risk {
  margin: 12px 0 0;
  font-size: 13px;
  line-height: 1.7;
}

.week__since {
  margin-top: 8px;
  font-size: 12px;
  color: var(--dash-muted);
}

/* 按渠道 */
.chan {
  display: grid;
  grid-template-columns: 96px minmax(0, 1fr) 150px;
  gap: 12px;
  align-items: center;
  padding: 7px 0;
  font-size: 13px;
}

.chan__name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.chan__bar {
  height: 8px;
  overflow: hidden;
  background: var(--dash-unbilled);
  border-radius: 4px;
}

.chan__fill {
  height: 100%;
  background: var(--dash-paid);
}

.chan__nums {
  display: flex;
  gap: 10px;
  justify-content: flex-end;
  white-space: nowrap;
}

.chan__nums span {
  font-size: 12px;
  color: var(--dash-muted);
}

/* 商机阶段 */
.stage {
  display: grid;
  grid-template-columns: 64px minmax(0, 1fr) 32px 76px;
  gap: 12px;
  align-items: center;
  padding: 5px 0;
  font-size: 13px;
}

.stage__track {
  height: 8px;
  overflow: hidden;
  background: var(--el-fill-color-light);
  border-radius: 4px;
}

.stage__fill {
  height: 100%;
  background: var(--el-color-primary-light-3);
  border-radius: 4px;
}

.stage.is-won .stage__fill {
  background: var(--dash-paid);
}

.stage.is-lost .stage__fill {
  background: var(--el-color-info-light-5);
}

.stage__count {
  font-weight: 600;
  text-align: right;
}

.stage__budget {
  font-size: 12px;
  color: var(--dash-muted);
  text-align: right;
}

@media (width <= 1200px) {
  .dash-main {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (width <= 900px) {
  .ask {
    grid-template-columns: 1fr 1fr;
  }

  .ask__item:nth-child(3) {
    border-left: 0;
  }

  .ask__item:nth-child(n + 3) {
    border-top: 1px solid var(--dash-line);
  }

  .dash-bottom {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (width <= 560px) {
  .ask {
    grid-template-columns: minmax(0, 1fr);
  }

  .ask__item + .ask__item {
    border-top: 1px solid var(--dash-line);
    border-left: 0;
  }

  .todo__row {
    grid-template-columns: minmax(0, 1fr) auto;
  }

  .todo__due {
    grid-column: 1 / -1;
  }

  .chan {
    grid-template-columns: 72px minmax(0, 1fr) 110px;
  }
}

/* P-03：《待催回款》胶囊切换 */
.collect__tabs {
  display: inline-flex;
  gap: 2px;
  padding: 2px;
  margin-bottom: 6px;
  background: var(--el-fill-color-light);
  border-radius: 6px;
}

.collect__tab {
  height: 24px;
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

/* E-24：行下催办话术预览 */
.todo__chase {
  list-style: none;
  margin: -2px 0 6px;
  padding: 8px 10px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  background: var(--el-fill-color-lighter);
}

.todo__chase-head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.todo__chase-text {
  margin-top: 4px;
  font-size: 13px;
  line-height: 1.7;
  color: var(--el-text-color-regular);
  white-space: pre-wrap;

  &.is-muted {
    color: var(--el-text-color-placeholder);
  }
}

/* E-52：批量完成弹窗 */
.batch-done__hint {
  margin-bottom: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

/* E-62：待办排序切换 */
.todo__sort {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  margin-left: auto;
  padding: 2px;
  background: var(--el-fill-color-light);
  border-radius: 6px;

  button {
    height: 22px;
    padding: 0 8px;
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

    &:disabled {
      opacity: 0.45;
      cursor: not-allowed;
    }
  }
}

.todo__sort-label {
  padding-left: 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
