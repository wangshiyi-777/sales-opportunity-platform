<template>
  <ContentWrap>
    <div class="mb-8px flex items-center gap-8px">
      <el-date-picker
        v-model="date"
        type="date"
        value-format="YYYY-MM-DD"
        placeholder="选择回看日期"
        class="!w-200px"
      />
      <el-button type="primary" :loading="loading" @click="load">回看</el-button>
    </div>

    <el-descriptions v-if="snapshot" :column="2" border class="mb-12px">
      <el-descriptions-item label="回看日期">{{ snapshot.date }}</el-descriptions-item>
      <el-descriptions-item label="商机总数">{{ snapshot.totalCount }}</el-descriptions-item>
      <el-descriptions-item label="截至该日本方合同额">
        {{ formatMoneyExact(snapshot.contractAmount) }}
      </el-descriptions-item>
    </el-descriptions>

    <el-table v-if="snapshot" :data="stageRows" :stripe="true">
      <el-table-column label="阶段" min-width="160">
        <template #default="{ row }">{{ stageLabel(row.stage) }}</template>
      </el-table-column>
      <el-table-column label="商机数量" prop="count" min-width="120" align="right" />
      <template #empty><el-empty description="该日期没有商机数据" :image-size="80" /></template>
    </el-table>

    <el-alert
      v-if="snapshot?.note"
      :title="snapshot.note"
      type="info"
      :closable="false"
      class="mt-12px"
    />
  </ContentWrap>
</template>

<script setup lang="ts">
import { StateAt, StateAtApi } from '@/api/channel/stateat'
import { formatMoneyExact } from '../components/useChannelFormat'

defineOptions({ name: 'ChannelStateAt' })

const date = ref(new Date().toISOString().slice(0, 10))
const snapshot = ref<StateAt | null>(null)
const loading = ref(false)

const STAGE_LABELS: Record<string, string> = {
  new: '新商机',
  discovery: '需求挖掘',
  proposal: '方案',
  quotation: '报价',
  negotiation: '谈判',
  won: '已赢单',
  lost: '已丢单'
}
const stageLabel = (stage: string) => STAGE_LABELS[stage] ?? stage

const stageRows = computed(() =>
  snapshot.value
    ? Object.entries(snapshot.value.stageCounts).map(([stage, count]) => ({ stage, count }))
    : []
)

const load = async () => {
  loading.value = true
  try {
    snapshot.value = await StateAtApi.get(date.value)
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>
