<template>
  <ContentWrap>
    <el-alert
      type="info"
      :closable="false"
      show-icon
      class="mb-8px"
      title="上传盖章合同后会自动看图识别合同金额并预填（可修改）；没有可用看图模型时请手工填写，系统会与合同额比对并给出是否一致。"
    />
    <div class="mb-8px flex items-center justify-between">
      <span class="text-13px text-[var(--el-text-color-secondary)]"
        >上传盖章合同 → 自动识别金额 → 与系统合同额比对。</span
      >
      <el-button type="primary" plain v-hasPermi="['channel:contract:update']" @click="openForm">
        <Icon icon="ep:upload-filled" class="mr-5px" /> 上传合同归档
      </el-button>
    </div>

    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <div
      v-else
      class="archive-table-wrap"
      :class="{ cd: isLiquid }"
      :data-glass="isLiquid ? 'table' : undefined"
    >
      <el-table v-loading="loading" :data="list" :stripe="true">
        <el-table-column label="合同" min-width="180">
          <template #default="{ row }">{{ row.contractName || '—' }}</template>
        </el-table-column>
        <el-table-column label="系统合同额" width="140" align="right">
          <template #default="{ row }">{{ formatMoneyExact(row.contractAmount) }}</template>
        </el-table-column>
        <el-table-column label="填写金额" width="140" align="right">
          <template #default="{ row }">{{ formatMoneyExact(row.recognizedAmount) }}</template>
        </el-table-column>
        <el-table-column label="核对结果" width="120" align="center">
          <template #default="{ row }">
            <el-tag v-if="row.matched === true" size="small" type="success">一致</el-tag>
            <el-tag v-else-if="row.matched === false" size="small" type="danger">不一致</el-tag>
            <span v-else class="text-gray-400">-</span>
            <!-- 只是差几分钱：盖章件 OCR 与系统取整不同就会这样，说清不用来回核 -->
            <div v-if="isTinyDiff(row)" class="ca-tiny">差额很小，多半是取整</div>
          </template>
        </el-table-column>
        <el-table-column label="差额" width="140" align="right">
          <template #default="{ row }">{{
            formatMoneyExact(row.diff)
          }}</template>
        </el-table-column>
        <el-table-column label="盖章合同" min-width="150">
          <template #default="{ row }">
            <ChannelAttachment :value="'[' + row.fileId + ']'" />
          </template>
        </el-table-column>
        <el-table-column label="备注" prop="remark" min-width="140" show-overflow-tooltip />
        <el-table-column label="归档人" prop="creator" width="100" />
        <template #empty>
          <el-empty description="还没有合同归档记录" :image-size="80" />
        </template>
      </el-table>
    </div>
  </ContentWrap>

  <ContractArchiveDrawer ref="uploadRef" @success="getList" />
</template>

<script setup lang="ts">
import { ContractArchive, ContractArchiveApi } from '@/api/channel/contractarchive'
import { formatMoneyExact } from '../components/useChannelFormat'
import ChannelAttachment from '../components/ChannelAttachment.vue'
import ContractArchiveDrawer from '../components/ContractArchiveDrawer.vue'
import { useUiEdition } from '@/hooks/web/useUiEdition'

defineOptions({ name: 'ChannelContractArchive' })

const { isLiquid } = useUiEdition()

const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<ContractArchive[]>([])
// 差额小于 1 元：多为 OCR 取整引起，提示一句，让人别花时间来回核对
const isTinyDiff = (row: ContractArchive): boolean =>
  row.matched === false &&
  row.diff != null &&
  Math.abs(Number(row.diff)) > 0 &&
  Math.abs(Number(row.diff)) < 1

const uploadRef = ref()

const getList = async () => {
  loading.value = true
  try {
    list.value = await ContractArchiveApi.list()
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

const openForm = () => {
  uploadRef.value?.open()
}

onMounted(getList)
</script>

<style lang="scss" scoped>
.ca-tiny {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>

<style lang="scss" scoped>
/* ------------------------------------------------------------------ */
/* 九期 Phase 3：合同归档 LiquidGlass 令牌体系（classic 老版零污染）    */
/* ------------------------------------------------------------------ */
html[data-ui-edition='liquid'] .ca-tiny {
  color: var(--tx3);
  font-variant-numeric: tabular-nums;
}

/* 金额列等宽右对齐（口径唯一入口仍是 useChannelFormat） */
html[data-ui-edition='liquid'] :deep(.el-table .is-right .cell) {
  font-variant-numeric: tabular-nums;
  font-feature-settings: 'tnum' 1;
}

/* 合同归档表格容器：透明底 + 圆角 --r（classic 固定列实底规则不动） */
html[data-ui-edition='liquid'] .archive-table-wrap {
  padding: 6px 8px;
  background: transparent;
  border-radius: var(--r);
}
</style>
