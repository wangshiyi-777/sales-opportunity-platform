<template>
  <Dialog title="风险提醒" v-model="dialogVisible" width="900">
    <div class="mb-10px flex items-center justify-between">
      <span class="text-13px text-gray-500">扫描规则风险并生成待办，重复风险不会重复生成。</span>
      <el-button type="primary" :loading="scanLoading" @click="handleScan">
        <Icon icon="ep:refresh" class="mr-5px" /> 立即扫描
      </el-button>
    </div>
    <el-table :data="list" v-loading="loading" :stripe="true" max-height="480">
      <el-table-column label="风险类型" align="center" prop="kind" min-width="120">
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_REMINDER_RULE_KIND" :value="scope.row.kind" />
        </template>
      </el-table-column>
      <el-table-column label="商机" align="center" min-width="160">
        <template #default="scope">{{ opportunityName(scope.row.opportunityId) }}</template>
      </el-table-column>
      <el-table-column label="负责人" align="center" min-width="100">
        <template #default="scope">{{ userName(scope.row.ownerUserId) }}</template>
      </el-table-column>
      <el-table-column label="风险标题" align="center" prop="title" min-width="200" />
      <el-table-column
        label="截止时间"
        align="center"
        prop="dueTime"
        :formatter="dateFormatter"
        min-width="160"
      />
    </el-table>
    <template #footer>
      <el-button @click="dialogVisible = false">关闭</el-button>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import { DICT_TYPE } from '@/utils/dict'
import { dateFormatter } from '../components/useChannelFormat'
import { TaskApi, ChannelRisk } from '@/api/channel/task'
import { useChannelNames } from '../components/useChannelNames'

defineOptions({ name: 'ChannelTaskRiskDialog' })
const message = useMessage()
const emit = defineEmits<{ success: [] }>()
const dialogVisible = ref(false)
const loading = ref(false)
const scanLoading = ref(false)
const list = ref<ChannelRisk[]>([])
const { opportunityName, userName, loadUsers, loadOpportunities } = useChannelNames()

const getList = async () => {
  loading.value = true
  try {
    list.value = await TaskApi.getTaskRisks()
  } finally {
    loading.value = false
  }
}
const handleScan = async () => {
  scanLoading.value = true
  try {
    const count = await TaskApi.scanTask()
    message.success(`扫描完成，新增待办 ${count} 条`)
    await getList()
    emit('success')
  } finally {
    scanLoading.value = false
  }
}
const open = async () => {
  dialogVisible.value = true
  await Promise.all([loadUsers(), loadOpportunities()])
  await getList()
}
defineExpose({ open })
</script>
