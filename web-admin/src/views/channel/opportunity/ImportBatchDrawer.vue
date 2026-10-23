<template>
  <el-drawer v-model="visible" title="Excel 导入记录" size="760px">
    <div v-loading="loading">
      <div class="batch-tip"
        >每次导入都会记下写了什么，最近一次导入可以整批撤回（新建的作废、改过的恢复原值）。</div
      >
      <!-- 未提交的草稿：AI 逐行理解后等确认 -->
      <div v-if="drafts.length" class="drafts">
        <div class="drafts-title">未提交的草稿</div>
        <div v-for="item in drafts" :key="item.id" class="drafts-item">
          <span class="batch-file">{{ item.file_name }}</span>
          <el-tag size="small" :type="item.status === 'parsing' ? 'warning' : 'primary'">
            {{
              item.status === 'parsing'
                ? `解析中 ${item.done_rows ?? 0}/${item.total_rows ?? 0}`
                : '待确认'
            }}
          </el-tag>
          <span class="ml-auto"></span>
          <el-button link type="primary" size="small" @click="emit('draft', item.id)"
            >继续确认</el-button
          >
        </div>
      </div>
      <el-empty v-if="!batches.length" description="还没有导入记录" :image-size="60" />
      <div v-for="item in batches" :key="item.id" class="batch">
        <div class="batch-head">
          <span class="batch-time">{{ formatDate(item.appliedTime) }}</span>
          <span class="batch-file">{{ item.fileName }}</span>
          <el-tag size="small" :type="STATUS[item.status].type">{{
            STATUS[item.status].label
          }}</el-tag>
          <span class="ml-auto"></span>
          <el-button link type="primary" size="small" @click="toggle(item)">
            {{ expanded[item.id] ? '收起' : '查看变化' }}
          </el-button>
          <el-button
            v-if="item.revertible"
            link
            type="danger"
            size="small"
            @click="startRevert(item)"
          >
            撤回
          </el-button>
        </div>
        <div class="batch-stats">
          <span>共 {{ item.rowCount }} 行</span>
          <span v-if="item.stats?.created">新建 {{ item.stats.created }}</span>
          <span v-if="item.stats?.updated">更新 {{ item.stats.updated }}</span>
          <span v-if="item.stats?.failed" class="is-fail">失败 {{ item.stats.failed }}</span>
          <template v-for="key in DETAIL_KEYS" :key="key">
            <span v-if="item.stats?.[key]">{{ key }} {{ item.stats[key] }}</span>
          </template>
        </div>
        <DebtChange :before="item.debtBefore" :after="item.debtAfter" class="mt-6px" />
        <div v-if="expanded[item.id]" class="batch-changes">
          <div
            v-for="change in details[item.id]?.changes ?? []"
            :key="change.seq"
            class="batch-change"
          >
            <span class="batch-change__opp">{{ change.opportunityName || '—' }}</span>
            <span :class="{ 'is-reverted': change.reverted }">{{ change.message }}</span>
            <el-tag v-if="change.reverted" size="small" type="info">已撤回</el-tag>
          </div>
        </div>
      </div>
    </div>

    <Dialog v-model="revertVisible" title="撤回导入" width="520px">
      <div v-loading="checking">
        <template v-if="check">
          <p v-if="!check.allowed" class="revert-warn">{{ check.reason }}</p>
          <template v-else>
            <p>
              将撤回 {{ check.opportunityCount }} 个项目的
              {{ check.changeCount }} 项变化：新建的商机、合同、开票、到账、跟进作废，
              阶段、价格、合同金额恢复原值。此操作不能撤销。
            </p>
            <template v-if="check.conflicts.length">
              <p class="revert-warn">
                以下
                {{ check.conflicts.length }}
                个项目在导入后又改过，不能一起撤回，只能跳过它们、撤回其余：
              </p>
              <div
                v-for="conflict in check.conflicts"
                :key="conflict.opportunityId"
                class="revert-conflict"
              >
                <b>{{ conflict.opportunityName }}</b
                >：{{ conflict.laterChanges.join('；') }}
              </div>
            </template>
          </template>
        </template>
      </div>
      <template #footer>
        <el-button @click="revertVisible = false">取消</el-button>
        <el-button v-if="check?.allowed" type="danger" :loading="reverting" @click="confirmRevert">
          {{ check.conflicts.length ? '跳过冲突项，撤回其余' : '确认撤回' }}
        </el-button>
      </template>
    </Dialog>
  </el-drawer>
