<template>
  <el-tab-pane name="suggest">
    <template #label>
      归属
      <el-badge
        v-if="pendingSuggestions.length"
        :value="pendingSuggestions.length"
        class="ml-5px"
      />
    </template>
    <!-- 这条推荐是怎么来的 -->
    <div v-if="suggestTrace" class="dev-card mb-12px">
      <div class="dev-card__head">
        <span class="dev-card__title">这条推荐是怎么来的</span>
        <span class="dev-subtitle">分析完成后自动推荐</span>
      </div>
      <div class="dev-flow">
        <div class="dev-flow__item">
          <div class="dev-flow__label">候选池</div>
          <div class="dev-flow__value"
            >{{ (suggestTrace.pool?.project ?? 0) + (suggestTrace.pool?.opportunity ?? 0) }} 个</div
          >
          <div class="dev-subtitle"
            >项目 {{ suggestTrace.pool?.project ?? 0 }} · 赢单待转项目
            {{ suggestTrace.pool?.opportunity ?? 0 }}</div
          >
        </div>
        <div class="dev-flow__arrow">→</div>
        <div class="dev-flow__item">
          <div class="dev-flow__label">规则打分</div>
          <div class="dev-flow__value">{{ suggestTrace.scored ?? 0 }} 个得分</div>
          <div class="dev-subtitle">名称、拼音、客户、同组</div>
        </div>
        <div class="dev-flow__arrow">→</div>
        <div class="dev-flow__item">
          <div class="dev-flow__label">交给 AI</div>
          <div class="dev-flow__value">前 {{ suggestTrace.sentToAi ?? 0 }} 个</div>
          <div class="dev-subtitle"
            >另有 {{ suggestTrace.zeroScore ?? 0 }} 个得 0 分，没交给 AI</div
          >
        </div>
        <div class="dev-flow__arrow">→</div>
        <div class="dev-flow__item">
          <div class="dev-flow__label">判定</div>
          <div class="dev-flow__value">
            <template v-if="suggestTrace.ai?.verdict === 'picked'"
              >选中 1 个 · {{ Math.round((suggestTrace.ai.confidence ?? 0) * 100) }}%</template
            >
            <template v-else-if="suggestTrace.ai?.verdict === 'none'">AI 认为都不对</template>
            <template v-else>没让 AI 判定</template>
          </div>
          <div class="dev-subtitle">
            <template v-if="suggestTrace.ai?.verdict === 'picked'">
              {{
                suggestTrace.ai.agreesWithRuleTop
                  ? '规则第 1 名，AI 同意'
                  : 'AI 选了规则第 1 名以外的候选'
              }}
            </template>
            <template v-else>{{ suggestTrace.ai?.reason }}</template>
          </div>
        </div>
        <div class="dev-flow__arrow">→</div>
        <div class="dev-flow__item">
          <div class="dev-flow__label">等你确认</div>
          <div class="dev-flow__value">{{
            suggestTrace.autoConfirmable ? '可批量确认' : '需逐个看'
          }}</div>
          <div class="dev-subtitle">{{ suggestTrace.autoConfirmRule }}</div>
        </div>
      </div>
    </div>

    <el-alert
      v-if="repository.aiJudgeReason && !pendingSuggestions.some((s) => s.aiPicked)"
      type="warning"
      :closable="false"
      class="mb-12px"
      :title="`AI 认为都不是：${repository.aiJudgeReason}`"
    />
    <div v-if="topSuggestion" class="dev-suggest__card">
      <div class="dev-suggest__head">
        <b>{{ topSuggestion.candidateName }}</b>
        <el-tag
          size="small"
          :type="topSuggestion.candidateType === 'opportunity' ? 'warning' : 'info'"
          >{{
            topSuggestion.candidateType === 'opportunity' ? '商机 · 确认后自动转项目' : '项目'
          }}</el-tag
        >
        <span class="dev-detail__spacer"></span>
        <span
          >把握度
          {{
            topSuggestion.aiConfidence != null
              ? (Number(topSuggestion.aiConfidence) * 100).toFixed(0) + '%'
              : confidenceLabel(topSuggestion.ruleScore)
          }}</span
        >
      </div>
      <div class="dev-detail__muted">
        客户 {{ topSuggestion.customer || '—' }} · 渠道 {{ topSuggestion.channel || '—' }} ·
        {{ topSuggestion.stage || '—' }}
        <template v-if="topSuggestion.amount"> · 合同额 {{ topSuggestion.amount }}</template>
        <template v-if="topSuggestion.signedDate"> · 签约 {{ topSuggestion.signedDate }}</template>
      </div>
      <div class="dev-detail__muted">已挂仓库：{{ topSuggestion.attachedRepos || '无' }}</div>
      <div v-if="topSuggestion.reason" class="dev-suggest__reason"
        >AI 理由：{{ topSuggestion.reason }}</div
      >
      <div v-if="topSuggestion.breakdown?.length" class="dev-suggest__hits">
        <div class="dev-subtitle">每个分数都写明是哪段文字对上的：</div>
        <div v-for="(item, index) in topSuggestion.breakdown" :key="index" class="dev-subtitle">
          +{{ item.points }} {{ item.rule }}：<b>{{ item.text }}</b
          >（{{ item.where }}）
        </div>
      </div>
      <div v-if="topSuggestion.autoConfirmReason" class="dev-subtitle mt-5px">
        能否批量确认：{{ topSuggestion.autoConfirmReason }}
      </div>
      <div class="mt-8px">
        <el-button v-if="canWrite" type="primary" @click="emit('confirmSuggestion', topSuggestion)"
          >确认挂到这里</el-button
        >
        <el-button
          v-if="topSuggestion.candidateType === 'opportunity'"
          link
          type="primary"
          @click="emit('openOpportunity', { id: topSuggestion.candidateId })"
          >打开商机</el-button
        >
      </div>
    </div>

    <div class="dev-detail__block-title mt-12px">其他候选</div>
    <div v-for="item in otherSuggestions" :key="item.id" class="dev-suggest__row">
      <div>
        <b>{{ item.candidateName }}</b>
        <el-tag
          size="small"
          class="ml-5px"
          :type="item.candidateType === 'opportunity' ? 'warning' : 'info'"
          >{{ item.candidateType === 'opportunity' ? '商机' : '项目' }}</el-tag
        >
        <div class="dev-detail__muted">
          {{ item.customer || '—' }} · {{ item.stage || '—' }}
          <template v-if="item.attachedRepos"> · {{ item.attachedRepos }}</template>
        </div>
        <div v-if="item.aiVerdict === 'rejected' && item.reason" class="dev-subtitle">
          AI 没选它：{{ item.reason }}
        </div>
        <div v-if="item.autoConfirmReason" class="dev-subtitle">{{ item.autoConfirmReason }}</div>
        <div v-if="item.breakdown?.length" class="dev-subtitle">
          <span v-for="(hit, index) in item.breakdown" :key="index" class="mr-8px"
            >+{{ hit.points }} {{ hit.rule }}：{{ hit.text }}（{{ hit.where }}）</span
          >
        </div>
      </div>
      <el-button v-if="canWrite" size="small" @click="emit('confirmSuggestion', item)"
        >挂到这里</el-button
      >
    </div>
    <el-empty v-if="!suggestions.length" description="没有推荐，手动挂到项目" :image-size="60" />

    <div class="dev-suggest__search">
      <span>都不对？</span>
      <el-input
        v-model="model.searchKeyword"
        placeholder="搜索项目或商机…"
        clearable
        class="!w-320px"
        @keyup.enter="emit('searchCandidates')"
      />
      <el-button @click="emit('searchCandidates')">搜索</el-button>
      <el-button v-if="canWrite" @click="emit('more', 'shelved')">搁置</el-button>
      <el-button v-if="canWrite" @click="emit('more', 'internal')">设为内部项目</el-button>
    </div>
    <div
      v-for="item in candidates"
      :key="item.candidateType + '#' + item.candidateId"
      class="dev-suggest__row"
    >
      <div>
        <b>{{ item.candidateName }}</b>
        <el-tag
          size="small"
          class="ml-5px"
          :type="item.candidateType === 'opportunity' ? 'warning' : 'info'"
          >{{ item.candidateType === 'opportunity' ? '商机' : '项目' }}</el-tag
        >
        <div class="dev-detail__muted">{{ item.customer || '—' }} · {{ item.stage || '—' }}</div>
      </div>
      <el-button v-if="canWrite" size="small" @click="emit('confirmCandidate', item)"
        >挂到这里</el-button
      >
    </div>
  </el-tab-pane>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { confidenceLabel } from '../dev/devLabels'

