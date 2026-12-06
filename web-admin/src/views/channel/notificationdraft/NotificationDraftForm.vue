<template>
  <Drawer :title="dialogTitle" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="formLoading"
    >
      <el-divider content-position="left">基本信息</el-divider>
      <el-form-item label="所属商机" prop="opportunityId">
        <OpportunitySelect
          v-model="formData.opportunityId"
          :disabled="formType === 'update'"
          placeholder="搜索并选择商机"
        />
      </el-form-item>
      <el-form-item label="发送渠道" prop="channel">
        <el-select v-model="formData.channel" placeholder="请选择发送渠道" class="!w-full">
          <el-option
            v-for="item in CHANNELS"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </el-select>
      </el-form-item>
      <el-divider content-position="left">收件人与正文</el-divider>
      <el-form-item label="收件联系人" prop="recipientContactId">
        <PartyContactSelect v-model="formData.recipientContactId" />
      </el-form-item>
      <el-form-item label="收件地址/账号" prop="recipientSnapshot">
        <el-input v-model="formData.recipientSnapshot" placeholder="如邮箱、手机号或账号" />
      </el-form-item>
      <el-form-item label="消息正文" prop="content">
        <el-input
          v-model="formData.content"
          type="textarea"
          :rows="5"
          placeholder="请输入待发送正文"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="formLoading" @click="submitForm">
        {{ formType === 'create' ? '新增通知草稿' : '保存修改' }}
      </el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { NotificationDraftApi, NotificationDraft } from '@/api/channel/notificationdraft'
import { generateUUID } from '@/utils'
import OpportunitySelect from '../components/OpportunitySelect.vue'
import PartyContactSelect from '../components/PartyContactSelect.vue'

defineOptions({ name: 'ChannelNotificationDraftForm' })

const { t } = useI18n()
const message = useMessage()

const CHANNELS = [
  { value: 'email', label: '邮件' },
  { value: 'sms', label: '短信' },
  { value: 'wechat', label: '微信' },
  { value: 'wecom', label: '企业微信' },
  { value: 'dingtalk', label: '钉钉' }
]

const dialogVisible = ref(false)
const dialogTitle = ref('')
const formLoading = ref(false)
const formType = ref('')
/** 本次打开的幂等键（打开时生成，提交时复用） */
const draftKey = ref('')
const formData = ref<NotificationDraft & { lockVersion?: number }>({
  id: undefined,
  lockVersion: undefined,
  opportunityId: undefined,
  channel: 'email',
  recipientContactId: undefined,
  recipientSnapshot: undefined,
  content: undefined
})
const formRules = reactive({
  opportunityId: [{ required: true, message: '所属商机不能为空', trigger: 'change' }],
  channel: [{ required: true, message: '发送渠道不能为空', trigger: 'change' }],
  recipientContactId: [{ required: true, message: '收件联系人不能为空', trigger: 'change' }],
  recipientSnapshot: [{ required: true, message: '收件地址/账号不能为空', trigger: 'blur' }],
  content: [{ required: true, message: '消息正文不能为空', trigger: 'blur' }]
})
const formRef = ref()

const open = async (type: string, id?: number) => {
  dialogVisible.value = true
  dialogTitle.value = t('action.' + type)
  formType.value = type
  resetForm()
  // 每次新开草稿 = 新的一条；提交时复用，连点或超时重试不会生成两份外发消息
  draftKey.value = `draft-${generateUUID()}`
  if (id) {
    formLoading.value = true
    try {
      formData.value = await NotificationDraftApi.getNotificationDraft(id)
    } finally {
      formLoading.value = false
    }
  }
}
defineExpose({ open })

const emit = defineEmits(['success'])
const submitForm = async () => {
  await formRef.value.validate()
  formLoading.value = true
  try {
    if (formType.value === 'create') {
      await NotificationDraftApi.createNotificationDraft({
        opportunityId: formData.value.opportunityId,
        channel: formData.value.channel,
        recipientContactId: formData.value.recipientContactId,
        recipientSnapshot: formData.value.recipientSnapshot,
        content: formData.value.content,
        requestKey: draftKey.value
      })
      message.success(t('common.createSuccess'))
    } else {
      await NotificationDraftApi.updateNotificationDraft({
        id: formData.value.id,
        lockVersion: formData.value.lockVersion,
        recipientContactId: formData.value.recipientContactId,
        recipientSnapshot: formData.value.recipientSnapshot,
        content: formData.value.content
      })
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
    lockVersion: undefined,
    opportunityId: undefined,
    channel: 'email',
    recipientContactId: undefined,
    recipientSnapshot: undefined,
    content: undefined
  }
  formRef.value?.resetFields()
}
</script>
