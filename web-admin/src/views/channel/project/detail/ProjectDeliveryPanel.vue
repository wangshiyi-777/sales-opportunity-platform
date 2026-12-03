<template>
  <section id="opp-section-project" class="opp-section">
    <div class="opp-section__head">
      <span class="opp-section__title">交付项目 {{ projects.length }}</span>
      <span v-if="scopeCount > 0" class="delivery-scope">
        <el-button link type="primary" size="small" @click="openScope">
          交付范围 {{ scopeCount }} 条{{ scopeFromSolution ? '· 按确认方案带入' : '' }} ›
        </el-button>
      </span>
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
import { ProjectScopeApi } from '@/api/channel/projectscope'

const props = defineProps<{ projects: Project[] }>()

const router = useRouter()
/** 范围条数与来源（场景内按需浮现：没有范围就不占版面） */
const scopeCount = ref(0)
const scopeFromSolution = ref(false)

const loadScope = async () => {
  const projectId = props.projects[0]?.id
  if (!projectId) {
    scopeCount.value = 0
    return
  }
  try {
    const page = await ProjectScopeApi.getProjectScopePage({
      projectId,
      status: 'active',
      pageNo: 1,
      pageSize: 1
    })
    scopeCount.value = Number(page?.total ?? 0)
    const first = page?.list?.[0]
    scopeFromSolution.value = scopeCount.value > 0 && first?.sourceType === 'solution'
  } catch {
    scopeCount.value = 0
  }
}

const openScope = () => {
  const projectId = props.projects[0]?.id
  if (!projectId) return
  router.push({ name: 'ChannelProjectScope', query: { projectId: String(projectId) } })
}

watch(
  () => props.projects.map((item) => item.id).join(','),
  loadScope,
  { immediate: true }
)
</script>

<style scoped src="./section.css"></style>

<style lang="scss" scoped>
.delivery-scope {
  margin-left: 4px;
}
</style>
