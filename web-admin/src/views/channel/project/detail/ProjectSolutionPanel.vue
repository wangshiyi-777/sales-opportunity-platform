<template>
  <section v-if="isGroupTab('solution')" id="opp-section-solution" class="opp-section">
    <div class="opp-section__head">
      <span class="opp-section__title">方案 {{ solutions.length }}</span>
      <span class="opp-section__actions">
        <el-button
          link
          type="primary"
          size="small"
          v-hasPermi="['channel:solution-version:create']"
          @click="emit('add')"
        >
          <Icon icon="ep:document-add" class="mr-4px" /> 新建版本
        </el-button>
      </span>
    </div>
    <el-table v-if="solutions.length" :data="solutions" :stripe="true" size="small">
      <el-table-column label="版本" align="center" prop="versionNo" width="80" />
      <el-table-column label="标题" align="left" prop="title" min-width="200" />
      <el-table-column label="状态" align="center" prop="status">
        <template #default="scope">
          <dict-tag
            :type="DICT_TYPE.CHANNEL_SOLUTION_VERSION_STATUS"
            :value="scope.row.status"
          />
        </template>
      </el-table-column>
      <el-table-column
        label="发送时间"
        align="center"
        prop="sentTime"
        :formatter="dateTimeFormatter"
        min-width="160"
      />
      <el-table-column
        label="确认时间"
        align="center"
        prop="confirmedTime"
        :formatter="dateTimeFormatter"
        min-width="160"
      />
      <el-table-column label="操作" align="center" width="170" fixed="right">
        <template #default="scope">
          <template v-if="scope.row.status === 'draft'">
            <el-button
              link
              type="primary"
              v-hasPermi="['channel:solution-version:update']"
              @click="emit('edit', scope.row.id)"
            >
              编辑
            </el-button>
            <el-button
              link
              type="primary"
              v-hasPermi="['channel:solution-version:change-status']"
              @click="emit('status', scope.row, 'sent')"
            >
              发送
            </el-button>
          </template>
          <template v-else-if="scope.row.status === 'sent'">
            <el-button
              link
              type="success"
              v-hasPermi="['channel:solution-version:change-status']"
              @click="emit('status', scope.row, 'confirmed')"
            >
              客户确认
            </el-button>
            <el-button
              link
              type="danger"
              v-hasPermi="['channel:solution-version:change-status']"
              @click="emit('status', scope.row, 'rejected')"
            >
              驳回
            </el-button>
          </template>
          <el-button
            v-else-if="scope.row.status === 'confirmed'"
            link
            type="primary"
            v-hasPermi="['channel:quote-version:create']"
            @click="emit('quote', scope.row.id)"
          >
            据此报价
          </el-button>
        </template>
      </el-table-column>
    </el-table>
  </section>
</template>

<script setup lang="ts">
import type { SolutionVersion } from '@/api/channel/solutionversion'
import { DICT_TYPE } from '@/utils/dict'
import { dateTimeFormatter } from '../../components/useChannelFormat'

/** 「谈」组：方案版本列表（状态动作由父组件的表单/状态弹窗承接） */
defineOptions({ name: 'ProjectSolutionPanel' })

defineProps<{
  solutions: SolutionVersion[]
  isGroupTab: (tab: string) => boolean
}>()
const emit = defineEmits<{
  add: []
  edit: [id: number]
  status: [row: SolutionVersion, status?: string]
  quote: [solutionVersionId: number]
}>()
</script>

<style scoped src="./section.css"></style>
