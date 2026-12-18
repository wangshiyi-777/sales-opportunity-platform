<template>
  <section v-if="isGroupTab('contract')" id="opp-section-contract" class="opp-section">
    <div class="opp-section__head">
      <span class="opp-section__title">合同 {{ contracts.length }}</span>
      <span class="opp-section__actions">
        <el-button
          link
          type="primary"
          size="small"
          v-hasPermi="['channel:contract:create']"
          @click="emit('add', 'upstream')"
        >
          <Icon icon="ep:document" class="mr-4px" /> 登记渠道/客户合同
        </el-button>
        <el-button
          link
          type="primary"
          size="small"
          v-hasPermi="['channel:contract:create']"
          @click="emit('add', 'own')"
        >
          <Icon icon="ep:document-add" class="mr-4px" /> 新建本方合同
        </el-button>
        <el-button
          v-if="showArchive"
          link
          type="primary"
          size="small"
          v-hasPermi="['channel:contract:update']"
          @click="emit('archive')"
        >
          <Icon icon="ep:upload-filled" class="mr-4px" /> 上传盖章合同
        </el-button>
      </span>
    </div>
    <!--
      E-30：上下游对照——同一单最有用的两件事：上游定了多少钱、本方签了多少钱、差多少。
      只有一侧有合同时，用一行小字点明「本方还没签」而不是一片空白。
    -->
    <div v-if="hasAny" class="ct-pair" :class="{ 'is-warn': pairWarning }">
      <button type="button" class="ct-pair__side" @click="emit('openSide', 'upstream')">
        <span class="ct-pair__label">上游 / 渠道合同</span>
        <b class="ct-pair__amount">{{ upstream ? formatWan(upstream.amount) : '未签' }}</b>
        <span class="ct-pair__meta">
          {{
            upstream
              ? (upstream.name || '未命名') + ' · ' + statusText(upstream.status)
              : '还没登记上游合同'
          }}
        </span>
      </button>
      <span class="ct-pair__diff">
        <span v-if="diff != null" :class="{ 'is-bad': diff > 0 }">差 {{ formatWan(diff) }}</span>
        <span v-else class="muted">—</span>
      </span>
      <button type="button" class="ct-pair__side" @click="emit('openSide', 'own')">
        <span class="ct-pair__label">本方合同</span>
        <b class="ct-pair__amount">{{ own ? formatWan(own.amount) : '未签' }}</b>
        <span class="ct-pair__meta">
          {{
            own
              ? (own.name || '未命名') + ' · ' + statusText(own.status)
              : '本方还没签，钱到手前不许开工'
          }}
        </span>
      </button>
    </div>
    <div v-if="pairWarning" class="ct-pair__warn">{{ pairWarning }}</div>

    <el-table v-if="contracts.length" :data="contracts" class="ch-table" size="small">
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
            @click="emit('edit', scope.row.id)"
          >
            编辑
          </el-button>
          <el-button
            v-if="scope.row.status === 'draft'"
            link
            type="primary"
            v-hasPermi="['channel:contract:update']"
            @click="emit('party', scope.row)"
          >
            签署主体
          </el-button>
          <el-button
            v-if="['draft', 'pending_sign'].includes(scope.row.status)"
            link
            type="primary"
            v-hasPermi="['channel:contract:change-status']"
            @click="emit('status', scope.row)"
          >
            {{ contractActionLabel(scope.row.status) }}
          </el-button>
          <el-button
            v-if="scope.row.kind === 'own' && scope.row.status !== 'void'"
            link
            type="primary"
            v-hasPermi="['channel:receivable-plan:create']"
            @click="emit('addPlan', scope.row.id)"
          >
            加应收
          </el-button>
          <!-- 18. 按年合同：已签的也能补标，到期前提醒续签与开票 -->
          <el-button
            v-if="scope.row.kind === 'own' && scope.row.status !== 'void'"
            link
            :type="scope.row.annual ? 'success' : 'info'"
            v-hasPermi="['channel:contract:update']"
            @click="emit('annual', scope.row)"
          >
            {{ scope.row.annual ? '按年合同' : '设为按年' }}
          </el-button>
          <el-dropdown
            v-if="scope.row.status === 'signed'"
            v-hasPermi="['channel:contract:change-status']"
            trigger="click"
            @command="emit('command', $event, scope.row)"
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
</template>

