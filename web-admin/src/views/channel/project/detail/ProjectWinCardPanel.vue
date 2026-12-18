<template>
  <section v-if="card" class="win-card ch-panel">
    <div class="win-card__head ch-group-title">
      <span>拿单把握</span>
      <span v-if="redFlag" class="win-card__flag">停滞超过 7 天，建议今天跟一下</span>
      <el-button
        v-if="!editing && canEdit"
        class="win-card__edit"
        link
        type="primary"
        size="small"
        @click="startEdit"
      >
        改一下
      </el-button>
    </div>

    <!-- 只读态 -->
    <div v-if="!editing" class="win-card__body">
      <div class="win-card__row">
        <span class="win-card__label">把握度</span>
        <template v-if="card.winProbability != null">
          <span class="win-card__value ch-num">{{ card.winProbability }}%</span>
          <span class="ch-tag">{{ probabilityLabel }}</span>
        </template>
        <span v-else class="win-card__muted">还没填</span>
      </div>
      <div class="win-card__row">
        <span class="win-card__label">当前卡点</span>
        <template v-if="card.blockerTags?.length">
          <span v-for="tag in card.blockerTags" :key="tag" class="ch-tag win-card__tag">{{
            tagLabel(tag)
          }}</span>
        </template>
        <span v-else class="win-card__muted">无</span>
      </div>
      <div class="win-card__row">
        <span class="win-card__label">关键决策人</span>
        <span :class="card.decisionMaker ? 'win-card__value' : 'win-card__muted'">
          {{ card.decisionMaker || '还没填' }}
        </span>
      </div>
      <div class="win-card__row">
        <span class="win-card__label">竞争对手</span>
        <span :class="card.competitorInfo ? 'win-card__value' : 'win-card__muted'">
          {{ card.competitorInfo || '还没填' }}
        </span>
      </div>
    </div>

    <!-- 编辑态 -->
    <div v-else class="win-card__body">
      <!-- E-51：把握度用滑杆一拖到档（四档是谈单节奏的常识分界），拖到哪档下面就说这一档什么意思 -->
      <div class="win-card__row win-card__row--slider">
        <span class="win-card__label">把握度</span>
        <div class="win-card__slider">
          <el-slider
            :model-value="currentProbabilityIndex"
            :min="0"
            :max="WIN_PROBABILITY_OPTIONS.length - 1"
            :step="1"
            :marks="probabilityMarks"
            :show-tooltip="false"
            @update:model-value="(value: number | number[]) => onSliderChange(Number(value))"
          />
          <div class="win-card__slider-hint">
            <b>{{ sliderLabel }}</b>
            <span>{{ sliderHint }}</span>
          </div>
        </div>
      </div>
      <div class="win-card__row">
        <span class="win-card__label">当前卡点</span>
        <div class="win-card__tags">
          <el-checkbox-group v-model="formBlockerTags">
            <el-checkbox
              v-for="dict in blockerOptions"
              :key="dict.value"
              :value="dict.value"
              :label="dict.value"
            >
              {{ dict.label }}
            </el-checkbox>
          </el-checkbox-group>
          <el-input
            v-model="customTag"
            size="small"
            placeholder="其他卡点，回车添加"
            class="win-card__custom"
            @keyup.enter="addCustomTag"
          />
          <!-- E-51：常见卡点短语——一句话就点进去，不用每次现想怎么写 -->
          <div class="win-card__phrases">
            <span class="win-card__phrases-title">常见卡点</span>
            <button
              v-for="phrase in BLOCKER_PHRASES"
              :key="phrase"
              type="button"
              class="win-card__phrase"
              :disabled="form.blockerTags?.includes(phrase)"
              @click="addPhrase(phrase)"
            >
              {{ phrase }}
            </button>
          </div>
        </div>
      </div>
      <div class="win-card__row">
        <span class="win-card__label">关键决策人</span>
        <el-input
          v-model="form.decisionMaker"
          size="small"
          maxlength="100"
          placeholder="谁拍板，一句话"
        />
      </div>
      <div class="win-card__row">
        <span class="win-card__label">竞争对手</span>
        <el-input
          v-model="form.competitorInfo"
          size="small"
          maxlength="300"
          placeholder="谁在抢单，一句话"
        />
      </div>
      <div class="win-card__actions">
        <el-button size="small" @click="editing = false">取消</el-button>
        <el-button size="small" type="primary" :loading="saving" @click="submit">保存</el-button>
      </div>
    </div>
  </section>
</template>

<script setup lang="ts">
import { WinCard, WinCardApi, WIN_PROBABILITY_OPTIONS } from '@/api/channel/wincard'
import { DICT_TYPE, getStrDictOptions } from '@/utils/dict'
import { checkPermi } from '@/utils/permission'

/**
 * 商机「拿单作战卡」（二期 §2.2），嵌在项目详情顶栏。
 *
 * 视觉遵守《UI视觉升级与设计规范》：白底细边框、浅灰标签、不用彩色胶囊，
 * 红灯只用文字提示（不铺红底，红底只留给欠款）。
 */
defineOptions({ name: 'ProjectWinCardPanel' })

const props = defineProps<{ opportunityId?: number }>()
const emit = defineEmits<{ changed: [] }>()

const message = useMessage()
const card = ref<WinCard>()
const editing = ref(false)
const saving = ref(false)
const customTag = ref('')
const form = reactive<WinCard>({
  winProbability: null,
  blockerTags: [],
  decisionMaker: '',
  competitorInfo: ''
})
const formBlockerTags = computed({
  get: () => form.blockerTags ?? [],
  set: (value) => {
    form.blockerTags = value as string[]
  }
})

// ---------------------------------------------------------------- E-51 把握度滑杆 + 卡点短语

