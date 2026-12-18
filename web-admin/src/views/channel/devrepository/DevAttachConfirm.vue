<template>
  <el-dialog v-model="visible" title="确认挂到项目" width="560px" append-to-body>
    <div v-if="target" class="dev-attach__target">
      <b>{{ target.name }}</b>
      <el-tag size="small" :type="target.type === 'opportunity' ? 'warning' : 'info'">{{
        target.type === 'opportunity' ? '商机 · 确认后自动转项目' : '项目'
      }}</el-tag>
      <div v-if="target.desc" class="dev-attach__muted">{{ target.desc }}</div>
    </div>

    <div class="dev-attach__title"
      >一起挂的仓库（同组里待匹配 / 未分析的一起挂上，已挂到别处的不动）</div
    >
    <el-table
      ref="tableRef"
      :data="members"
      size="small"
      max-height="320"
      row-key="id"
      @selection-change="onSelectionChange"
    >
      <el-table-column type="selection" width="44" />
      <el-table-column label="仓库" min-width="200">
        <template #default="{ row }">
          <span>{{ row.name }}</span>
          <el-tag v-if="row.role" size="small" class="ml-5px">{{ row.role }}</el-tag>
          <el-tag v-if="row.id === repository?.id" size="small" type="primary" class="ml-5px"
            >当前</el-tag
          >
        </template>
      </el-table-column>
      <el-table-column label="状态" width="120">
        <template #default="{ row }">
          <el-tag size="small" :type="matchStatusTag(row.matchStatus)">{{
            matchStatusLabel(row.matchStatus)
          }}</el-tag>
        </template>
      </el-table-column>
    </el-table>
    <template #footer>
      <span class="dev-attach__muted mr-12px">将挂 {{ selected.length }} 个</span>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :disabled="!selected.length" :loading="submitting" @click="submit"
        >确认挂上</el-button
      >
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { DevRepositoryApi, type DevRepository } from '@/api/channel/devrepository'
import { matchStatusLabel, matchStatusTag } from '../dev/devLabels'

defineOptions({ name: 'DevAttachConfirm' })

const emit = defineEmits(['confirmed'])

const visible = ref(false)
const submitting = ref(false)
const repository = ref<DevRepository>()
const target = ref<{ type: string; id: number; name: string; desc?: string }>()
const members = ref<DevRepository[]>([])
const selected = ref<DevRepository[]>([])
const tableRef = ref()

const open = async (
  row: DevRepository,
  targetValue: { type: string; id: number; name: string; desc?: string }
) => {
  repository.value = row
  target.value = targetValue
  visible.value = true
  submitting.value = false
  selected.value = []
  // 同组里「待匹配 / 未分析」的成员一起带进来；已挂/已忽略/内部项目不动
  const group = ((await DevRepositoryApi.group(row.id).catch(() => [])) ?? []) as DevRepository[]
  const list = group.filter(
    (item) =>
      item.id === row.id ||
      ((item.matchStatus === 'pending' || item.matchStatus === 'unanalyzed') && !item.projectName)
  )
  members.value = list.length ? list : [row]
  await nextTick()
  tableRef.value?.clearSelection()
  for (const item of members.value) {
    tableRef.value?.toggleRowSelection(item, true)
  }
  selected.value = [...members.value]
}

const onSelectionChange = (rows: DevRepository[]) => {
  selected.value = rows
}

const submit = async () => {
  if (!target.value || !selected.value.length) return
  submitting.value = true
  try {
    await DevRepositoryApi.attach({
      repositoryIds: selected.value.map((item) => item.id),
      candidateType: target.value.type,
      candidateId: target.value.id
    })
    visible.value = false
    emit('confirmed', selected.value)
  } finally {
    submitting.value = false
  }
}

defineExpose({ open })
</script>

<style lang="scss" scoped>
.dev-attach__target {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 12px;
  background: var(--el-fill-color-light);
  border-radius: 4px;
  margin-bottom: 12px;
}

.dev-attach__title {
  font-size: 13px;
  margin-bottom: 6px;
}

.dev-attach__muted {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
</style>
