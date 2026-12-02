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
          <span v-for="tag in card.blockerTags" :key="tag" class="ch-tag win-card__tag">{{ tagLabel(tag) }}</span>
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
      <div class="win-card__row">
        <span class="win-card__label">把握度</span>
        <el-radio-group v-model="formWinProbability" size="small">
          <el-radio-button
            v-for="option in WIN_PROBABILITY_OPTIONS"
            :key="option.value"
            :value="option.value"
          >
            {{ option.label }}
          </el-radio-button>
        </el-radio-group>
      </div>
      <div class="win-card__row">
        <span class="win-card__label">当前卡点</span>
        <div class="win-card__tags">
          <el-checkbox-group v-model="formBlockerTags">
            <el-checkbox v-for="dict in blockerOptions" :key="dict.value" :value="dict.value" :label="dict.value">
              {{ dict.label }}
            </el-checkbox>
          </el-checkbox-group>
          <el-input v-model="customTag" size="small" placeholder="其他卡点，回车添加" class="win-card__custom" @keyup.enter="addCustomTag" />
        </div>
      </div>
      <div class="win-card__row">
        <span class="win-card__label">关键决策人</span>
        <el-input v-model="form.decisionMaker" size="small" maxlength="100" placeholder="谁拍板，一句话" />
      </div>
      <div class="win-card__row">
        <span class="win-card__label">竞争对手</span>
        <el-input v-model="form.competitorInfo" size="small" maxlength="300" placeholder="谁在抢单，一句话" />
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
const form = reactive<WinCard>({ winProbability: null, blockerTags: [], decisionMaker: '', competitorInfo: '' })
/** el-radio-group / el-checkbox-group 不接受 null：用一个总是非空的可写代理 */
const formWinProbability = computed({
  get: () => form.winProbability ?? undefined,
  set: (value) => { form.winProbability = value as number | undefined }
})
const formBlockerTags = computed({
  get: () => form.blockerTags ?? [],
  set: (value) => { form.blockerTags = value as string[] }
})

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
const tagLabel = (tag: string) => blockerOptions.value.find((item) => item.value === tag)?.label ?? tag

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

.win-card__actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding-top: 8px;
}
</style>
