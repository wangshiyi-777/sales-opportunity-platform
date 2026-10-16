<template>
  <div>
    <div class="pattern-title">付款条款对比：不同付款条款下的实际回款速度</div>
    <PaymentTermPage />
    <div class="pattern-title">客户预算节奏：最终客户历来几月签约、几月付款</div>
    <BudgetRhythmPage />
  </div>
</template>

<script setup lang="ts">
import PaymentTermPage from '../paymentterm/index.vue'
import BudgetRhythmPage from '../budgetrhythm/index.vue'

/** 回款规律：付款条款对比（52）＋客户预算节奏（49），谈付款条件、排回款预期时看 */
defineOptions({ name: 'ChannelCollectionPatternPanel' })
</script>

<style scoped>
.pattern-title {
  margin: 4px 0 8px;
  font-size: 13px;
  font-weight: 600;
}
</style>
