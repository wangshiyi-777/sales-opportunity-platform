<template>
  <!--
    右侧无遮罩速览分栏：不挡列表，点列表下一行就能换单。
    只在宽度够的时候占位，窄屏（手机 / 竖屏平板）由看板直接跳详情页。

    七期 A-13：拆成四个子件（四段进度 / 钱 / 最近跟进 / 没做完的事），
    本文件只留壳层（抬头 + 上一单下一单 + 整页打开 + 骨架屏）。
  -->
  <aside
    class="peek"
    :class="{ cd: isLiquid, 'peek--in-drawer': inDrawer }"
    :data-glass="isLiquid ? 'card' : undefined"
    aria-label="项目速览"
  >
    <div class="peek__head">
      <div class="peek__title">
        <span class="peek__name" :title="row?.name ?? ''">{{ row?.name || '—' }}</span>
        <span class="peek__meta">
          <template v-if="cleanCode(row?.code)">{{ cleanCode(row?.code) }}</template>
          <template v-if="peek?.stageLabel">
            <span v-if="cleanCode(row?.code)" class="peek__dot">·</span>{{ peek.stageLabel }}
          </template>
        </span>
      </div>
      <div class="peek__ops">
        <el-tooltip content="上一单（K 或 ↑）" placement="bottom">
          <button type="button" class="peek__op" :disabled="!canPrev" @click="emit('step', -1)">
            <ChIcon name="chevron-down" :size="13" class="peek__op-up" />
          </button>
        </el-tooltip>
        <el-tooltip content="下一单（J 或 ↓）" placement="bottom">
          <button type="button" class="peek__op" :disabled="!canNext" @click="emit('step', 1)">
            <ChIcon name="chevron-down" :size="13" />
          </button>
        </el-tooltip>
        <span class="peek__pos">{{ positionLabel }}</span>
        <el-tooltip content="整页打开" placement="bottom">
          <button type="button" class="peek__op" @click="emit('open', row?.opportunityId)">
            <ChIcon name="arrow-right" :size="13" />
          </button>
        </el-tooltip>
        <el-tooltip content="关闭（Esc）" placement="bottom">
          <button type="button" class="peek__op" @click="emit('close')">
            <ChIcon name="close" :size="13" />
          </button>
        </el-tooltip>
      </div>
    </div>

    <div v-if="loading && !peek" class="peek__loading">
      <el-skeleton :rows="6" animated />
    </div>

    <div v-else class="peek__body">
      <ProjectPeekSegments :peek="peek" />
      <ProjectPeekMoney :row="row" />
      <ProjectPeekFollowUps
        :opportunity-id="row?.opportunityId"
        :follow-ups="peek?.followUps ?? []"
        :can-write-commercial="canWriteCommercial"
        @saved="onSaved"
      />
      <ProjectPeekTasks :tasks="peek?.tasks ?? []" />
    </div>
  </aside>
</template>

<script setup lang="ts">
import ChIcon from '../components/ChIcon.vue'
import ProjectPeekSegments from './peek/ProjectPeekSegments.vue'
import ProjectPeekMoney from './peek/ProjectPeekMoney.vue'
import ProjectPeekFollowUps from './peek/ProjectPeekFollowUps.vue'
import ProjectPeekTasks from './peek/ProjectPeekTasks.vue'
import { ProjectApi, ProjectBoardRow, ProjectPeekResult } from '@/api/channel/project'
import { useUiEdition } from '@/hooks/web/useUiEdition'

defineOptions({ name: 'ProjectQuickPeekDrawer' })

const { isLiquid } = useUiEdition()

/** R3-15：抬头去掉机读编码前缀（XLS- / XLS-INV- 等），与移动端 cleanMobileText 同一口径 */
const cleanCode = (code?: string | null) => {
  if (!code) return ''
  return String(code)
    .replace(/[（(]\s*Excel\s*导入\s*[）)]/gi, '')
    .replace(/XLS-(?:INV-)?[A-Za-z0-9._-]+/gi, '')
    .replace(/^\s*[·\-|：:]\s*/, '')
    .replace(/\s{2,}/g, ' ')
    .trim()
}

const props = defineProps<{
  row?: ProjectBoardRow | null
  /** 当前在第几单 / 共几单，给 J、K 切单时心里有数 */
  position?: { index: number; total: number } | null
  canPrev?: boolean
  canNext?: boolean
  /** R3-10：窄屏由看板用 92% 抽屉承载时，内层填满抽屉、去掉固定宽与边框圆角 */
  inDrawer?: boolean
}>()

