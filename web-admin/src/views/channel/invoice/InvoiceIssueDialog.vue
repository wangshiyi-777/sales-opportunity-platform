<template>
  <Drawer title="登记已开票" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="loading"
      class="iid-form"
    >
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="file-text" :size="13" />
          <span>这张票</span>
          <span class="ap-form-group__hint">
            <ChBadge tone="cobalt" icon="coin">{{ formatWan(invoice?.amount) }}</ChBadge>
          </span>
        </div>
        <div class="af-cell__body">
          <div class="iid-form__row">
            <span class="iid-form__label"><ChIcon name="coin" :size="14" />开票金额</span>
            <span class="iid-form__value iid-form__value--num">{{ formatAmount(invoice?.amount) }}</span>
          </div>
          <div v-if="invoice?.invoiceType" class="iid-form__row">
            <span class="iid-form__label"><ChIcon name="sliders" :size="14" />发票类型</span>
            <span class="iid-form__value">{{ invoiceLabel }}</span>
          </div>
        </div>
      </section>

      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="check" :size="13" />
          <span>票面登记</span>
          <span class="ap-form-group__hint">登记后金额与内容不可改</span>
        </div>
        <div class="ap-form-grid-2 af-grid">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="file-text" :size="13" />发票号码</div>
            <el-form-item prop="invoiceNo">
              <el-input v-model="formData.invoiceNo" placeholder="请填发票号码" maxlength="64" />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="calendar" :size="13" />开票日期</div>
            <el-form-item prop="issuedDate">
              <el-date-picker
                v-model="formData.issuedDate"
                type="date"
                value-format="YYYY-MM-DD"
                :disabled-date="(date: Date) => date.getTime() > Date.now()"
                class="!w-full"
              />
            </el-form-item>
          </div>
        </div>
        <div class="iid-form__files">
          <div class="af-cell__head"><ChIcon name="inbox" :size="13" />发票附件</div>
          <ChannelUploadFile v-model="formData.attachmentFileIds" :limit="5" />
        </div>
        <div class="af-foot-note">
          <ChIcon name="alert-circle" :size="12" />
          登记后发票金额与内容不可修改；如有错误请作废 / 红冲后重开。
        </div>
      </section>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="loading" @click="submit">确认已开票</el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { InvoiceApi, Invoice } from '@/api/channel/invoice'
import { DICT_TYPE, getStrDictOptions } from '@/utils/dict'
import ChannelUploadFile from '../components/ChannelUploadFile.vue'
import { formatAmount, formatWan } from '../components/useChannelFormat'
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'

defineOptions({ name: 'ChannelInvoiceIssueDialog' })

const message = useMessage()
const dialogVisible = ref(false)
const loading = ref(false)
const formRef = ref()
const invoice = ref<Invoice>()
const formData = reactive({ invoiceNo: '', issuedDate: '', attachmentFileIds: '' })
/** 票种中文：把字典值翻成人话，避免裸露 special / normal */
const invoiceLabel = computed(
  () =>
    getStrDictOptions(DICT_TYPE.CHANNEL_INVOICE_TYPE).find(
      (item) => item.value === invoice.value?.invoiceType
    )?.label ?? '—'
)
const formRules = {
  invoiceNo: [{ required: true, message: '请输入发票号码', trigger: 'blur' }],
  issuedDate: [{ required: true, message: '请选择开票日期', trigger: 'change' }]
}

const open = (row: Invoice) => {
  invoice.value = row
  formData.invoiceNo = ''
  formData.issuedDate = new Date().toISOString().slice(0, 10)
  formData.attachmentFileIds = row.attachmentFileIds ?? ''
  dialogVisible.value = true
  nextTick(() => formRef.value?.clearValidate())
}

const emit = defineEmits<{ success: [] }>()
const submit = async () => {
  await formRef.value.validate()
  if (!invoice.value?.id || invoice.value.lockVersion === undefined) return
  loading.value = true
  try {
    await InvoiceApi.issue({
      id: invoice.value.id,
      lockVersion: invoice.value.lockVersion,
      invoiceNo: formData.invoiceNo.trim(),
      issuedDate: formData.issuedDate,
      attachmentFileIds: formData.attachmentFileIds || undefined
    })
    message.success('已登记开票')
    dialogVisible.value = false
    emit('success')
  } finally {
    loading.value = false
  }
}
defineExpose({ open })
</script>

<style lang="scss" scoped>
.iid-form__row {
  display: flex;
  gap: 12px;
  align-items: center;
  min-height: 44px;
  border-top: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));

  &:first-child {
    border-top: 0;
  }
}

.iid-form__label {
  display: flex;
  flex: none;
  gap: 7px;
  align-items: center;
  width: 86px;
  font-size: 12.5px;
  color: var(--ap-ink-2, var(--el-text-color-regular));
}

.iid-form__value {
  flex: 1;
  min-width: 0;
  font-size: 13px;
  color: var(--ap-ink-1, var(--el-text-color-primary));

  &--num {
    text-align: right;
    font-variant-numeric: tabular-nums;
  }
}

.iid-form__files {
  padding: 2px 0 10px;
}

/* 老版：字段轴收起，回到普通上下堆叠 */
html[data-ui-edition='classic'] .iid-form__row {
  min-height: 0;
  padding: 4px 0;
  border-top: 0;
}

html[data-ui-edition='classic'] .iid-form__label {
  width: auto;
  margin-right: 8px;
}
</style>
