<template>
  <Drawer :title="dialogTitle" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="formLoading"
      class="raf-form"
    >
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="file-text" :size="13" />
          <span>调整哪一份合同</span>
        </div>
        <div class="ap-form-grid-2 af-grid">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="file-text" :size="13" />本方合同</div>
            <el-form-item prop="contractId">
              <ContractSelect
                v-model="formData.contractId"
                kind="own"
                :disabled="formType === 'update'"
                placeholder="搜索已签署/已终止的本方合同"
              />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="layers" :size="13" />调整单编码</div>
            <el-form-item prop="code">
              <el-input v-model="formData.code" placeholder="请输入调整单编码" />
            </el-form-item>
          </div>
        </div>
      </section>

      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="coin" :size="13" />
          <span>增减多少</span>
          <span class="ap-form-group__hint">允许负数，减额就写负号</span>
        </div>
        <el-form-item prop="amountDelta" class="raf-form__item--block">
          <el-input v-model="formData.amountDelta" placeholder="允许负数，最多两位小数">
            <template #append>元</template>
          </el-input>
          <div v-if="amountWan" class="raf-form__hint">
            = {{ amountWan }}
            <ChBadge :tone="deltaTone" icon="dot">{{ deltaTone === 'ruby' ? '减额' : '增额' }}</ChBadge>
          </div>
        </el-form-item>
      </section>

      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="file-text" :size="13" />
          <span>为什么调整</span>
          <span class="ap-form-group__hint">写清依据，审批与对账都看这段</span>
        </div>
        <el-form-item prop="reason" class="raf-form__item--block">
          <el-input
            v-model="formData.reason"
            type="textarea"
            :rows="3"
            maxlength="1000"
            show-word-limit
            placeholder="例如：客户追加两个模块，按补充协议增加 8.6 万元"
          />
        </el-form-item>
        <div class="raf-form__files">
          <div class="af-cell__head"><ChIcon name="inbox" :size="13" />调整依据附件</div>
          <ChannelUploadFile v-model="formData.attachmentFileIds" :limit="10" />
        </div>
      </section>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="formLoading" @click="submitForm">
        {{ formType === 'update' ? '保存修改' : '新增调整草稿' }}
      </el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { ContractAdjustmentApi, ContractAdjustment } from '@/api/channel/contractadjustment'
import ContractSelect from '../components/ContractSelect.vue'

import ChannelUploadFile from '../components/ChannelUploadFile.vue'
import { formatWan } from '../components/useChannelFormat'
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'
defineOptions({ name: 'ChannelContractAdjustmentForm' })
const message = useMessage()
const dialogVisible = ref(false)
const dialogTitle = ref('')
const formLoading = ref(false)
const formType = ref<'create' | 'update'>('create')
const formRef = ref()
const moneyRule = {
  pattern: /^-?\d{1,16}(\.\d{1,2})?$/,
  message: '请输入金额，最多两位小数',
  trigger: 'blur'
}
const formData = ref<ContractAdjustment>({ status: 'draft' })
/** 合同增减额实时换算成「万」；口径与全站一致走 formatWan */
const amountWan = computed(() => {
  const raw = formData.value.amountDelta
  const num = Number(raw)
  if (!raw || Number.isNaN(num)) return ''
  return formatWan(num)
})
/** 头部微标按正负给色：减额 ruby，增额 emerald */
const deltaTone = computed<'ruby' | 'emerald'>(() =>
  Number(formData.value.amountDelta) < 0 ? 'ruby' : 'emerald'
)
const formRules = {
  contractId: [{ required: true, message: '本方合同不能为空', trigger: 'change' }],
  code: [{ required: true, message: '调整单编码不能为空', trigger: 'blur' }],
  amountDelta: [{ required: true, message: '合同增减额不能为空', trigger: 'blur' }, moneyRule],
  reason: [{ required: true, message: '调整原因不能为空', trigger: 'blur' }]
}
const resetForm = () => {
  formData.value = { status: 'draft' }
  formRef.value?.resetFields()
}
const open = async (type: 'create' | 'update', id?: number) => {
  dialogVisible.value = true
  dialogTitle.value = type === 'create' ? '新增调整草稿' : '编辑调整草稿'
  formType.value = type
  resetForm()
  if (type === 'update' && id) {
    formLoading.value = true
    try {
      formData.value = await ContractAdjustmentApi.getContractAdjustment(id)
    } finally {
      formLoading.value = false
    }
  }
}
const emit = defineEmits<{ success: [] }>()
const submitForm = async () => {
  await formRef.value.validate()
  formLoading.value = true
  try {
    await ContractAdjustmentApi.saveContractAdjustmentDraft({
      ...formData.value,
      status: 'draft'
    })
    message.success('保存成功')
    dialogVisible.value = false
    emit('success')
  } finally {
    formLoading.value = false
  }
}
defineExpose({ open })
</script>

<style lang="scss" scoped>
.raf-form__item--block {
  margin-bottom: 8px;
}

.raf-form__hint {
  display: flex;
  gap: 8px;
  align-items: center;
  margin-top: 3px;
  font-size: 11.5px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
  font-variant-numeric: tabular-nums;
}

.raf-form__files {
  padding: 2px 0 12px;
}
</style>