const emit = defineEmits<{
  (e: 'close'): void
  (e: 'open', id?: number): void
  (e: 'step', delta: number): void
  (e: 'saved', payload: { opportunityId: number; content: string }): void
}>()

const peek = ref<ProjectPeekResult | null>(null)
const loading = ref(false)

const canWriteCommercial = computed(() => props.row?.canWriteCommercial === true)

const positionLabel = computed(() => {
  if (!props.position || props.position.total <= 0) return ''
  return `${props.position.index + 1}/${props.position.total}`
})

let seq = 0
const load = async (id?: number) => {
  if (!id) {
    peek.value = null
    return
  }
  const requestSeq = ++seq
  loading.value = true
  try {
    const data = await ProjectApi.getPeek(id)
    if (requestSeq === seq) peek.value = data
  } catch {
    if (requestSeq === seq) peek.value = null
  } finally {
    if (requestSeq === seq) loading.value = false
  }
}

watch(
  () => props.row?.opportunityId,
  (id) => load(id),
  { immediate: true }
)

/** 记一句成功后重拉最近跟进，让刚写的那句立刻出现在时间轴上 */
const onSaved = (payload: { opportunityId: number; content: string }) => {
  emit('saved', payload)
  load(props.row?.opportunityId)
}

defineExpose({ reload: () => load(props.row?.opportunityId) })
</script>

<style scoped lang="scss">
.peek {
  display: flex;
  flex: none;
  flex-direction: column;
  width: 440px;
  height: calc(100vh - 200px);
  min-height: 360px;
  overflow: hidden;
  background: var(--ap-bg-stage, var(--el-bg-color));
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;

  &__head {
    display: flex;
    align-items: flex-start;
    justify-content: space-between;
    gap: 8px;
    padding: 12px 14px 10px;
    border-bottom: 1px solid var(--el-border-color-lighter);
  }

  &__title {
    min-width: 0;
  }

  &__name {
    display: block;
    overflow: hidden;
    font-size: 15px;
    font-weight: 500;
    color: var(--ap-ink-1, var(--el-text-color-primary));
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &__meta {
    font-size: 12px;
    color: var(--ap-ink-3, var(--el-text-color-secondary));
  }

  &__dot {
    margin: 0 4px;
  }

  &__ops {
    display: flex;
    flex: none;
    align-items: center;
    gap: 2px;
  }

  &__op {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 24px;
    height: 24px;
    color: var(--ap-ink-2, var(--el-text-color-secondary));
    cursor: pointer;
    background: transparent;
    border: 0.5px solid transparent;
    border-radius: 999px;

    &:hover:not(:disabled) {
      color: var(--ap-cobalt, var(--el-color-primary));
      background: var(--ap-bg-hover, var(--el-fill-color-light));
      border-color: var(--ap-line, var(--el-border-color-lighter));
    }

    &:disabled {
      cursor: default;
      opacity: 0.35;
    }
  }

  &__op-up {
    transform: rotate(180deg);
  }

  &__pos {
    margin: 0 4px;
    font-size: 11.5px;
    color: var(--ap-ink-3, var(--el-text-color-secondary));
    font-variant-numeric: tabular-nums;
  }

  &__body {
    flex: 1;
    padding: 2px 14px 16px;
    overflow-y: auto;
  }

  &__loading {
    padding: 16px;
  }
}

/* 浅色外框下的圆角随 1B 同心阶梯收一圈 */
html:is([data-ui-edition='apple'], [data-ui-edition='liquid']) .peek {
  border-radius: var(--ap-r-group);
  border: 0.5px solid var(--ap-line);
}

/* R3-10：窄屏 92% 抽屉里由速览自己撑满，不再套一层 440px 带边框圆角的嵌套盒 */
html[data-ui-edition='liquid'] .peek.peek--in-drawer {
  width: 100%;
  height: 100%;
  min-height: 0;
  border: 0;
  border-radius: 0;
  background: transparent;
}

/* 老版速览壳层：还原原来的 8px 圆角与 1px 浅边，不带走新版同心圆角 */
html[data-ui-edition='classic'] .peek {
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
}

/* 老版：块头收起，只留字段本体，不改变老版速览观感 */
html[data-ui-edition='classic'] .peek :deep(.peek-block__head) {
  display: none;
}
</style>
