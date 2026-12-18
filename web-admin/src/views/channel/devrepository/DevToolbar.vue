<template>
  <div class="dev-repo__head">
    <el-radio-group v-model="matchStatus" @change="handleQuery">
      <el-radio-button value="">全部</el-radio-button>
      <el-radio-button value="pending">待确认（{{ counts.pending ?? 0 }}）</el-radio-button>
      <el-radio-button value="matched">已挂项目（{{ counts.matched ?? 0 }}）</el-radio-button>
      <el-radio-button value="internal">内部项目（{{ counts.internal ?? 0 }}）</el-radio-button>
      <el-radio-button value="analysisFailed"
        >分析失败（{{ counts.analysisFailed ?? 0 }}）</el-radio-button
      >
      <el-radio-button value="shelvedIgnored"
        >搁置·忽略（{{ counts.shelvedIgnored ?? 0 }}）</el-radio-button
      >
    </el-radio-group>
    <el-input
      v-model="keyword"
      placeholder="仓库名 / 路径 / 项目名 / 客户"
      clearable
      class="!w-240px"
      @keyup.enter="handleQuery"
      @clear="handleQuery"
    />
    <el-select v-model="role" placeholder="角色" clearable class="!w-100px" @change="handleQuery">
      <el-option v-for="(_, key) in ROLE_LABEL" :key="key" :label="key" :value="key" />
    </el-select>
    <el-select
      v-model="suggestion"
      placeholder="推荐"
      clearable
      class="!w-100px"
      @change="handleQuery"
    >
      <el-option label="有把握" value="confident" />
      <el-option label="没把握" value="weak" />
      <el-option label="无推荐" value="none" />
    </el-select>
    <!-- 排序：默认最近活动；分析状态能把「没描述的」排到前面，方便挑出来重跑 -->
    <el-select v-model="sort" title="排序" class="!w-120px" @change="handleQuery">
      <el-option label="最近活动" value="activity" />
      <el-option label="分析状态" value="analysis" />
      <el-option label="推荐把握度" value="confidence" />
      <el-option label="仓库名" value="name" />
      <el-option label="最近加入" value="newest" />
    </el-select>
    <!-- 批量动作收进一个下拉，工具栏只留一行 -->
    <el-dropdown trigger="click" @command="onBatchCommand">
      <el-button>批量 ▾</el-button>
      <template #dropdown>
        <el-dropdown-menu>
          <el-dropdown-item v-if="canWrite" command="confirm" :disabled="!selectedCount"
            >批量确认（{{ selectedCount }}）</el-dropdown-item
          >
          <el-dropdown-item v-if="canWrite" command="analyze" divided>批量分析</el-dropdown-item>
          <el-dropdown-item v-if="canDeep" command="deep" :divided="canWrite"
            >全量深度分析</el-dropdown-item
          >
          <el-dropdown-item v-if="selectedCount" command="clear" :divided="canWrite || canDeep"
            >清空选择（{{ selectedCount }}）</el-dropdown-item
          >
          <el-dropdown-item command="collapse" divided>{{
            collapseGroups ? '展开同组' : '按组折叠'
          }}</el-dropdown-item>
        </el-dropdown-menu>
      </template>
    </el-dropdown>
    <!-- 同步类动作收进一个下拉 -->
    <el-dropdown
      trigger="click"
      v-hasPermi="['channel:project-dev:update']"
      @command="onSyncCommand"
    >
      <el-button>同步 ▾</el-button>
      <template #dropdown>
        <el-dropdown-menu>
          <el-dropdown-item command="all" :disabled="!!runningSync">同步全部仓库</el-dropdown-item>
          <el-dropdown-item command="commits">同步提交</el-dropdown-item>
          <el-dropdown-item command="branch">回填默认分支</el-dropdown-item>
        </el-dropdown-menu>
      </template>
    </el-dropdown>
    <!-- 研发设置不单独占菜单，从代码仓库右上角进来 -->
    <el-button
      plain
      v-hasPermi="['channel:dev-setting:query']"
      @click="router.push({ path: '/dev-space/dev-setting' })"
      >研发设置</el-button
    >
  </div>
</template>

<script setup lang="ts">
import { useRouter } from 'vue-router'
import { ROLE_LABEL } from '../dev/devLabels'

/**
 * 代码仓库筛选工具栏（从 devrepository/index.vue 机械抽出）：状态页签、关键字、角色 / 推荐 / 排序、
 * 批量动作与同步下拉、研发设置入口。查询参数由父组件双向绑定，动作通过回调抛回父组件。
 */
defineOptions({ name: 'DevToolbar' })

const props = defineProps<{
  matchStatus: string
  keyword: string
  role: string
  suggestion: string
  sort: string
  collapseGroups: boolean
  canWrite: boolean
  canDeep: boolean
  selectedCount: number
  counts: Record<string, number>
  runningSync: boolean
}>()

const emit = defineEmits<{
  'update:matchStatus': [value: string]
  'update:keyword': [value: string]
  'update:role': [value: string]
  'update:suggestion': [value: string]
  'update:sort': [value: string]
  handleQuery: []
  batchCommand: [command: string]
  syncCommand: [command: string]
}>()

const router = useRouter()

const matchStatus = computed({
  get: () => props.matchStatus,
  set: (v) => emit('update:matchStatus', v)
})
const keyword = computed({
  get: () => props.keyword,
  set: (v) => emit('update:keyword', v)
})
const role = computed({
  get: () => props.role,
  set: (v) => emit('update:role', v)
})
const suggestion = computed({
  get: () => props.suggestion,
  set: (v) => emit('update:suggestion', v)
})
const sort = computed({
  get: () => props.sort,
  set: (v) => emit('update:sort', v)
})

const handleQuery = () => emit('handleQuery')
const onBatchCommand = (c: string) => emit('batchCommand', c)
const onSyncCommand = (c: string) => emit('syncCommand', c)
</script>

<style scoped lang="scss">
.dev-repo__head {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
  flex-wrap: wrap;
}
</style>