/**
 * 仓库抽屉「归属」页签（从 DevRepositoryOverviewPane.vue 机械抽出，结构与类名原样搬）：
 * 推荐来源（这条推荐是怎么来的）+ 推荐候选 + 手动搜索项目/商机。动作通过 emit 交回父组件。
 */
defineOptions({ name: 'DevRepositorySuggestPane' })

const emit = defineEmits<{
  confirmSuggestion: [item: any]
  confirmCandidate: [item: any]
  more: [command: string]
  searchCandidates: []
  openOpportunity: [payload: { id: number }]
}>()
const model = defineModel<{ searchKeyword: string }>({ default: () => ({ searchKeyword: '' }) })
const props = defineProps<{
  repository: any
  suggestTrace: any
  suggestions: any[]
  candidates: any[]
  canWrite: boolean
}>()

const pendingSuggestions = computed(() => props.suggestions.filter((item) => !item.confirmed))
const topSuggestion = computed(
  () => pendingSuggestions.value.find((item) => item.aiPicked) ?? pendingSuggestions.value[0]
)
const otherSuggestions = computed(() =>
  pendingSuggestions.value.filter((item) => item !== topSuggestion.value).slice(0, 5)
)
</script>

<style scoped lang="scss">
@use './drawer.scss';
</style>
