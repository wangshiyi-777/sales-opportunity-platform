<template>
  <ContentWrap>
    <div class="mb-12px flex items-center justify-between">
      <span class="text-13px text-[var(--el-text-color-secondary)]"
        >按本方合同应收计划期数分桶，统计各付款条款下的平均回款天数（到账时间 − 签约日期）。</span
      >
      <el-button @click="getData"> <Icon icon="ep:refresh" class="mr-5px" /> 刷新 </el-button>
    </div>
    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table v-else v-loading="loading" :data="buckets" :stripe="true">
      <el-table-column label="付款条款" prop="label" min-width="150" />
      <el-table-column label="合同数" prop="contractCount" width="100" />
      <el-table-column label="应收期数" prop="planCount" width="100" />
      <el-table-column label="合同额" align="right" class-name="ch-num" min-width="160">
        <template #default="{ row }">{{ formatMoneyExact(row.amount) }}</template>
      </el-table-column>
      <el-table-column label="平均回款天数" width="130">
        <template #default="{ row }">
          {{ row.avgCollectionDays == null ? '—' : row.avgCollectionDays + ' 天' }}
          <!-- 明显慢于其它桶的：谈付款条款时就是它最该改，直接标出来 -->
          <div v-if="isSlowest(row)" class="term-slow">最慢的一档</div>
        </template>
      </el-table-column>
      <el-table-column label="平均账期天数" width="130">
        <template #default="{ row }">
          {{ row.avgPaymentTermDays == null ? '—' : row.avgPaymentTermDays + ' 天' }}
        </template>
      </el-table-column>
      <template #empty>
        <el-empty description="暂无本方合同数据" :image-size="80" />
      </template>
    </el-table>
  </ContentWrap>
</template>

<script setup lang="ts">
import { PaymentTermApi, PaymentTermBucket } from '@/api/channel/paymentterm'
import { formatMoneyExact } from '../components/useChannelFormat'

defineOptions({ name: 'ChannelPaymentTerm' })

// 回款天数最多、且至少比最快那档多出 7 天的桶才算「最慢」；差异太小时不标，避免噪声
const isSlowest = (row: PaymentTermBucket): boolean => {
  if (row.avgCollectionDays == null) return false
  const values = buckets.value
    .map((item) => (item.avgCollectionDays == null ? null : Number(item.avgCollectionDays)))
    .filter((value): value is number => value != null)
  if (values.length < 2) return false
  const max = Math.max(...values)
  const min = Math.min(...values)
  return Number(row.avgCollectionDays) === max && max - min >= 7
}

const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const buckets = ref<PaymentTermBucket[]>([])

const getData = async () => {
  loading.value = true
  try {
    buckets.value = await PaymentTermApi.analysis()
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

onMounted(getData)
</script>

<style lang="scss" scoped>
.term-slow {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-color-warning-dark-2);
}
</style>
