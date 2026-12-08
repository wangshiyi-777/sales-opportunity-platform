<template>
  <Drawer :title="dialogTitle" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="formLoading"
      class="pcf-form"
    >
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="user" :size="13" />
          <span>谁的人</span>
          <span class="ap-form-group__hint">
            <ChBadge v-if="formData.isPrimary" tone="emerald" icon="dot">主要联系人</ChBadge>
            <ChBadge v-else tone="neutral" icon="dot">一般联系人</ChBadge>
          </span>
        </div>
        <div class="af-cell__body">
          <div class="pcf-form__row">
            <span class="pcf-form__label"><ChIcon name="building" :size="14" />所属主体</span>
            <div class="pcf-form__value">
              <el-form-item prop="partyId" class="pcf-form__item">
                <PartySelect v-model="formData.partyId" />
              </el-form-item>
            </div>
          </div>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="user" :size="13" />联系人姓名</div>
            <el-form-item prop="name">
              <el-input v-model="formData.name" placeholder="请输入联系人姓名" />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="layers" :size="13" />职务</div>
            <el-form-item prop="position">
              <el-input v-model="formData.position" placeholder="如：网络部 主任" />
            </el-form-item>
          </div>
        </div>
        <div class="ap-form-grid-2">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="phone" :size="13" />电话</div>
            <el-form-item prop="phone">
              <el-input v-model="formData.phone" placeholder="请输入电话" />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="inbox" :size="13" />邮箱</div>
            <el-form-item prop="email">
              <el-input v-model="formData.email" placeholder="请输入邮箱" />
            </el-form-item>
          </div>
        </div>
        <div class="af-cell__body">
          <div class="pcf-form__row">
            <span class="pcf-form__label"><ChIcon name="check" :size="14" />主要联系人</span>
            <div class="pcf-form__value">
              <el-form-item prop="isPrimary" class="pcf-form__item">
                <el-switch v-model="formData.isPrimary" />
                <span class="pcf-form__hint">催款与开票默认找这一位</span>
              </el-form-item>
            </div>
          </div>
        </div>
      </section>

      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="file-text" :size="13" />
          <span>备注</span>
        </div>
        <el-form-item prop="remark" class="pcf-form__item--block">
          <el-input
            v-model="formData.remark"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            placeholder="例如：只认电话，微信不常用"
          />
        </el-form-item>
      </section>
    </el-form>
    <template #footer>
      <el-button @click="submitForm" type="primary" :disabled="formLoading">
        {{ formType === 'create' ? '新增联系人' : '保存修改' }}
      </el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Drawer>
</template>
<script setup lang="ts">
import { PartyContactApi, PartyContact } from '@/api/channel/partycontact'
import PartySelect from '../components/PartySelect.vue'
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'

/** 主体联系人 表单 */
defineOptions({ name: 'PartyContactForm' })

const { t } = useI18n()
const message = useMessage()

const dialogVisible = ref(false)
const dialogTitle = ref('')
const formLoading = ref(false)
const formType = ref('')
const formData = ref<PartyContact>({
  id: undefined,
  partyId: undefined,
  name: undefined,
  position: undefined,
  phone: undefined,
  email: undefined,
  isPrimary: false,
  remark: undefined
})
const formRules = reactive({
  partyId: [{ required: true, message: '所属主体编号不能为空', trigger: 'blur' }],
  name: [{ required: true, message: '联系人姓名不能为空', trigger: 'blur' }],
  isPrimary: [{ required: true, message: '是否主要联系人不能为空', trigger: 'change' }]
})
const formRef = ref()

/** 打开弹窗 */
const open = async (type: string, id?: number, partyId?: number) => {
  dialogVisible.value = true
  dialogTitle.value = type === 'create' ? '新建联系人' : '编辑联系人'
  formType.value = type
  resetForm()
  if (id) {
    formLoading.value = true
    try {
      formData.value = await PartyContactApi.getPartyContact(id)
    } finally {
      formLoading.value = false
    }
  } else if (partyId) {
    // 从主体详情里新增：预设所属主体
    formData.value.partyId = partyId
  }
}
defineExpose({ open })

const emit = defineEmits(['success'])
const submitForm = async () => {
  await formRef.value.validate()
  formLoading.value = true
  try {
    const data = formData.value as unknown as PartyContact
    if (formType.value === 'create') {
      await PartyContactApi.createPartyContact(data)
      message.success(t('common.createSuccess'))
    } else {
      await PartyContactApi.updatePartyContact(data)
      message.success(t('common.updateSuccess'))
    }
    dialogVisible.value = false
    emit('success')
  } finally {
    formLoading.value = false
  }
}

const resetForm = () => {
  formData.value = {
    id: undefined,
    partyId: undefined,
    name: undefined,
    position: undefined,
    phone: undefined,
    email: undefined,
    isPrimary: false,
    remark: undefined
  }
  formRef.value?.resetFields()
}
</script>

<style lang="scss" scoped>
.pcf-form__row {
  display: flex;
  gap: 12px;
  align-items: center;
  min-height: 46px;
  border-top: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));

  &:first-child {
    border-top: 0;
  }
}

.pcf-form__label {
  display: flex;
  flex: none;
  gap: 7px;
  align-items: center;
  width: 88px;
  font-size: 12.5px;
  color: var(--ap-ink-2, var(--el-text-color-regular));
}

.pcf-form__value {
  flex: 1;
  min-width: 0;
}

.pcf-form__item {
  margin-bottom: 6px;
}

.pcf-form__item--block {
  margin-bottom: 8px;
}

.pcf-form__hint {
  margin-left: 10px;
  font-size: 11.5px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
}

/* 老版：字段轴收起 */
html[data-ui-edition='classic'] .pcf-form__row {
  display: block;
  min-height: 0;
  border-top: 0;
}

html[data-ui-edition='classic'] .pcf-form__label {
  display: none;
}
</style>
