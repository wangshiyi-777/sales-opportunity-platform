<template>
  <section
    id="opp-section-acceptance"
    class="opp-section"
  >
    <div class="opp-section__head">
      <span class="opp-section__title">验收 {{ acceptances.length }}</span>
    </div>
    <el-table v-if="acceptances.length" :data="acceptances" :stripe="true" size="small">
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
      <el-table-column
        label="实际验收时间"
        align="center"
        prop="completedTime"
        :formatter="dateTimeFormatter"
        min-width="160"
      />
    </el-table>
  </section>
</template>

<script setup lang="ts">
import type { Acceptance } from '@/api/channel/acceptance'
import { DICT_TYPE } from '@/utils/dict'
import { dateTimeFormatter } from '../../components/useChannelFormat'

defineProps<{ acceptances: Acceptance[] }>()
</script>

<style scoped src="./section.css"></style>
