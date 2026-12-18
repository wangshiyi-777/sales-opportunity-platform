<template>
  <section v-hasPermi="['channel:opportunity:update']" class="ap-form-group">
    <div class="ap-form-group__title">
      <ChIcon name="coin" :size="13" />
      <span>价格与结算</span>
      <span class="ap-form-group__hint">留空就用确认报价里的值</span>
    </div>
    <el-form :model="price.priceForm" label-position="top">
      <div class="ap-form-grid-2">
        <div class="af-cell">
          <div class="af-cell__head"><ChIcon name="coin" :size="13" />成本价</div>
          <el-form-item>
            <el-input
              v-model="price.priceForm.costPrice"
              placeholder="我们报的开发成本，不知道就留空"
              clearable
            >
              <template #append>元</template>
            </el-input>
            <div v-if="price.costWan.value" class="evd__hint">= {{ price.costWan.value }}</div>
          </el-form-item>
        </div>
        <div class="af-cell">
          <div class="af-cell__head"><ChIcon name="coin" :size="13" />约定价</div>
          <el-form-item>
            <el-input
              v-model="price.priceForm.agreedPrice"
              placeholder="电信约定给我们的价格，不知道就留空"
              clearable
            >
              <template #append>元</template>
            </el-input>
          </el-form-item>
        </div>
      </div>
      <div class="ap-form-grid-2">
        <div class="af-cell">
          <div class="af-cell__head"><ChIcon name="layers" :size="13" />结算方式</div>
          <el-form-item>
            <el-select
              v-model="price.priceForm.settlementMethod"
              placeholder="未知"
              clearable
              class="!w-full"
            >
              <el-option
                v-for="item in SETTLEMENT_OPTIONS"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
          </el-form-item>
        </div>
        <div class="af-cell">
          <div class="af-cell__head"><ChIcon name="building" :size="13" />回款通道</div>
          <el-form-item>
            <PartySelect
              v-model="price.priceForm.collectionPartyId"
              placeholder="经谁回款，如季总；直接回款留空"
            />
          </el-form-item>
        </div>
      </div>
    </el-form>
    <div class="af-foot-note">
      开发成本差额 = 成本价 − 约定价；实际收款差额 = 约定价 − 合同价 −
      签约时被扣的通道费。价格留空时使用确认报价里的我方成本 / 给渠道结算价。
    </div>
    <div class="evd__save">
      <el-button type="primary" :loading="price.priceSaving.value" @click="price.savePrice">
        保存价格与结算
      </el-button>
    </div>
  </section>
</template>

<script setup lang="ts">
import { inject } from 'vue'
import { SETTLEMENT_OPTIONS } from '@/api/channel/debt'
import PartySelect from './PartySelect.vue'
import ChIcon from '../components/ChIcon.vue'
import { EVIDENCE_PRICE_KEY, type EvidencePriceContext } from './useEvidencePrice'

/**
 * 「价格与结算」分组（从 EvidenceDialog.vue 机械抽出）。
 * 表单与保存逻辑由父组件经 provide 注入（useEvidencePrice），模板与样式零改动，仍挂在 .agent-card 外层的抽屉里。
 */
defineOptions({ name: 'EvidencePriceSection' })

const price = inject(EVIDENCE_PRICE_KEY) as EvidencePriceContext
</script>

<style scoped>
.evd__hint {
  margin-top: 2px;
  font-size: 11.5px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
  font-variant-numeric: tabular-nums;
}

.evd__save {
  padding: 0 0 12px;
}
</style>
