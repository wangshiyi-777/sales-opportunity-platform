<template>
  <section id="opp-section-project" class="opp-section">
    <div class="opp-section__head">
      <span class="opp-section__title">交付项目 {{ projects.length }}</span>
    </div>
    <el-table v-if="projects.length" :data="projects" :stripe="true" size="small">
      <el-table-column label="项目编码" align="left" prop="code" min-width="150" />
      <el-table-column label="项目名称" align="left" prop="name" min-width="180" />
      <el-table-column label="状态" align="center" prop="status">
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.CHANNEL_PROJECT_STATUS" :value="scope.row.status" />
        </template>
      </el-table-column>
      <el-table-column
        label="计划开始"
        align="center"
        prop="plannedStartDate"
        :formatter="dateFormatter2"
        width="120"
      />
      <el-table-column
        label="计划结束"
        align="center"
        prop="plannedEndDate"
        :formatter="dateFormatter2"
        width="120"
      />
      <el-table-column
        label="实际开始"
        align="center"
        prop="actualStartDate"
        :formatter="dateFormatter2"
        width="120"
      />
      <el-table-column
        label="实际结束"
        align="center"
        prop="actualEndDate"
        :formatter="dateFormatter2"
        width="120"
      />
    </el-table>
  </section>
</template>

<script setup lang="ts">
import type { Project } from '@/api/channel/project'
import { DICT_TYPE } from '@/utils/dict'
import { dateFormatter2 } from '../../components/useChannelFormat'

defineProps<{ projects: Project[] }>()
</script>

<style scoped src="./section.css"></style>
