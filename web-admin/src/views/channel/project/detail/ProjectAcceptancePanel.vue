<template>
  <section id="opp-section-acceptance" class="opp-section">
    <div class="opp-section__head">
      <span class="opp-section__title">验收 {{ acceptances.length }}</span>
      <span v-if="readyCount != null" class="acc-brief">
        附件就绪 {{ readyCount }} / {{ acceptances.length }}
        <span v-if="missingCount > 0" class="acc-brief__warn"
          >· {{ missingCount }} 条缺附件或结论</span
        >
      </span>
    </div>
    <el-table v-if="acceptances.length" :data="acceptances" class="ch-table" size="small">
      <el-table-column label="名称" align="left" prop="name" min-width="180" />
      <el-table-column label="类型" align="center" prop="kind">
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_ACCEPTANCE_KIND" :value="scope.row.kind" />
        </template>
      </el-table-column>
      <el-table-column label="状态" align="center" prop="status">
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_ACCEPTANCE_STATUS" :value="scope.row.status" />
        </template>
      </el-table-column>
      <!--
        E-56：附件就绪度。验收单过了（passed）却没有验收附件、或没有结论，事后对账与审计都说不清；
        未完成的节点提前提醒「缺客户签字页」，比等到验收当天才发现要好。
      -->
      <el-table-column label="附件" align="center" width="96">
        <template #default="scope">
          <span :class="attachmentCount(scope.row) > 0 ? 'acc-ok' : 'acc-warn'">
            {{ attachmentCount(scope.row) > 0 ? attachmentCount(scope.row) + ' 个' : '缺' }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="验收结论" align="center" width="120">
        <template #default="scope">
          <span v-if="scope.row.result" class="acc-done">{{ truncate(scope.row.result, 12) }}</span>
          <span v-else-if="scope.row.status === 'passed'" class="acc-warn">缺结论</span>
          <span v-else class="acc-muted">—</span>
        </template>
      </el-table-column>
      <el-table-column
        label="实际验收时间"
        align="center"
        prop="completedTime"
        :formatter="dateTimeFormatter"
        min-width="160"
      />
    </el-table>
    <div v-if="missingCount > 0" class="acc-hint">
      标「缺」的节点：验收前请补齐验收单扫描件或客户签字页，验收通过后这些就改不了了。
    </div>
  </section>
</template>

<script setup lang="ts">
import type { Acceptance } from '@/api/channel/acceptance'
import { DICT_TYPE } from '@/utils/dict'
import { dateTimeFormatter } from '../../components/useChannelFormat'

const props = defineProps<{ acceptances: Acceptance[] }>()

/** 附件按 JSON 数组存（可能为空字符串 / null） */
const attachmentCount = (row: Acceptance) => {
  const raw = (row as Acceptance & { attachmentFileIds?: string | null }).attachmentFileIds
  if (!raw) return 0
  try {
    const list = JSON.parse(raw)
    return Array.isArray(list) ? list.filter(Boolean).length : 0
  } catch {
    return 0
  }
}

/** 「就绪」= 有附件，且（已通过时必须写结论） */
const isReady = (row: Acceptance) =>
  attachmentCount(row) > 0 && (row.status !== 'passed' || !!row.result)

const readyCount = computed(() =>
  props.acceptances.length ? props.acceptances.filter(isReady).length : null
)
const missingCount = computed(() => props.acceptances.filter((row) => !isReady(row)).length)

const truncate = (text: string, max: number) =>
  text.length > max ? `${text.slice(0, max)}…` : text
</script>

<style scoped src="./section.css"></style>

<style scoped lang="scss">
.acc-brief {
  margin-left: auto;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.acc-brief__warn {
  color: var(--el-color-warning-dark-2);
}

.acc-ok {
  color: var(--el-color-success);
  font-variant-numeric: tabular-nums;
}

.acc-warn {
  color: var(--el-color-warning-dark-2);
}

.acc-muted {
  color: var(--el-text-color-placeholder);
}

.acc-done {
  color: var(--el-text-color-regular);
}

.acc-hint {
  margin-top: 6px;
  font-size: 12px;
  color: var(--el-text-color-placeholder);
}
</style>
