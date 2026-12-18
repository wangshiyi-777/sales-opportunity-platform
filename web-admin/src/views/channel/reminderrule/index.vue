<template>
  <div class="reminder-rule">
    <el-skeleton v-if="firstLoading" :rows="5" animated />
    <template v-else>
      <!-- 全关掉了最容易被忽略：待办就再也不会自动冒出来，先点一句 -->
      <div v-if="list.length && disabledCount === list.length" class="reminder-rule__off">
        所有提醒规则都已关闭，待办不会再自动生成
      </div>
      <div v-for="rule in list" :key="rule.id" class="reminder-rule__row">
        <div class="reminder-rule__main">
          <div class="reminder-rule__text">
            <span class="reminder-rule__name">{{ rule.name }}</span>
            <span class="reminder-rule__sentence">
              超过
              <el-input-number
                v-model="rule.thresholdDays"
                :min="0"
                :max="9999"
                :controls="false"
                size="small"
                class="reminder-rule__num"
                @change="() => save(rule)"
              />
              天触发，之后每
              <el-input-number
                v-model="rule.repeatIntervalDays"
                :min="0"
                :max="999"
                :controls="false"
                size="small"
                class="reminder-rule__num"
                @change="() => save(rule)"
              />
              天再提醒一次
            </span>
          </div>
          <div v-if="rule.remark" class="reminder-rule__hint">{{ rule.remark }}</div>
        </div>
        <el-switch v-model="rule.enabled" @change="() => save(rule)" />
      </div>
      <el-empty v-if="!list.length" description="没有提醒规则" :image-size="80" />
    </template>
  </div>
</template>

<script setup lang="ts">
import { ReminderRuleApi, ReminderRule } from '@/api/channel/reminderrule'

/**
 * 提醒规则（原代码生成的增删改查表）。
 *
 * 原来是一张带「规则编码 / 类型 / 通知渠道 / 附加规则参数」的表 + 搜索区，业务看不懂。
 * 改成一行一条开关：一句话 + 阈值/间隔可直接改 + 启用开关。
 */
defineOptions({ name: 'ChannelReminderRule' })

const message = useMessage()
const firstLoading = ref(true)
const loading = ref(false)
const list = ref<ReminderRule[]>([])
// 已关闭的规则条数（用于判断是不是全关了）
const disabledCount = computed(() => list.value.filter((rule) => !rule.enabled).length)


const getList = async () => {
  loading.value = true
  try {
    const data = await ReminderRuleApi.getReminderRulePage({ pageNo: 1, pageSize: 100 })
    list.value = data.list
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

const save = async (rule: ReminderRule) => {
  try {
    await ReminderRuleApi.updateReminderRule({
      id: rule.id,
      code: rule.code,
      name: rule.name,
      kind: rule.kind,
      enabled: rule.enabled,
      thresholdDays: rule.thresholdDays,
      repeatIntervalDays: rule.repeatIntervalDays,
      notifyChannels: rule.notifyChannels,
      parameters: rule.parameters,
      remark: rule.remark
    })
    message.success('已保存')
  } catch {
    getList()
  }
}

onMounted(getList)
</script>

<style scoped>
.reminder-rule__row {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 14px 4px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.reminder-rule__row:last-child {
  border-bottom: none;
}

.reminder-rule__main {
  flex: 1;
  min-width: 0;
}

.reminder-rule__text {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  font-size: 14px;
  color: var(--el-text-color-regular);
}

.reminder-rule__name {
  font-weight: 600;
  color: var(--el-text-color-primary);
  margin-right: 4px;
}

.reminder-rule__num {
  width: 66px;
}

.reminder-rule__num :deep(.el-input__inner) {
  text-align: center;
}

.reminder-rule__hint {
  margin-top: 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>

<style lang="scss" scoped>
.reminder-rule__off {
  margin-bottom: 8px;
  padding: 6px 10px;
  font-size: 12px;
  color: var(--el-color-warning-dark-2);
  border: 1px solid var(--el-color-warning-light-5);
  border-radius: var(--el-border-radius-base);
}
</style>
