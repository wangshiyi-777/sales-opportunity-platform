<template>
  <div class="reminder-setting">
    <section class="reminder-setting__section">
      <div class="reminder-setting__head">
        <b>提醒规则</b>
        <span>什么时候提醒、多久再提醒一次；关掉就不再产生这类待办</span>
      </div>
      <component :is="ruleComp" />
    </section>

    <section class="reminder-setting__section">
      <div class="reminder-setting__head">
        <b>待发通知</b>
        <span>系统按规则生成、还没发出去的通知</span>
      </div>
      <component :is="draftComp" />
    </section>
  </div>
</template>

<script setup lang="ts">
import { loadChannelPage as load } from '../../components/mergedPage'

/**
 * 提醒规则：一页到底，不再套二级页签（原来「提醒规则 / 待发通知」是两层页签）。
 */
defineOptions({ name: 'ChannelReminderSetting' })

const ruleComp = load('reminderrule')
const draftComp = load('notificationdraft')
</script>

<style scoped>
.reminder-setting {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.reminder-setting__head {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 8px;
}

.reminder-setting__head b {
  font-size: 15px;
}

.reminder-setting__head span {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
