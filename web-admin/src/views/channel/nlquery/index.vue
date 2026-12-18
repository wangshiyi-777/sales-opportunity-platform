<template>
  <ContentWrap>
    <div class="mb-8px text-13px text-[var(--el-text-color-secondary)]">
      只读问答：只识别下面几类问题，每类对应一段固定的 SQL，并会把用到的 SQL
      一并展示，口径透明、可核对。
    </div>
    <div class="mb-8px flex flex-wrap gap-8px">
      <el-tag
        v-for="item in options"
        :key="item.key"
        class="cursor-pointer"
        @click="ask(item.example)"
        >{{ item.label }}：{{ item.example }}</el-tag
      >
    </div>
    <div class="flex gap-8px">
      <el-input
        v-model="question"
        placeholder="例如：现在欠款多少"
        maxlength="500"
        clearable
        @keyup.enter="ask()"
      />
      <el-button
        type="primary"
        :loading="loading"
        v-hasPermi="['channel:nl-query:ask']"
        @click="ask()"
      >
        <Icon icon="ep:search" class="mr-5px" /> 问一下
      </el-button>
    </div>
  </ContentWrap>

  <ContentWrap v-if="result" class="mt-12px">
    <div class="mb-8px text-16px font-bold">{{ tidyAmounts(result.answer) }}</div>

    <el-table v-if="result.rows?.length" :data="result.rows" :stripe="true" max-height="360">
      <el-table-column
        v-for="column in columns"
        :key="column"
        :label="column"
        :prop="column"
        :align="isAmountColumn(column) ? 'right' : 'left'"
        min-width="130"
        show-overflow-tooltip
      >
        <template #default="{ row }">
          <span :class="{ 'nl-num': isAmountColumn(column) }">{{
            cellOf(column, row[column])
          }}</span>
        </template>
      </el-table-column>
    </el-table>
    <el-empty v-else description="没有查询到数据" :image-size="70" />

    <el-collapse v-if="result.sql" class="mt-12px">
      <el-collapse-item title="查看所用 SQL（口径透明）" name="sql">
        <pre class="nl-sql">{{ result.sql }}</pre>
      </el-collapse-item>
    </el-collapse>
  </ContentWrap>
</template>

<script setup lang="ts">
import { NlQueryApi, NlQueryResult } from '@/api/channel/nlquery'
import { formatMoneyExact } from '../components/useChannelFormat'
import { tidyAmounts } from '../components/useMoneyText'


defineOptions({ name: 'ChannelNlQuery' })

const message = useMessage()
const loading = ref(false)
const question = ref('')
const result = ref<NlQueryResult | null>(null)

const options = computed(() => result.value?.supportedIntents ?? [])
const columns = computed(() => {
  const rows = result.value?.rows
  return rows && rows.length ? Object.keys(rows[0]) : []
})

/**
 * 金额列判定：先排除「个数 / 条数」这类计数列，再按业务词根识别金额。
 * 问答结果里的真实列名是「开发成本差额 / 实际收款差额 / 已还 / 尚欠 / 缺价项目」——
 * genui 的 resolveUnit 词表覆盖不到「差额 / 已还 / 收款」，还会把「缺价项目」当成金额，所以单独判定。
 */
const COUNT_COL = /(数量|个数|项目|条数|笔数|单数|次数|天数|人数|占比|率|编号|号|日期|时间)$/
const AMOUNT_COL =
  /(金额|差额|余额|欠|已还|待还|应收|应付|已收|实收|收款|未收|到账|回款|开票|价|总额|成本|利润|毛利|元|万)/
const isAmountColumn = (column: string) =>
  !COUNT_COL.test(column) && AMOUNT_COL.test(column)
const cellOf = (column: string, value: unknown) =>
  isAmountColumn(column) ? formatMoneyExact(value as number | string | null) : value ?? '—'

const ask = async (preset?: string) => {
  const text = preset ?? question.value
  if (!text || !text.trim()) {
    message.warning('请输入问题')
    return
  }
  loading.value = true
  try {
    result.value = await NlQueryApi.ask(text.trim())
  } finally {
    loading.value = false
  }
}

onMounted(() => ask('现在欠款多少'))
</script>

<style scoped>
.nl-num {
  font-variant-numeric: tabular-nums;
}
.nl-sql {
  white-space: pre-wrap;
  word-break: break-all;
  font-size: 12px;
  line-height: 1.6;
  margin: 0;
}
</style>
