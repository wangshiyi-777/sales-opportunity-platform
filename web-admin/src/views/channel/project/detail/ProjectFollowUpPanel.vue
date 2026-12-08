<template>
  <section id="opp-section-followup" class="opp-section">
    <div class="opp-section__head">
      <span class="opp-section__title">跟进 {{ followups.length }}</span>
      <span class="opp-section__actions">
        <el-button
          link
          type="primary"
          size="small"
          v-hasPermi="['channel:follow-up:create']"
          @click="emit('add')"
        >
          <Icon icon="ep:chat-line-round" class="mr-4px" /> 记跟进
        </el-button>
      </span>
    </div>
    <el-table v-if="followups.length" :data="followups" :stripe="true" size="small">
      <el-table-column
        label="跟进时间"
        align="center"
        prop="occurredTime"
        :formatter="dateTimeFormatter"
        min-width="160"
      />
      <el-table-column label="方式" align="center" prop="method">
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_FOLLOW_UP_METHOD" :value="scope.row.method" />
        </template>
      </el-table-column>
      <el-table-column label="跟进人" align="left" min-width="100">
        <template #default="scope">{{ userName(scope.row.authorUserId) }}</template>
      </el-table-column>
      <el-table-column label="沟通内容" align="left" prop="content" min-width="220" />
      <el-table-column label="下一步动作" align="left" min-width="200">
        <template #default="scope">
          <div class="fu-next">
            <span class="fu-next__text">{{ scope.row.nextAction || '—' }}</span>
            <!-- E-61：下一步还没落成待办的，一键生成；已生成的直接标「已是待办」 -->
            <template v-if="scope.row.nextAction">
              <span v-if="taskOf(scope.row.id!)" class="fu-next__done">已是待办</span>
              <el-button
                v-else
                link
                type="primary"
                size="small"
                v-hasPermi="['channel:follow-up:create']"
                :loading="busyId === scope.row.id"
                @click="emit('toTask', scope.row.id!)"
              >
                生成待办
              </el-button>
            </template>
          </div>
          <div v-if="scope.row.nextFollowUpTime" class="fu-next__when">
            计划 {{ formatDate(scope.row.nextFollowUpTime) }}
          </div>
        </template>
      </el-table-column>
      <el-table-column label="操作" align="center" width="80" fixed="right">
        <template #default="scope">
          <el-button
            link
            type="primary"
            v-hasPermi="['channel:follow-up:update']"
            @click="emit('edit', scope.row.id)"
          >
            编辑
          </el-button>
        </template>
      </el-table-column>
    </el-table>
  </section>
</template>

<script setup lang="ts">
import type { FollowUp } from '@/api/channel/followup'
import { DICT_TYPE } from '@/utils/dict'
import { dateTimeFormatter, formatDate } from '../../components/useChannelFormat'

const props = defineProps<{
  followups: FollowUp[]
  userName: (id?: number) => string
  /** E-61：已经生成过待办的跟进编号（父级维护，避免每行重复请求） */
  taskFollowUpIds?: number[]
  /** 正在生成待办的那一条 */
  busyId?: number
}>()

/** 这一条跟进是否已经生成过待办 */
const taskOf = (id: number) => (props.taskFollowUpIds ?? []).includes(id)
const emit = defineEmits<{ add: []; edit: [id: number]; toTask: [id: number] }>()
</script>

<style scoped src="./section.css"></style>

<style scoped lang="scss">
.fu-next {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.fu-next__text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.fu-next__done {
  flex: none;
  font-size: 11px;
  line-height: 16px;
  padding: 0 5px;
  color: var(--el-color-success);
  background: var(--el-color-success-light-9);
  border-radius: 3px;
}

.fu-next__when {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