<script setup lang="ts">
import type { Contract } from '@/api/channel/contract'
import { DICT_TYPE } from '@/utils/dict'
import { formatWan } from '../../components/useChannelFormat'

/** 「签」组：合同列表（上传盖章入口只在「签」组出现，与旧逻辑一致） */
defineOptions({ name: 'ProjectContractPanel' })

const props = defineProps<{
  contracts: Contract[]
  isGroupTab: (tab: string) => boolean
  showArchive?: boolean
}>()
const emit = defineEmits<{
  add: [kind: 'own' | 'upstream']
  edit: [id: number]
  party: [row: Contract]
  status: [row: Contract]
  addPlan: [contractId: number]
  annual: [row: Contract]
  command: [command: string, row: Contract]
  archive: []
  /** E-30：点上下游任一侧，跳去合同台账看原始单据 */
  openSide: [kind: 'upstream' | 'own']
}>()

// E-30：上下游对照。取「最近一份已签」的那一侧做代表，没有就取最新一份
const signedFirst = (rows: Contract[]) => rows.find((row) => row.status === 'signed') ?? rows[0]

const upstreamRows = computed(() => props.contracts.filter((row) => row.kind !== 'own'))
const ownRows = computed(() => props.contracts.filter((row) => row.kind === 'own'))
const upstream = computed(() =>
  upstreamRows.value.length ? signedFirst(upstreamRows.value) : null
)
const own = computed(() => (ownRows.value.length ? signedFirst(ownRows.value) : null))
const hasAny = computed(() => !!upstream.value || !!own.value)

const amountOf = (row?: Contract | null) => (row?.amount == null ? null : Number(row.amount))
const diff = computed(() => {
  const up = amountOf(upstream.value)
  const ow = amountOf(own.value)
  if (up == null || ow == null) return null
  return Math.round((up - ow) * 100) / 100
})

/** 一句人话的提醒：本方没签 / 本方比上游少签 都是要补合同的信号 */
const pairWarning = computed(() => {
  if (!upstream.value) return ''
  if (!own.value) return '上游已定、本方还没签：这单不能开工，先去谈本方合同'
  if (diff.value != null && diff.value > 0)
    return `本方合同比上游少 ${formatWan(diff.value)}，差额要么补合同要么走变更`
  return ''
})

const STATUS_TEXT: Record<string, string> = {
  draft: '草稿',
  pending_sign: '待签署',
  signed: '已签',
  terminated: '已终止',
  void: '已作废'
}
const statusText = (status?: string) => STATUS_TEXT[status ?? ''] ?? (status || '未知')

const CONTRACT_ACTION: Record<string, string> = {
  draft: '提交签署',
  pending_sign: '标记签署',
  signed: '终止'
}
const contractActionLabel = (status?: string) => CONTRACT_ACTION[status ?? ''] ?? '状态'
</script>

<style scoped src="./section.css"></style>

<style scoped lang="scss">
/* E-30：上下游对照条 */
.ct-pair {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 120px minmax(0, 1fr);
  gap: 10px;
  align-items: stretch;
  margin-bottom: 8px;
  padding: 10px 12px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: var(--el-bg-color);

  &.is-warn {
    border-color: var(--el-color-warning-light-5);
    background: var(--el-color-warning-light-9);
  }
}

.ct-pair__side {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
  text-align: left;
  background: transparent;
  border: none;
  cursor: pointer;

  &:hover .ct-pair__amount {
    color: var(--el-color-primary);
  }
}

.ct-pair__label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.ct-pair__amount {
  font-size: 16px;
  font-weight: 600;
  color: var(--el-text-color-primary);
  font-variant-numeric: tabular-nums;
}

.ct-pair__meta {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ct-pair__diff {
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
  border-left: 1px solid var(--el-border-color-lighter);
  border-right: 1px solid var(--el-border-color-lighter);

  .is-bad {
    color: var(--el-color-danger);
    font-weight: 600;
  }
}

.ct-pair__warn {
  margin: -2px 0 8px;
  font-size: 12px;
  color: var(--el-color-warning-dark-2);
}

.muted {
  color: var(--el-text-color-placeholder);
}

html[data-ui-edition='liquid'] .ct-pair {
  padding: 10px 0;
  background: transparent;
  border: 0;
  border-bottom: 1px solid var(--ap-line-soft, var(--el-border-color-lighter));
  border-radius: 0;
}
</style>
