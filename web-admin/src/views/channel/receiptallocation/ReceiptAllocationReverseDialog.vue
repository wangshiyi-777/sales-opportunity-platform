<template>
  <Drawer title="核销冲销" v-model="dialogVisible" width="540">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="loading"
      class="rar-form"
    >
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="layers" :size="13" />
          <span>要冲掉哪条核销</span>
          <span class="ap-form-group__hint">
            <ChBadge tone="amber" icon="alert">冲销不可撤</ChBadge>
          </span>
        </div>
        <div class="af-cell__body">
          <div class="rar-form__row">
            <span class="rar-form__label"><ChIcon name="layers" :size="14" />核销记录</span>
            <span class="rar-form__value">{{ row?.id != null ? `#${row.id}` : '—' }}</span>
          </div>
          <div v-if="row?.receiptId != null" class="rar-form__row">
            <span class="rar-form__label"><ChIcon name="wallet" :size="14" />关联到账</span>
            <span class="rar-form__value">#{{ row.receiptId }}</span>
          </div>
        </div>
      </section>

      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="alert-circle" :size="13" />
          <span>为什么冲销</span>
          <span class="ap-form-group__hint">写清原因，财务与审计都看这里</span>
        </div>
        <el-form-item prop="reason" class="rar-form__item--block">
          <el-input
            v-model="formData.reason"
            type="textarea"
            :rows="3"
            maxlength="1000"
            show-word-limit
            placeholder="例如：这笔钱核错了期次，改核到第 2 期"
          />
        </el-form-item>
        <div class="af-foot-note">
          冲销后这一期回到未收，到账本身不动；需要重核就在核销记录里重新核一次。
        </div>
      </section>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="loading" @click="submitForm">确认冲销</el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { ReceiptAllocationApi, ReceiptAllocation } from '@/api/channel/receiptallocation'
import type { FormRules } from 'element-plus'
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'

defineOptions({ name: 'ChannelReceiptAllocationReverseDialog' })
const message = useMessage()
const dialogVisible = ref(false)
const loading = ref(false)
const row = ref<ReceiptAllocation>()
const formRef = ref()
const formData = reactive({ reason: '' })
const formRules: FormRules = {
  reason: [{ required: true, message: '请填写冲销原因', trigger: 'blur' }]
}
const open = (data: ReceiptAllocation) => {
  dialogVisible.value = true
  row.value = data
  formData.reason = ''
  formRef.value?.clearValidate()
}
const emit = defineEmits<{ success: [] }>()
const submitForm = async () => {
  await formRef.value.validate()
  if (!row.value?.id) return
  loading.value = true
  try {
    await ReceiptAllocationApi.reverseReceiptAllocation({
      id: row.value.id,
      reason: formData.reason.trim()
    })
    message.success('已冲销')
    dialogVisible.value = false
    emit('success')
  } finally {
    loading.value = false
  }
}
defineExpose({ open })
</script>

<style lang="scss" scoped>
.rar-form__row {
  display: flex;
  gap: 12px;
  align-items: center;
  min-height: 44px;
  border-top: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));

  &:first-child {
    border-top: 0;
  }
}

.rar-form__label {
  display: flex;
  flex: none;
  gap: 7px;
  align-items: center;
  width: 86px;
  font-size: 12.5px;
  color: var(--ap-ink-2, var(--el-text-color-regular));
}

.rar-form__value {
  flex: 1;
  min-width: 0;
  font-size: 13px;
  color: var(--ap-ink-1, var(--el-text-color-primary));
  font-variant-numeric: tabular-nums;
}

.rar-form__item--block {
  margin-bottom: 8px;
}

/* 老版：字段轴收起 */
html[data-ui-edition='classic'] .rar-form__row {
  min-height: 0;
  border-top: 0;
}

html[data-ui-edition='classic'] .rar-form__label {
  width: auto;
  margin-right: 8px;
}
</style>
