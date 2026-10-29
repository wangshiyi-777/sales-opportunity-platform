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
      <el-table-column label="合同额" min-width="140">
        <template #default="{ row }">{{ formatAmount(row.amount, '') }}</template>
      </el-table-column>
      <el-table-column label="平均回款天数" width="130">
        <template #default="{ row }">
          {{ row.avgCollectionDays == null ? '-' : row.avgCollectionDays + ' 天' }}
        </template>
      </el-table-column>
      <el-table-column label="平均账期天数" width="130">
        <template #default="{ row }">
          {{ row.avgPaymentTermDays == null ? '-' : row.avgPaymentTermDays + ' 天' }}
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
import { formatAmount } from '../components/useChannelFormat'

defineOptions({ name: 'ChannelPaymentTerm' })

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
