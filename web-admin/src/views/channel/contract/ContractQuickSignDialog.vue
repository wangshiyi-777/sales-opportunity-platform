<template>
  <!-- E-27：行内补签署日并转已签 -->
  <el-dialog
    :model-value="visible"
    @update:model-value="emit('update:visible', $event)"
    title="补签署日并转为已签"
    width="420px"
    append-to-body
  >
    <div class="quick-sign">
      <div class="quick-sign__name">{{ target?.name }}</div>
      <el-form label-position="top">
        <el-form-item label="签署日期" required>
          <el-date-picker
            :model-value="date"
            @update:model-value="emit('update:date', $event)"
            type="date"
            value-format="YYYY-MM-DD"
            :disabled-date="(d: Date) => d.getTime() > Date.now()"
            class="!w-full"
          />
        </el-form-item>
      </el-form>
      <div class="quick-sign__hint">
        转签会校验合同金额、签署附件与签约主体，缺一项会退回；缺附件的去「编辑」里上传后保存。
      </div>
    </div>
    <template #footer>
      <el-button @click="emit('update:visible', false)">取消</el-button>
      <el-button type="primary" :loading="saving" @click="emit('submit')">确认转为已签</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { Contract } from '@/api/channel/contract'

/**
 * E-27：行内补签署日并转为已签的弹窗。
 * 状态与提交动作全部由父组件（contract/index.vue 的 useContractQuickSign）持有，这里只按原样渲染。
 */
defineOptions({ name: 'ContractQuickSignDialog' })

const props = defineProps<{
  visible: boolean
  saving: boolean
  target?: Contract
  date?: string
}>()
const emit = defineEmits<{
  'update:visible': [value: boolean]
  'update:date': [value?: string]
  submit: []
}>()
</script>
