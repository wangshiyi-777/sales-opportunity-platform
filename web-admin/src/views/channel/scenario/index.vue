<template>
  <ContentWrap>
    <div class="mb-8px flex items-center justify-between">
      <span class="text-13px text-[var(--el-text-color-secondary)]"
        >同时改动多个项目的三价，预估各渠道欠款接单前后。只读，不落库。</span
      >
      <div>
        <el-button @click="addRow"><Icon icon="ep:plus" class="mr-5px" />添加项目</el-button>
        <el-button
          type="primary"
          :loading="loading"
          @click="run"
          v-hasPermi="['channel:scenario:query']"
        >
          开始推演
        </el-button>
      </div>
    </div>

    <el-table :data="rows" :stripe="true">
      <el-table-column label="渠道" min-width="200">
        <template #default="{ row }">
          <ChannelPartySelect v-model="row.channelPartyId" placeholder="搜索渠道主体" />
        </template>
      </el-table-column>
      <el-table-column label="成本价" min-width="130">
        <template #default="{ row }"
          ><el-input v-model="row.costPrice" placeholder="元"
        /></template>
      </el-table-column>
      <el-table-column label="约定价" min-width="130">
        <template #default="{ row }"
          ><el-input v-model="row.agreedPrice" placeholder="元"
        /></template>
      </el-table-column>
      <el-table-column label="预计合同价" min-width="130">
        <template #default="{ row }">
          <el-input v-model="row.expectedContractAmount" placeholder="元" />
        </template>
      </el-table-column>
      <el-table-column label="操作" width="80" align="center">
        <template #default="{ $index }">
          <el-button link type="danger" @click="rows.splice($index, 1)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
  </ContentWrap>

  <ContentWrap v-if="result">
    <div class="mb-8px font-600">推演结果</div>
    <el-descriptions :column="3" border class="mb-12px">
      <el-descriptions-item label="推演前欠款合计">
        {{ formatMoneyExact(result.totalCurrentDebt) }}
      </el-descriptions-item>
      <el-descriptions-item label="本次新增差额">
        {{ formatMoneyExact(result.totalNewGap) }}
      </el-descriptions-item>
      <el-descriptions-item label="推演后欠款合计">
        {{ formatMoneyExact(result.totalAfterDebt) }}
      </el-descriptions-item>
    </el-descriptions>

    <el-table :data="result.projects" :stripe="true" class="mb-12px">
      <el-table-column label="渠道" min-width="150">
        <template #default="{ row }">{{ row.channelName || '未指定渠道' }}</template>
      </el-table-column>
      <el-table-column label="开发成本差额" min-width="140" align="right">
        <template #default="{ row }">{{ formatMoneyExact(row.costGap) }}</template>
      </el-table-column>
      <el-table-column label="实际收款差额" min-width="140" align="right">
        <template #default="{ row }">{{ formatMoneyExact(row.collectionGap) }}</template>
      </el-table-column>
      <el-table-column label="计入欠款差额" min-width="130" align="right">
        <template #default="{ row }">{{ formatMoneyExact(row.projectGap) }}</template>
      </el-table-column>
      <el-table-column label="渠道推演前欠款" min-width="140" align="right">
        <template #default="{ row }">{{ formatMoneyExact(row.currentChannelDebt) }}</template>
      </el-table-column>
      <el-table-column label="渠道推演后欠款" min-width="140" align="right">
        <template #default="{ row }">
          <span
            :class="{
              'text-[var(--el-color-danger)]': row.afterChannelDebt > row.currentChannelDebt
            }"
          >
            {{ formatMoneyExact(row.afterChannelDebt) }}
          </span>
        </template>
      </el-table-column>
    </el-table>

    <el-table :data="result.channels" :stripe="true">
      <el-table-column label="渠道" min-width="150">
        <template #default="{ row }">{{ row.channelName || '未指定渠道' }}</template>
      </el-table-column>
      <el-table-column label="推演前欠款" min-width="140" align="right">
        <template #default="{ row }">{{ formatMoneyExact(row.currentDebt) }}</template>
      </el-table-column>
      <el-table-column label="本次新增" min-width="140" align="right">
        <template #default="{ row }">{{ formatMoneyExact(row.newGap) }}</template>
      </el-table-column>
      <el-table-column label="推演后欠款" min-width="140" align="right">
        <template #default="{ row }">{{ formatMoneyExact(row.afterDebt) }}</template>
      </el-table-column>
      <template #empty><el-empty description="暂无渠道数据" :image-size="60" /></template>
    </el-table>
  </ContentWrap>
</template>

<script setup lang="ts">
import { ScenarioApi, ScenarioProjectInput, ScenarioSimulate } from '@/api/channel/scenario'
import ChannelPartySelect from '../debt/PartySelect.vue'
import { formatMoneyExact } from '../components/useChannelFormat'

defineOptions({ name: 'ChannelScenario' })

const message = useMessage()
const loading = ref(false)
const result = ref<ScenarioSimulate | null>(null)
const rows = ref<ScenarioProjectInput[]>([emptyRow()])

function emptyRow(): ScenarioProjectInput {
  return { channelPartyId: null, costPrice: '', agreedPrice: '', expectedContractAmount: '' }
}

const addRow = () => rows.value.push(emptyRow())

const toNumber = (value: any): number | null => {
  if (value === undefined || value === null || value === '') return null
  const num = Number(String(value).replace(/,/g, ''))
  return Number.isNaN(num) ? null : num
}

const run = async () => {
  const projects = rows.value
    .map((row) => ({
      channelPartyId: row.channelPartyId ?? null,
      costPrice: toNumber(row.costPrice),
      agreedPrice: toNumber(row.agreedPrice),
      expectedContractAmount: toNumber(row.expectedContractAmount)
    }))
    .filter(
      (row) =>
        row.costPrice !== null || row.agreedPrice !== null || row.expectedContractAmount !== null
    )
  if (!projects.length) {
    message.warning('请至少填写一个项目的三价')
    return
  }
  loading.value = true
  try {
    result.value = await ScenarioApi.simulate(projects)
  } finally {
    loading.value = false
  }
}
</script>
