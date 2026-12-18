<template>
  <ContentWrap>
    <div class="mb-8px flex items-center gap-8px">
      <el-input
        v-model="keyword"
        placeholder="按问题或答案搜索"
        style="width: 260px"
        clearable
        @keyup.enter="getList"
      />
      <el-button type="primary" @click="getList">查询</el-button>
    </div>

    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table v-else v-loading="loading" :data="list" :stripe="true">
      <el-table-column label="提问时间" min-width="170">
        <template #default="{ row }">{{ formatDateTime(row.askedTime) }}</template>
      </el-table-column>
      <el-table-column label="问题" prop="question" min-width="240" show-overflow-tooltip />
      <el-table-column label="回答" prop="answer" min-width="300" show-overflow-tooltip />
      <el-table-column label="当时的数" min-width="200">
        <template #default="{ row }">
          <span class="snapshot">{{ row.snapshot || '—' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="提问人" prop="asker" min-width="110" />
      <template #empty>
        <el-empty description="还没有问答记录" :image-size="80" />
      </template>
    </el-table>
  </ContentWrap>
</template>

<script setup lang="ts">
import { QaLog, QaLogApi } from '@/api/channel/qalog'
import { formatDateTime } from '../components/useChannelFormat'

/**
 * 问答记录：助手问答自动留痕（原来还有个手动的「记录问答」抽屉，去掉了）。
 */
defineOptions({ name: 'ChannelQaLog' })

const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const list = ref<QaLog[]>([])
const keyword = ref('')

const getList = async () => {
  loading.value = true
  try {
    list.value = await QaLogApi.list({ keyword: keyword.value || undefined, limit: 100 })
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

onMounted(getList)
</script>

<style scoped>
.snapshot {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  word-break: break-all;
}
</style>
