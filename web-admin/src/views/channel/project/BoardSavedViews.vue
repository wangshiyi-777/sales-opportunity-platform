<template>
  <!--
    E-49：看板「保存视图」。
    当前页签 + 作战预设 + 再筛 + 渠道 + 关键字 + 只看我的，存成一个命名视图（只存在这台电脑），
    之后从下拉里一键切回。同名覆盖，最多留 12 个，避免越存越多。
  -->
  <div class="views">
    <el-dropdown trigger="click" @command="applyView">
      <button type="button" class="views__btn" :title="currentView ? `当前视图：${currentView}` : '保存/切换常用筛选组合'">
        <Icon icon="ep:collection" :size="13" />
        <span>{{ currentView || '视图' }}</span>
        <Icon icon="ep:arrow-down" :size="11" />
      </button>
      <template #dropdown>
        <el-dropdown-menu>
          <el-dropdown-item v-if="!views.length" disabled>还没有保存的视图</el-dropdown-item>
          <el-dropdown-item v-for="view in views" :key="view.name" :command="view.name">
            <span class="views__item">
              <span>{{ view.name }}</span>
              <span class="views__item-hint">{{ describe(view) }}</span>
              <span class="views__del" title="删掉这个视图" @click.stop="removeView(view.name)">×</span>
            </span>
          </el-dropdown-item>
          <el-dropdown-item v-if="views.length" divided @click="clearView">
            不套用视图（只看当前筛选）
          </el-dropdown-item>
        </el-dropdown-menu>
      </template>
    </el-dropdown>
    <button type="button" class="views__btn views__save" title="把当前页签与筛选存成视图" @click="openSave">
      <Icon icon="ep:plus" :size="12" /> 存为视图
    </button>

    <el-dialog v-model="saveVisible" title="存为视图" width="380px" append-to-body>
      <el-form label-position="top">
        <el-form-item label="视图名称" required>
          <el-input v-model="saveName" maxlength="20" placeholder="如：待催收大额" @keydown.enter.prevent="save" />
        </el-form-item>
        <div class="views__preview">
          <div class="views__preview-title">会存下这些条件</div>
          <div class="views__preview-text">{{ describe({ name: '', state: snapshot() }) }}</div>
        </div>
      </el-form>
      <template #footer>
        <el-button @click="saveVisible = false">取消</el-button>
        <el-button type="primary" :disabled="!saveName.trim()" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { Icon } from '@/components/Icon'

defineOptions({ name: 'BoardSavedViews' })

/** 一个视图要记住的全部筛选状态（与看板 query 一一对应） */
export interface BoardViewState {
  tab: string
  flag?: string
  channelPartyId?: number
  keyword: string
  milestoneOverdue?: boolean
  mine?: boolean
  overdueOnly?: boolean
}

interface SavedView {
  name: string
  state: BoardViewState
}

const props = defineProps<{
  /** 当前筛选状态（由看板传入） */
  state: BoardViewState
  /** 当前套用的视图名；空 = 未套用 */
  modelValue?: string
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', name: string): void
  (e: 'apply', state: BoardViewState): void
}>()

const KEY = 'channel-board-views-v1'
const MAX_VIEWS = 12

const readViews = (): SavedView[] => {
  try {
    const list = JSON.parse(localStorage.getItem(KEY) ?? '[]')
    return Array.isArray(list) ? list.filter((item) => item && typeof item.name === 'string' && item.state) : []
  } catch {
    return []
  }
}

const views = ref<SavedView[]>(readViews())
const currentView = computed(() => props.modelValue || '')

const saveVisible = ref(false)
const saveName = ref('')

/** 拍一张当前状态：只认看板真正用到的几个字段 */
const snapshot = (): BoardViewState => ({
  tab: props.state.tab,
  flag: props.state.flag,
  channelPartyId: props.state.channelPartyId,
  keyword: props.state.keyword,
  milestoneOverdue: props.state.milestoneOverdue,
  mine: props.state.mine,
  overdueOnly: props.state.overdueOnly
})

/** 一句人话描述：切视图时知道它到底筛了什么 */
const describe = (view: SavedView) => {
  const parts: string[] = []
  const TAB: Record<string, string> = {
    all: '全部',
    talking: '在谈',
    pending_contract: '待补合同',
    signed: '已签待交付',
    delivering: '交付中',
    collecting: '待收款',
    settled: '已结清',
    lost: '丢单'
  }
  parts.push(TAB[view.state.tab] ?? view.state.tab)
  if (view.state.mine) parts.push('只看我负责')
  if (view.state.overdueOnly) parts.push('只逾期')
  if (view.state.flag === 'missing-price') parts.push('缺价格')
  if (view.state.flag === 'stuck') parts.push('卡住 30 天')
  if (view.state.flag === 'follow-today') parts.push('今日待跟进')
  if (view.state.flag === 'stale-follow') parts.push('超 14 天未跟进')
  if (view.state.flag === 'big-deal') parts.push('大额')
  if (view.state.milestoneOverdue) parts.push('里程碑超期')
  if (view.state.keyword) parts.push(`“${view.state.keyword}”`)
  return parts.join(' · ')
}

const persist = (list: SavedView[]) => {
  views.value = list
  try {
    localStorage.setItem(KEY, JSON.stringify(list))
  } catch {
    // 隐私模式写不了就只在本次会话生效
  }
}

const openSave = () => {
  saveName.value = currentView.value || ''
  saveVisible.value = true
}

const save = () => {
  const name = saveName.value.trim()
  if (!name) return
  const next = [{ name, state: snapshot() }, ...views.value.filter((item) => item.name !== name)].slice(0, MAX_VIEWS)
  persist(next)
  emit('update:modelValue', name)
  saveVisible.value = false
}

const applyView = (name: string) => {
  const view = views.value.find((item) => item.name === name)
  if (!view) return
  emit('update:modelValue', view.name)
  emit('apply', { ...view.state })
}

const clearView = () => emit('update:modelValue', '')

const removeView = (name: string) => {
  persist(views.value.filter((item) => item.name !== name))
  if (currentView.value === name) emit('update:modelValue', '')
}
</script>

<style scoped lang="scss">
.views {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.views__btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  height: 26px;
  padding: 0 8px;
  font-size: 12px;
  color: var(--el-text-color-regular);
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 4px;
  cursor: pointer;

  &:hover {
    color: var(--el-color-primary);
    border-color: var(--el-color-primary-light-5);
  }
}

.views__save {
  color: var(--el-text-color-secondary);
}

.views__item {
  display: grid;
  grid-template-columns: minmax(80px, auto) minmax(0, 1fr) 16px;
  gap: 10px;
  align-items: center;
  font-size: 12px;
}

.views__item-hint {
  color: var(--el-text-color-placeholder);
}

.views__del {
  color: var(--el-text-color-placeholder);

  &:hover {
    color: var(--el-color-danger);
  }
}

.views__preview {
  padding: 8px 10px;
  font-size: 12px;
  background: var(--el-fill-color-lighter);
  border-radius: 4px;
}

.views__preview-title {
  color: var(--el-text-color-secondary);
  margin-bottom: 2px;
}

.views__preview-text {
  color: var(--el-text-color-regular);
}
</style>