/** 常见卡点短语（中文直说，记入 blockerTags 原样显示） */
const BLOCKER_PHRASES = [
  '要先走内部流程',
  '在等预算下来',
  '竞争对手在抢',
  '决策人还没见上',
  '方案要重做一版',
  '价格谈不拢'
]

/** 滑杆位置 ↔ 档位值 */
const currentProbabilityIndex = computed(() => {
  const value = form.winProbability
  const index = WIN_PROBABILITY_OPTIONS.findIndex((item) => item.value === value)
  return index >= 0 ? index : 0
})

const selection = computed(() => WIN_PROBABILITY_OPTIONS[currentProbabilityIndex.value])
const sliderLabel = computed(() => selection.value?.label ?? '还没选')
/** 每一档一句人话：让「拖到 50%」有实际含义 */
const sliderHint = computed(
  () =>
    ({
      20: '刚接上线，需求还没摸清',
      50: '方案在比拼，对方在比价',
      80: '口头答应了，差最后一步签章',
      95: '已经在走签章，盯紧盖章与回款条件'
    })[selection.value?.value ?? 0] ?? '拖到一个最接近现在的档'
)

/** 滑杆上的四个档位刻度（只显示百分比，窄屏不挤） */
const probabilityMarks = computed(() =>
  WIN_PROBABILITY_OPTIONS.reduce<Record<number, string>>((acc, item, index) => {
    acc[index] = `${item.value}%`
    return acc
  }, {})
)

const onSliderChange = (index: number) => {
  form.winProbability = WIN_PROBABILITY_OPTIONS[index]?.value ?? null
}

const addPhrase = (phrase: string) => {
  if (form.blockerTags?.includes(phrase)) return
  form.blockerTags = [...(form.blockerTags ?? []), phrase]
}

const canEdit = computed(() => checkPermi(['channel:opportunity:update']))
const blockerOptions = computed(() => getStrDictOptions(DICT_TYPE.CHANNEL_BLOCKER_TAG))

/** 把握度只展示四档 + 终态 */
const probabilityLabel = computed(() => {
  const value = card.value?.winProbability
  if (value === 100) return '已赢单'
  if (value === 0) return '已丢单'
  return WIN_PROBABILITY_OPTIONS.find((item) => item.value === value)?.label ?? ''
})

/** 卡点显示中文；自定义短语原样显示 */
const tagLabel = (tag: string) =>
  blockerOptions.value.find((item) => item.value === tag)?.label ?? tag

/** 红灯由后端统一判定（7 天未跟进 + 近 7 天把握度下调），前端不再自己算，避免两边口径不一致 */
const redFlag = computed(() => card.value?.redFlag === true)

const load = async () => {
  if (!props.opportunityId) {
    card.value = undefined
    return
  }
  try {
    card.value = await WinCardApi.get(props.opportunityId)
  } catch {
    card.value = undefined
  }
}

const startEdit = () => {
  Object.assign(form, {
    winProbability: card.value?.winProbability ?? null,
    blockerTags: [...(card.value?.blockerTags ?? [])],
    decisionMaker: card.value?.decisionMaker ?? '',
    competitorInfo: card.value?.competitorInfo ?? ''
  })
  customTag.value = ''
  editing.value = true
}

const addCustomTag = () => {
  const value = customTag.value.trim()
  if (!value) return
  if (!form.blockerTags?.includes(value)) form.blockerTags = [...(form.blockerTags ?? []), value]
  customTag.value = ''
}

const submit = async () => {
  if (!props.opportunityId) return
  saving.value = true
  try {
    await WinCardApi.save({ ...form, opportunityId: props.opportunityId })
    message.success('已保存')
    editing.value = false
    await load()
    emit('changed')
  } finally {
    saving.value = false
  }
}

watch(() => props.opportunityId, load, { immediate: true })
</script>

<style scoped>
.win-card {
  margin-bottom: 12px;
}

.win-card__head {
  margin-bottom: 6px;
}

.win-card__flag {
  font-size: 12px;
  font-weight: 400;
  color: var(--ch-amber);
}

.win-card__edit {
  margin-left: auto;
}

.win-card__body {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.win-card__row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  padding: 5px 0;
  font-size: 13px;
  border-bottom: 1px solid var(--ch-border-light);
}

.win-card__row:last-child {
  border-bottom: none;
}

.win-card__label {
  flex: 0 0 76px;
  color: var(--ch-ink-3);
}

.win-card__value {
  color: var(--ch-ink);
}

.win-card__muted {
  color: var(--ch-ink-3);
}

.win-card__tag {
  margin-right: 2px;
}

.win-card__tags {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  align-items: center;
}

.win-card__custom {
  width: 180px;
}

.win-card__slider {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 0 10px 4px 4px;
}

.win-card__slider :deep(.el-slider__marks-text) {
  font-size: 11px;
  color: var(--el-text-color-placeholder);
  white-space: nowrap;
}

.win-card__slider-hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);

  b {
    margin-right: 8px;
    color: var(--el-text-color-primary);
    font-weight: 500;
  }
}

.win-card__phrases {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  margin-top: 6px;
}

.win-card__phrases-title {
  font-size: 12px;
  color: var(--el-text-color-placeholder);
}

.win-card__phrase {
  height: 22px;
  padding: 0 8px;
  font-size: 12px;
  color: var(--el-text-color-regular);
  background: var(--el-fill-color-light);
  border: 1px dashed var(--el-border-color);
  border-radius: 4px;
  cursor: pointer;

  &:hover:not(:disabled) {
    color: var(--el-color-primary);
    border-color: var(--el-color-primary-light-5);
  }

  &:disabled {
    opacity: 0.45;
    cursor: default;
  }
}

.win-card__actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding-top: 8px;
}
</style>
