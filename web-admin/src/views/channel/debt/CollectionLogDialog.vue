<template>
  <Drawer v-model="visible" title="登记催款" width="520px">
    <el-form :model="form" label-position="top">
      <el-form-item label="渠道主体">
        <ChannelPartySelect v-model="form.channelPartyId" placeholder="如太仓电信，可不选" />
      </el-form-item>
      <el-form-item label="项目">
        <ChannelOpportunitySelect v-model="form.opportunityId" placeholder="关联项目，可不选" />
      </el-form-item>
      <el-form-item label="对接人">
        <el-select
          v-model="form.contactId"
          filterable
          clearable
          :loading="contactLoading"
          placeholder="可不选"
          class="!w-full"
        >
          <el-option
            v-for="item in contacts"
            :key="item.id!"
            :label="`${item.name}${item.phone ? ' · ' + item.phone : ''}`"
            :value="item.id!"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="日期" required>
        <el-date-picker
          v-model="form.logDate"
          type="date"
          value-format="YYYY-MM-DD"
          class="!w-full"
        />
      </el-form-item>
      <el-form-item label="方式" required>
        <el-radio-group v-model="form.way">
          <el-radio v-for="item in COLLECTION_LOG_WAYS" :key="item.value" :value="item.value">
            {{ item.label }}
          </el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="结果" required>
        <el-radio-group v-model="form.result">
          <el-radio v-for="item in COLLECTION_LOG_RESULTS" :key="item.value" :value="item.value">
            {{ item.label }}
          </el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="沟通内容">
        <el-input
          v-model="form.content"
          type="textarea"
          :rows="3"
          placeholder="这次催款聊了什么"
          maxlength="1000"
        />
      </el-form-item>
      <el-form-item label="下一步">
        <el-input
          v-model="form.nextAction"
          placeholder="对方答应做什么，如：下周五前付 5 万"
          maxlength="200"
        />
      </el-form-item>
      <el-form-item label="跟进日期">
        <el-date-picker
          v-model="form.nextDate"
          type="date"
          value-format="YYYY-MM-DD"
          placeholder="下次跟进"
          class="!w-full"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">登记催款</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import {
  COLLECTION_LOG_RESULTS,
  COLLECTION_LOG_WAYS,
  CollectionLogResult,
  CollectionLogWay,
  DebtApi
} from '@/api/channel/debt'
import { PartyContactApi, PartyContact } from '@/api/channel/partycontact'
import ChannelPartySelect from './PartySelect.vue'
import ChannelOpportunitySelect from '../components/OpportunitySelect.vue'
import { generateUUID } from '@/utils'

/** 催款日志：每次催款的对象、结果、下一步 */
defineOptions({ name: 'ChannelCollectionLogDialog' })

const emit = defineEmits<{ success: [] }>()
const message = useMessage()
const visible = ref(false)
const saving = ref(false)
const contactLoading = ref(false)
const contacts = ref<PartyContact[]>([])
const form = reactive<{
  channelPartyId: number | null
  opportunityId?: number
  contactId?: number
  logDate: string
  way: CollectionLogWay
  result: CollectionLogResult
  content: string
  nextAction: string
  nextDate: string
  requestKey: string
}>({
  channelPartyId: null,
  opportunityId: undefined,
  contactId: undefined,
  logDate: '',
  way: 'call',
  result: 'promised',
  content: '',
  nextAction: '',
  nextDate: '',
  requestKey: ''
})

const today = () => {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

const loadContacts = async (partyId?: number | null) => {
  if (!partyId) {
    contacts.value = []
    return
  }
  contactLoading.value = true
  try {
    contacts.value = (
      await PartyContactApi.getPartyContactPage({ pageNo: 1, pageSize: 100, partyId })
    ).list
  } finally {
    contactLoading.value = false
  }
}

watch(
  () => form.channelPartyId,
  (id) => {
    form.contactId = undefined
    loadContacts(id)
  }
)

const open = (preset?: { channelPartyId?: number; opportunityId?: number }) => {
  Object.assign(form, {
    channelPartyId: preset?.channelPartyId ?? null,
    opportunityId: preset?.opportunityId,
    contactId: undefined,
    logDate: today(),
    way: 'call',
    result: 'promised',
    content: '',
    nextAction: '',
    nextDate: '',
    // R5-06：打开一次生成一个幂等键，重试复用同一个，避免双击 / 网络重试落两条
    requestKey: 'clog-' + generateUUID()
  })
  loadContacts(form.channelPartyId)
  visible.value = true
}
defineExpose({ open })

const submit = async () => {
  if (!form.logDate) {
    message.warning('请选择催款日期')
    return
  }
  saving.value = true
  try {
    await DebtApi.createCollectionLog({
      channelPartyId: form.channelPartyId || undefined,
      opportunityId: form.opportunityId || undefined,
      contactId: form.contactId || undefined,
      logDate: form.logDate,
      way: form.way,
      result: form.result,
      content: form.content || undefined,
      nextAction: form.nextAction || undefined,
      nextDate: form.nextDate || undefined,
      requestKey: form.requestKey || undefined
    })
    message.success('已登记催款')
    visible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}
</script>
