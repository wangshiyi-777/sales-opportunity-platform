<template>
  <!--
    立项向导预检：打开抽屉就把「会带入什么」摊开——
    哪份方案、几条范围、默认里程碑几步几号前、是不是已经立过项。
    不改任何数据，只让人在点「确认派单」前心里有数。
  -->
  <div v-if="preview" class="setup-preview">
    <div class="setup-preview__row" :class="solutionTone">
      <span class="setup-preview__label">交付范围</span>
      <template v-if="preview.solution">
        <span v-if="preview.solution.status === 'confirmed'" class="setup-preview__chip is-ok">已确认</span>
        <span v-else class="setup-preview__chip is-warn">方案未确认</span>
        <span class="setup-preview__text">
          v{{ preview.solution.versionNo }}「{{ preview.solution.title }}」可带入
          <b>{{ preview.solution.itemCount }}</b> 条
        </span>
      </template>
      <span v-else class="setup-preview__text is-muted">没有方案，交付范围先空着，后续在「交付 → 范围」里补</span>
    </div>

    <div v-if="preview.milestone" class="setup-preview__row">
      <span class="setup-preview__label">里程碑</span>
      <span class="setup-preview__text">
        「{{ preview.milestone.name }}」共 <b>{{ preview.milestone.steps?.length ?? 0 }}</b> 步
      </span>
      <div class="setup-preview__steps">
        <span v-for="(step, index) in preview.milestone.steps" :key="index" class="setup-preview__step">
          {{ step.name }}
          <i v-if="step.days != null">第 {{ cumulative(index) }} 天</i>
          <i v-else class="is-muted">未定天数</i>
        </span>
      </div>
    </div>

    <div v-if="preview.hasProject" class="setup-preview__row is-warn">
      <span class="setup-preview__label">注意</span>
      <span class="setup-preview__text">
        这一单已经立过项，再提交只会更新交接信息，不会再建第二个项目
        <template v-if="(preview.existingScopeCount ?? 0) > 0">
          ；已有范围 {{ preview.existingScopeCount }} 条不会再被方案覆盖
        </template>
      </span>
    </div>
  </div>
  <div v-else-if="loading" class="setup-preview is-muted">正在看这单会带入什么…</div>
</template>

<script setup lang="ts">
defineOptions({ name: 'ProjectSetupPreview' })

interface PreviewStep {
  name: string
  days?: number | null
}
interface Preview {
  hasProject?: boolean
  projectId?: number | null
  existingScopeCount?: number
  solution?: {
    versionId: number
    versionNo: number
    title: string
    status: string
    itemCount: number
  } | null
  milestone?: { templateId: number; name: string; steps?: PreviewStep[] } | null
}

const props = defineProps<{ preview: Preview | null; loading?: boolean }>()

/** 方案没确认时整行转警示色：拿草稿立项，范围基线之后还会变 */
const solutionTone = computed(() => {
  const status = props.preview?.solution?.status
  if (!status) return ''
  return status === 'confirmed' ? '' : 'is-warn'
})

/** 里程碑「第 N 天」= 前面各步的累计天数（与后端排计划日期的口径一致） */
const cumulative = (index: number) => {
  const steps = props.preview?.milestone?.steps ?? []
  return steps.slice(0, index + 1).reduce((acc, step) => acc + (Number(step.days) || 0), 0)
}
</script>

<style scoped lang="scss">
.setup-preview {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 10px 12px;
  font-size: 12px;
  line-height: 1.6;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  background: var(--el-fill-color-lighter);

  &.is-muted {
    color: var(--el-text-color-placeholder);
  }
}

.setup-preview__row {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 6px;

  &.is-warn .setup-preview__text {
    color: var(--el-color-warning-dark-2);
  }
}

.setup-preview__label {
  flex: none;
  width: 56px;
  color: var(--el-text-color-secondary);
}

.setup-preview__chip {
  padding: 0 6px;
  font-size: 11px;
  line-height: 17px;
  border-radius: 9px;

  &.is-ok {
    color: var(--el-color-success);
    background: var(--el-color-success-light-9);
  }

  &.is-warn {
    color: var(--el-color-warning-dark-2);
    background: var(--el-color-warning-light-9);
  }
}

.setup-preview__text {
  color: var(--el-text-color-regular);

  &.is-muted {
    color: var(--el-text-color-placeholder);
  }
}

.setup-preview__steps {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  width: 100%;
  padding-left: 62px;
}

.setup-preview__step {
  padding: 0 6px;
  font-size: 11px;
  line-height: 18px;
  color: var(--el-text-color-regular);
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 3px;

  i {
    margin-left: 3px;
    font-style: normal;
    color: var(--el-text-color-secondary);

    &.is-muted {
      color: var(--el-color-warning-dark-2);
    }
  }
}
</style>
