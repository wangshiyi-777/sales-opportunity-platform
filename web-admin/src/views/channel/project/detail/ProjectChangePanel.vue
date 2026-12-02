<template>
  <section id="opp-section-change" class="opp-section">
    <div class="opp-section__head">
      <span class="opp-section__title">变更 {{ changes.length }}</span>
      <el-button v-if="projectId" v-hasPermi="['channel:change:create']" link type="primary"
        @click="emit('add', projectId)">新增变更</el-button>
    </div>
    <el-table v-if="changes.length" :data="changes" :stripe="true" size="small">
      <el-table-column label="标题" align="left" prop="title" min-width="180" />
      <el-table-column label="状态" align="center" prop="status">
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_CHANGE_STATUS" :value="scope.row.status" />
        </template>
      </el-table-column>
      <el-table-column label="评估人天" prop="estimatedManDays" />
      <el-table-column label="工期增减" align="right" prop="scheduleDeltaDays" />
      <el-table-column
        label="提出时间"
        align="center"
        prop="requestedTime"
        :formatter="dateTimeFormatter"
        min-width="160"
      />
      <el-table-column label="操作" width="200">
        <template #default="{ row }">
          <el-button v-if="['draft', 'assessing'].includes(row.status)" v-hasPermi="['channel:change:update']"
            link type="primary" @click="emit('edit', row.id)">编辑评估</el-button>
          <el-button v-if="['draft', 'assessing', 'confirmed'].includes(row.status)" v-hasPermi="['channel:change:assess']"
            link type="primary" @click="emit('status', row)">
            {{ row.status === 'draft' ? '开始评估' : row.status === 'assessing' ? '提交确认' : '标记已实施' }}
          </el-button>
          <el-button v-if="row.status === 'pending_confirmation'" v-hasPermi="['channel:change:settle']"
            link type="primary" @click="emit('status', row, 'confirmed')">确认变更</el-button>
        </template>
      </el-table-column>
    </el-table>
  </section>
</template>

<script setup lang="ts">
import type { Change } from '@/api/channel/change'
import { DICT_TYPE } from '@/utils/dict'
import { dateTimeFormatter } from '../../components/useChannelFormat'

defineProps<{ changes: Change[]; projectId?: number }>()
const emit = defineEmits<{ add: [id: number]; edit: [id: number]; status: [row: Change, status?: string] }>()
</script>

<style scoped src="./section.css"></style>
