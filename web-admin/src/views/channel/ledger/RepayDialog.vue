<template>
  <el-dialog
    :model-value="visible"
    title="登记还款"
    width="460px"
    @update:model-value="(v) => emit('update:visible', v)"
  >
    <el-form :model="form" label-width="90px">
      <el-form-item label="还款金额">
        <el-input v-model="form.amount" placeholder="如 200000">
          <template #append>元</template>
        </el-input>
      </el-form-item>
      <el-form-item label="还款方式">
        <el-radio-group v-model="form.repayKind">
          <el-radio-button value="cash">现金</el-radio-button>
          <el-radio-button value="offset">项目抵债</el-radio-button>
        </el-radio-group>
      </el-form-item>
      <el-form-item v-if="form.repayKind === 'offset'" label="抵债项目">
        <el-select v-model="form.offsetOpportunityId" filterable placeholder="选一个项目">
          <el-option
            v-for="item in projects"
            :key="item.opportunityId"
            :label="item.opportunityName"
            :value="item.opportunityId"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="还款日期">
        <el-date-picker
          v-model="form.repaidDate"
          type="date"
          value-format="YYYY-MM-DD"
          class="!w-full"
        />
      </el-form-item>
      <el-form-item label="备注">
        <el-input v-model="form.remark" maxlength="500" placeholder="如：补 XX 项目差额" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="emit('update:visible', false)">取消</el-button>
      <el-button type="primary" :loading="saving" @click="emit('submit')">确定</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import type { DebtProject } from '@/api/channel/debt'

/**
 * 登记还款弹窗（从 ledger/index.vue 机械抽出，结构与字段原样搬）：
 * 现金 / 项目抵债两种方式，金额、日期、备注；幂等键与提交逻辑由父组件持有。
 */
defineOptions({ name: 'LedgerRepayDialog' })

defineProps<{
  visible: boolean
  saving: boolean
  projects: DebtProject[]
}>()
/** 还款表单由父组件持有，双向绑定回写父组件的 repayForm（defineModel） */
const form = defineModel<{
  amount: string
  repayKind: 'cash' | 'offset'
  offsetOpportunityId?: number
  repaidDate: string
  remark: string
  requestKey: string
}>('form', {
  default: () => ({
    amount: '',
    repayKind: 'cash',
    repaidDate: '',
    remark: '',
    requestKey: ''
  })
})
const emit = defineEmits<{ 'update:visible': [v: boolean]; submit: [] }>()
</script>