</template>

<script setup lang="ts">
import { ExcelImportApi, ImportBatch, RevertCheck } from '@/api/channel/import'
import { ImportDraftApi } from '@/api/channel/importdraft'
import { formatDate } from '@/utils/formatTime'
import DebtChange from './DebtChange.vue'

/** Excel 导入记录：查看每次导入写了什么、导入前后欠款，撤回最近一次 */
defineOptions({ name: 'ChannelImportBatchDrawer' })
const emit = defineEmits<{ changed: []; draft: [number] }>()
const message = useMessage()
const visible = ref(false)
const loading = ref(false)
const drafts = ref<any[]>([])
const batches = ref<ImportBatch[]>([])
const expanded = reactive<Record<number, boolean>>({})
const details = reactive<Record<number, ImportBatch>>({})
const DETAIL_KEYS = [
  '新项目',
  '阶段推进',
  '新签合同',
  '新开票',
  '新回款',
  '价格变化',
  '结算/回款通道',
  '跟进'
]
const STATUS: Record<string, { label: string; type: 'success' | 'info' | 'warning' }> = {
  applied: { label: '已导入', type: 'success' },
  reverted: { label: '已撤回', type: 'info' },
  partial: { label: '部分撤回', type: 'warning' }
}

const load = async () => {
  loading.value = true
  try {
    batches.value = await ExcelImportApi.batches()
    drafts.value = await ImportDraftApi.list()
  } finally {
    loading.value = false
  }
}

const open = async () => {
  visible.value = true
  await load()
}
defineExpose({ open })

const toggle = async (item: ImportBatch) => {
  expanded[item.id] = !expanded[item.id]
  if (expanded[item.id] && !details[item.id]) {
    details[item.id] = await ExcelImportApi.batch(item.id)
  }
}

const revertVisible = ref(false)
const checking = ref(false)
const reverting = ref(false)
const check = ref<RevertCheck>()
const target = ref<ImportBatch>()

const startRevert = async (item: ImportBatch) => {
  target.value = item
  check.value = undefined
  revertVisible.value = true
  checking.value = true
  try {
    check.value = await ExcelImportApi.revertCheck(item.id)
  } finally {
    checking.value = false
  }
}

const confirmRevert = async () => {
  if (!target.value || !check.value) return
  reverting.value = true
  try {
    const result = await ExcelImportApi.revert(target.value.id, check.value.conflicts.length > 0)
    if (result.failed) {
      message.warning(
        `撤回了 ${result.reverted} 个项目，${result.failed} 个失败：${result.errors[0]}`
      )
    } else {
      message.success(
        `已撤回 ${result.reverted} 个项目` + (result.skipped ? `，跳过 ${result.skipped} 个` : '')
      )
    }
    revertVisible.value = false
    delete details[target.value.id]
    expanded[target.value.id] = false
    await load()
    emit('changed')
  } finally {
    reverting.value = false
  }
}
</script>

<style scoped>
.drafts {
  margin-bottom: 12px;
}

.drafts-title {
  font-weight: 500;
  margin-bottom: 6px;
}

.drafts-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 0;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.batch-tip {
  margin-bottom: 12px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.batch {
  padding: 12px 0;
  border-top: 1px solid var(--el-border-color-lighter);
}

.batch-head {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
}

.batch-time {
  font-variant-numeric: tabular-nums;
  font-weight: 600;
}

.batch-file {
  overflow: hidden;
  max-width: 260px;
  color: var(--el-text-color-secondary);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.batch-stats {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
  margin-top: 4px;
  font-size: 12px;
  color: var(--el-text-color-regular);
}

.batch-stats .is-fail {
  color: var(--el-color-danger);
}

.batch-changes {
  margin-top: 8px;
  max-height: 320px;
  overflow: auto;
}

.batch-change {
  display: flex;
  gap: 8px;
  padding: 3px 0;
  font-size: 12px;
  border-bottom: 1px dashed var(--el-border-color-extra-light);
}

.batch-change__opp {
  flex: 0 0 180px;
  overflow: hidden;
  color: var(--el-text-color-secondary);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.is-reverted {
  color: var(--el-text-color-placeholder);
  text-decoration: line-through;
}

.revert-warn {
  color: var(--el-color-warning-dark-2);
}

.revert-conflict {
  padding: 4px 0;
  font-size: 12px;
}
</style>
