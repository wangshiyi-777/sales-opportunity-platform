<template>
  <section id="opp-section-project" class="opp-section">
    <div class="opp-section__head">
      <span class="opp-section__title">交付项目 {{ projects.length }}</span>
      <span v-if="scopeCount > 0" class="delivery-scope">
        <el-button link type="primary" size="small" @click="openScope">
          交付范围 {{ scopeCount }} 条{{ scopeFromSolution ? '· 按确认方案带入' : '' }} ›
        </el-button>
        <!-- 现场开工会/客户确认范围时，直接把范围清单发出去，不再截图或手抄 -->
        <el-button
          link
          size="small"
          v-hasPermi="['channel:project-scope:query']"
          @click="copyScope"
        >
          复制清单
        </el-button>
      </span>
    </div>
    <!-- 立项时填的付款条款交接说明：当时写得再细，这里看不到就等于没写 -->
    <div v-if="handoverNote" class="delivery-note">
      <span class="delivery-note__label">付款条款交接</span>
      <span class="delivery-note__text">{{ handoverNote }}</span>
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
import { copyPlainText } from '../../components/useChannelFormat'
import { ProjectScopeApi } from '@/api/channel/projectscope'
import { ElMessage } from 'element-plus'

const props = defineProps<{ projects: Project[] }>()

/** 立项派单时的付款条款交接说明（多个项目时取第一个非空） */
const handoverNote = computed(
  () =>
    props.projects
      .map((item) => (item as any).paymentHandoverNote as string | undefined)
      .find((note) => !!note?.trim()) ?? ''
)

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

/** 一次取全量有效范围（上限 200 条），拼成能直接发群的清单 */
const copyScope = async () => {
  const projectId = props.projects[0]?.id
  if (!projectId) return
  try {
    const page = await ProjectScopeApi.getProjectScopePage({
      projectId,
      status: 'active',
      pageNo: 1,
      pageSize: 200
    })
    const rows: any[] = page?.list ?? []
    if (!rows.length) {
      ElMessage.warning('这个项目还没有交付范围，先把确认方案带进来或手工加')
      return
    }
    const lines = rows.map(
      (row, index) =>
        `${index + 1}. ${row.name ?? '未命名'}${row.acceptanceCriteria ? '（验收：' + row.acceptanceCriteria + '）' : ''}`
    )
    const more =
      Number(page?.total ?? rows.length) > rows.length
        ? `（另有 ${Number(page.total) - rows.length} 条未列出）`
        : ''
    const text = [`【交付范围】共 ${Number(page?.total ?? rows.length)} 条${more}`, ...lines].join(
      '\n'
    )
    const ok = await copyPlainText(text)
    if (ok) ElMessage.success(`已复制 ${rows.length} 条交付范围`)
    else ElMessage.warning('当前浏览器不允许直接复制，请手动选中文字复制')
  } catch {
    ElMessage.warning('当前浏览器不允许直接复制，请手动选中文字复制')
  }
}

const openScope = () => {
  const projectId = props.projects[0]?.id
  if (!projectId) return
  router.push({ name: 'ChannelProjectScope', query: { projectId: String(projectId) } })
}

watch(() => props.projects.map((item) => item.id).join(','), loadScope, { immediate: true })
</script>

<style scoped src="./section.css"></style>

<style lang="scss" scoped>
.delivery-scope {
  margin-left: 4px;
}

.delivery-note {
  display: flex;
  gap: 8px;
  margin: 4px 0 8px;
  padding: 6px 8px;
  font-size: 12px;
  line-height: 1.6;
  border-left: 2px solid var(--el-border-color);
  color: var(--el-text-color-regular);
  white-space: pre-wrap;
}

.delivery-note__label {
  flex: none;
  color: var(--el-text-color-secondary);
}
</style>
