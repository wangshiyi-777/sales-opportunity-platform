<template>
  <Drawer title="关联商机参与方" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="loading"
    >
      <el-form-item label="商机">{{ opportunity?.name }}</el-form-item>
      <el-form-item label="参与主体" prop="partyId">
        <PartySelect v-model="formData.partyId" @update:model-value="loadContacts" />
      </el-form-item>
      <el-form-item label="角色" prop="role">
        <el-select v-model="formData.role" placeholder="请选择角色" class="!w-full">
          <el-option
            v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_OPPORTUNITY_PARTY_ROLE)"
            :key="dict.value"
            :label="dict.label"
            :value="dict.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="联系人" prop="contactId">
        <el-select
          v-model="formData.contactId"
          filterable
          clearable
          :loading="contactLoading"
          placeholder="选择该主体的联系人"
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
      <el-form-item label="合作说明" prop="remark">
        <el-input v-model="formData.remark" type="textarea" :rows="3" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="loading" @click="submitForm">关联参与方</el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { OpportunityApi, Opportunity } from '@/api/channel/opportunity'
import { PartyContactApi, PartyContact } from '@/api/channel/partycontact'
import PartySelect from '../components/PartySelect.vue'
import type { FormRules } from 'element-plus'

defineOptions({ name: 'ChannelOpportunityPartyLinkDialog' })
const message = useMessage()
const dialogVisible = ref(false)
const loading = ref(false)
const opportunity = ref<Opportunity>()
const formRef = ref()
const contacts = ref<PartyContact[]>([])
const contactLoading = ref(false)
const formData = reactive<{
  partyId?: number
  role: string
  contactId?: number
  remark: string
}>({ partyId: undefined, role: '', contactId: undefined, remark: '' })
const formRules: FormRules = {
  partyId: [{ required: true, message: '请选择参与主体', trigger: 'change' }],
  role: [{ required: true, message: '请选择角色', trigger: 'change' }]
}
const loadContacts = async (partyId?: number) => {
  contacts.value = []
  formData.contactId = undefined
  if (!partyId) return
  contactLoading.value = true
  try {
    contacts.value = (
      await PartyContactApi.getPartyContactPage({ pageNo: 1, pageSize: 100, partyId })
    ).list
  } finally {
    contactLoading.value = false
  }
}
const open = async (row: Opportunity) => {
  dialogVisible.value = true
  loading.value = true
  formData.partyId = undefined
  formData.role = ''
  formData.contactId = undefined
  formData.remark = ''
  contacts.value = []
  formRef.value?.clearValidate()
  try {
    opportunity.value = row.id ? await OpportunityApi.getOpportunity(row.id) : row
  } finally {
    loading.value = false
  }
}
const emit = defineEmits<{ success: [] }>()
const submitForm = async () => {
  await formRef.value.validate()
  if (!opportunity.value?.id || opportunity.value.lockVersion === undefined || !formData.partyId)
    return
  loading.value = true
  try {
    await OpportunityApi.linkOpportunityParty({
      opportunityId: opportunity.value.id,
      lockVersion: opportunity.value.lockVersion,
      partyId: formData.partyId,
      role: formData.role,
      contactId: formData.contactId,
      remark: formData.remark.trim() || undefined
    })
    message.success('已关联参与方')
    dialogVisible.value = false
    emit('success')
  } finally {
    loading.value = false
  }
}
defineExpose({ open })
</script>
