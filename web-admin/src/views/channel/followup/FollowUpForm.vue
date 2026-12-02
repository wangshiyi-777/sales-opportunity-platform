<template>
  <Drawer :title="dialogTitle" v-model="dialogVisible" width="560">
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
          @change="onOpportunityChange"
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
      <el-button v-if="formData.opportunityId && formData.content?.trim()" v-hasPermi="['channel:assistant:query']"
        link type="primary" :loading="extracting" @click="extractNextActions">AI 提炼下一步</el-button>
      <div v-if="suggestedActions.length" class="mb-12px">
        <el-button v-for="action in suggestedActions" :key="action" size="small" @click="applyNextAction(action)">{{ action }}</el-button>
      </div>
      <el-row :gutter="12">
        <el-col :span="12">
          <el-form-item label="下一步动作" prop="nextAction">
            <el-input v-model="formData.nextAction" placeholder="如：等对方回价" />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="下次跟进时间" prop="nextFollowUpTime">
            <el-date-picker
              v-model="formData.nextFollowUpTime"
              value-format="x"
              type="datetime"
              class="!w-full"
            />
            <div class="flex gap-8px">
              <el-button v-for="option in quickDates" :key="option.days" link type="primary" @click="setFollowDate(option.days)">
                {{ option.label }}
              </el-button>
            </div>
          </el-form-item>
        </el-col>
      </el-row>
      <el-form-item label="跟进附件" prop="attachmentFileIds">
        <ChannelUploadFile v-model="formData.attachmentFileIds" :limit="10" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="formLoading" @click="submitForm">保存</el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { AssistantApi } from '@/api/channel/assistant'
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import { FollowUpApi, FollowUpSaveRequest } from '@/api/channel/followup'
import { OpportunityApi, Opportunity } from '@/api/channel/opportunity'
import { OpportunityPartyApi, OpportunityParty } from '@/api/channel/opportunityparty'
import { PartyContactApi, PartyContact } from '@/api/channel/partycontact'
import ChannelUploadFile from '../components/ChannelUploadFile.vue'
import { useChannelNames } from '../components/useChannelNames'
import dayjs from 'dayjs'

defineOptions({ name: 'ChannelFollowUpForm' })
const { t } = useI18n()
const message = useMessage()
const { opportunityName } = useChannelNames()
const dialogVisible = ref(false)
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
/** 标题写「动作 · 对象」，对象取所属商机名 */
const dialogTitle = computed(() => {
  const action = formType.value === 'create' ? '记跟进' : '编辑跟进'
  const name = formData.value.opportunityId ? opportunityName(formData.value.opportunityId) : ''
  return name ? `${action} · ${name}` : action
})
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
/** 新增时「跟进方式」默认上次用过的（按 occurredTime 倒序取最近一条） */
const applyLastMethod = async (opportunityId: number) => {
  try {
    const page = await FollowUpApi.getFollowUpPage({ pageNo: 1, pageSize: 1, opportunityId })
    const last = page?.list?.[0]
    if (last?.method) formData.value.method = last.method
  } catch {
    // 取不到就保留默认
  }
}
/** 手动切换商机：刷新联系人与「跟进方式」默认值 */
const onOpportunityChange = async () => {
  await loadContacts()
  if (formType.value === 'create' && formData.value.opportunityId) {
    await applyLastMethod(formData.value.opportunityId)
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
    if (type === 'create' && formData.value.opportunityId) {
      await applyLastMethod(formData.value.opportunityId)
    }
  } finally {
    formLoading.value = false
  }
}
const emit = defineEmits<{ success: [] }>()
const extracting = ref(false)
const suggestedActions = ref<string[]>([])
const extractNextActions = async () => {
  const id = formData.value.opportunityId
  const text = formData.value.content?.trim()
  if (!id || !text) return
  extracting.value = true
  try {
    const result = await AssistantApi.meetingMinutes({ opportunityId: id, text })
    suggestedActions.value = [...new Set(result.nextActions)]
    if (!suggestedActions.value.length) message.info('未提炼到明确的下一步动作')
  } finally {
    extracting.value = false
  }
}
const applyNextAction = (action: string) => {
  formData.value.nextAction = action
  suggestedActions.value = []
}

const quickDates = computed(() => {
  const options = [
    { days: 0, label: '今天' },
    { days: 1, label: '明天' },
    { days: 3, label: '+3天' }
  ]
  // 下周一：今天 + (8 - 星期) % 7（周日是 0，周一为 1 → 周一回到 1，其余按差值）
  const now = new Date()
  const day = now.getDay()
  const daysToMonday = day === 0 ? 1 : 8 - day
  options.push({ days: daysToMonday, label: '下周一' })
  return options
})
const setFollowDate = (days: number) => {
  const date = new Date()
  date.setDate(date.getDate() + days)
  formData.value.nextFollowUpTime = date.getTime()
}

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
