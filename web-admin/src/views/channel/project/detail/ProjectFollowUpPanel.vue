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
      <el-table-column label="下一步动作" align="left" prop="nextAction" min-width="160" />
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
import { dateTimeFormatter } from '../../components/useChannelFormat'

defineProps<{ followups: FollowUp[]; userName: (id?: number) => string }>()
const emit = defineEmits<{ add: []; edit: [id: number] }>()
</script>

<style scoped src="./section.css"></style>
