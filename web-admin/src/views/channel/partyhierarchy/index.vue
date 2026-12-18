<template>
  <ContentWrap>
    <div class="mb-12px flex items-center justify-between">
      <span class="text-13px text-[var(--el-text-color-secondary)]"
        >下级渠道欠款汇总到上级渠道，上级自身欠款一并计入。上级在「基础资料 →
        参与主体」编辑渠道时设置。</span
      >
      <el-button @click="getData"> <Icon icon="ep:refresh" class="mr-5px" /> 刷新 </el-button>
    </div>
    <el-row :gutter="12">
      <el-col :xs="24" :md="8">
        <el-card shadow="never">
          <template #header>渠道层级</template>
          <el-tree
            :data="tree"
            :props="{ label: 'name', children: 'children' }"
            default-expand-all
          />
        </el-card>
      </el-col>
      <el-col :xs="24" :md="16">
        <el-skeleton v-if="firstLoading" :rows="8" animated />
        <el-table v-else v-loading="loading" :data="debt" :stripe="true">
          <el-table-column type="expand">
            <template #default="{ row }">
              <el-table :data="row.children" size="small" class="pl-40px">
                <el-table-column label="下级渠道" prop="channelName" min-width="140" />
                <el-table-column label="欠款" align="right" class-name="money-col" min-width="120">
                  <template #default="{ row: child }">{{
                    formatMoneyExact(child.owedAmount)
                  }}</template>
                </el-table-column>
                <el-table-column
                  label="已还款"
                  align="right"
                  class-name="money-col"
                  min-width="120"
                >
                  <template #default="{ row: child }">{{
                    formatMoneyExact(child.repaidAmount)
                  }}</template>
                </el-table-column>
                <el-table-column label="还欠" align="right" class-name="money-col" min-width="120">
                  <template #default="{ row: child }">{{
                    formatMoneyExact(child.outstandingAmount)
                  }}</template>
                </el-table-column>
                <el-table-column label="项目数" prop="projectCount" width="80" />
              </el-table>
            </template>
          </el-table-column>
          <el-table-column label="上级渠道" prop="channelName" min-width="150" />
          <el-table-column label="自身还欠" align="right" class-name="money-col" min-width="120">
            <template #default="{ row }">{{ formatMoneyExact(row.ownOutstanding) }}</template>
          </el-table-column>
          <el-table-column label="下级还欠" align="right" class-name="money-col" min-width="120">
            <template #default="{ row }">{{ formatMoneyExact(row.childrenOutstanding) }}</template>
          </el-table-column>
          <el-table-column label="合计还欠" align="right" class-name="money-col" min-width="130">
            <template #default="{ row }">
              <b>{{ formatMoneyExact(row.totalOutstanding) }}</b>
            </template>
          </el-table-column>
          <el-table-column label="项目数" width="90">
            <template #default="{ row }">{{
              row.ownProjectCount + row.childrenProjectCount
            }}</template>
          </el-table-column>
          <template #empty>
            <el-empty description="暂无欠款数据" :image-size="80" />
          </template>
        </el-table>
        <!-- 有欠款却总数为负：说明某渠道「已还」超过了「应还」，多半是还款记多了或是重复登记 -->
        <el-alert
          v-if="negativeParents.length"
          type="warning"
          :closable="false"
          show-icon
          class="mt-8px"
          :title="
            negativeParents.join('、') + ' 的合计还欠为负，去欠款页核对一下「已还」是不是记多了'
          "
        />
      </el-col>
    </el-row>
  </ContentWrap>
</template>

<script setup lang="ts">
import {
  PartyHierarchyApi,
  PartyHierarchyDebt,
  PartyHierarchyNode
} from '@/api/channel/partyhierarchy'
import { formatMoneyExact } from '../components/useChannelFormat'

/** 合计还欠为负的上级：已还超过应还，通常是还款登记多了 */
const negativeParents = computed(() =>
  debt.value
    .filter((row) => Number(row.totalOutstanding ?? 0) < 0)
    .map((row) => row.channelName || '未命名渠道')
)

defineOptions({ name: 'ChannelPartyHierarchy' })

const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const tree = ref<PartyHierarchyNode[]>([])
const debt = ref<PartyHierarchyDebt[]>([])

const getData = async () => {
  loading.value = true
  try {
    const [treeData, debtData] = await Promise.all([
      PartyHierarchyApi.tree(),
      PartyHierarchyApi.debt()
    ])
    tree.value = treeData
    debt.value = debtData
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

onMounted(getData)
</script>

<style scoped>
/* R7-15：金额列右对齐 + 等宽数字，扫表时位数对齐 */
:deep(.money-col .cell) {
  font-variant-numeric: tabular-nums;
}
</style>
