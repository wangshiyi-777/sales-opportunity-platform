<template>
  <Dialog :title="dialogTitle" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="formLoading"
    >
      <el-form-item label="所属商机" prop="opportunityId">
        <el-select
          v-model="formData.opportunityId"
          :disabled="formType === 'update' || fixedOpportunity"
          filterable
          remote
          :remote-method="searchOpportunities"
          :loading="opportunityLoading"
          placeholder="搜索商机名称"
          class="!w-full"
          @change="loadContacts"
        >
          <el-option
            v-for="opportunity in opportunities"
            :key="opportunity.id"
            :label="`${opportunity.name}（${opportunity.code}）`"
            :value="opportunity.id!"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="跟进时间" prop="occurredTime"
        ><el-date-picker v-model="formData.occurredTime" value-format="x" type="datetime"
      /></el-form-item>
      <el-form-item label="跟进方式" prop="method">
        <el-select v-model="formData.method" class="!w-full"
          ><el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_FOLLOW_UP_METHOD)"
            :key="dict.value"
            :label="dict.label"
            :value="dict.value"
        /></el-select>
      </el-form-item>
      <el-form-item label="沟通联系人" prop="contactId">
        <el-select
          v-model="formData.contactId"
          filterable
          clearable
          :loading="contactLoading"
          placeholder="选择该商机参与方的联系人"
          class="!w-full"
        >
          <el-option
            v-for="contact in contacts"
            :key="contact.id"
            :label="contact.name"
            :value="contact.id!"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="沟通内容" prop="content"
        ><el-input v-model="formData.content" type="textarea" :rows="4"
      /></el-form-item>
      <el-form-item label="下一步动作" prop="nextAction"
        ><el-input v-model="formData.nextAction"
      /></el-form-item>
      <el-form-item label="下次跟进时间" prop="nextFollowUpTime"
        ><el-date-picker v-model="formData.nextFollowUpTime" value-format="x" type="datetime"
      /></el-form-item>
      <el-form-item label="跟进附件" prop="attachmentFileIds">
        <ChannelUploadFile v-model="formData.attachmentFileIds" :limit="10" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="formLoading" @click="submitForm">
        {{ formType === 'update' ? '保存修改' : '记录跟进' }}
      </el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { FollowUpApi, FollowUpSaveRequest } from '@/api/channel/followup'
import { OpportunityApi, Opportunity } from '@/api/channel/opportunity'
import { OpportunityPartyApi, OpportunityParty } from '@/api/channel/opportunityparty'
import { PartyContactApi, PartyContact } from '@/api/channel/partycontact'
import ChannelUploadFile from '../components/ChannelUploadFile.vue'
import dayjs from 'dayjs'

defineOptions({ name: 'ChannelFollowUpForm' })
const { t } = useI18n()
const message = useMessage()
const dialogVisible = ref(false)
const dialogTitle = ref('')
const formLoading = ref(false)
const formType = ref<'create' | 'update'>('create')
const formRef = ref()
const fixedOpportunity = ref(false)
const opportunities = ref<Opportunity[]>([])
const opportunityLoading = ref(false)
const contacts = ref<PartyContact[]>([])
const contactLoading = ref(false)
let contactRequest = 0
const formData = ref<FollowUpSaveRequest>({ method: 'phone', occurredTime: undefined })
const formRules = {
  opportunityId: [{ required: true, message: '商机编号不能为空', trigger: 'blur' }],
  occurredTime: [{ required: true, message: '跟进时间不能为空', trigger: 'change' }],
  method: [{ required: true, message: '跟进方式不能为空', trigger: 'change' }],
  content: [{ required: true, message: '沟通内容不能为空', trigger: 'blur' }]
}
const searchOpportunities = async (name: string) => {
  opportunityLoading.value = true
  try {
    opportunities.value = (
      await OpportunityApi.getOpportunityPage({ pageNo: 1, pageSize: 30, name })
    ).list
  } finally {
    opportunityLoading.value = false
  }
}
const loadContacts = async () => {
  const requestNumber = ++contactRequest
  contacts.value = []
  formData.value.contactId = undefined
  if (!formData.value.opportunityId) return
  contactLoading.value = true
  try {
    const relationPage = await OpportunityPartyApi.getOpportunityPartyPage({
      pageNo: 1,
      pageSize: 100,
      opportunityId: formData.value.opportunityId
    })
    const partyIds = [
      ...new Set(
        (relationPage.list as OpportunityParty[])
          .map((relation) => relation.partyId)
          .filter(Boolean)
      )
    ]
    const pages = await Promise.all(
      partyIds.map((partyId) =>
        PartyContactApi.getPartyContactPage({ pageNo: 1, pageSize: 100, partyId })
      )
    )
    if (requestNumber === contactRequest) contacts.value = pages.flatMap((page) => page.list)
  } finally {
    if (requestNumber === contactRequest) contactLoading.value = false
  }
}
const resetForm = () => {
  formData.value = { method: 'phone', occurredTime: dayjs().valueOf() }
  opportunities.value = []
  contacts.value = []
  fixedOpportunity.value = false
  formRef.value?.resetFields()
}
const open = async (type: 'create' | 'update', id?: number, opportunityId?: number) => {
  dialogVisible.value = true
  dialogTitle.value = t(`action.${type}`)
  formType.value = type
  resetForm()
  formLoading.value = true
  try {
    if (type === 'update' && id) formData.value = await FollowUpApi.getFollowUp(id)
    else if (opportunityId) {
      formData.value.opportunityId = opportunityId
      fixedOpportunity.value = true
    }
    if (formData.value.opportunityId) {
      opportunities.value = [await OpportunityApi.getOpportunity(formData.value.opportunityId)]
      const contactId = formData.value.contactId
      await loadContacts()
      formData.value.contactId = contactId
    }
  } finally {
    formLoading.value = false
  }
}
const emit = defineEmits<{ success: [] }>()
const submitForm = async () => {
  await formRef.value.validate()
  formLoading.value = true
  try {
    const data: FollowUpSaveRequest = {
      id: formData.value.id,
      opportunityId: formData.value.opportunityId,
      occurredTime: formData.value.occurredTime,
      method: formData.value.method,
      contactId: formData.value.contactId,
      content: formData.value.content,
      nextAction: formData.value.nextAction,
      nextFollowUpTime: formData.value.nextFollowUpTime,
      taskId: formData.value.taskId,
      attachmentFileIds: formData.value.attachmentFileIds
    }
    if (formType.value === 'create') {
      await FollowUpApi.createFollowUp(data)
      message.success(t('common.createSuccess'))
    } else {
      await FollowUpApi.updateFollowUp(data)
      message.success(t('common.updateSuccess'))
    }
    dialogVisible.value = false
    emit('success')
  } finally {
    formLoading.value = false
  }
}
defineExpose({ open })
</script>
