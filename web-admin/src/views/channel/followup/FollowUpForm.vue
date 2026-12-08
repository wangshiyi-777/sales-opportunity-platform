<template>
  <Drawer :title="dialogTitle" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="formLoading"
      class="followup-form"
    >
      <!-- ① 跟的是哪一单、哪一天、怎么跟的 -->
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="folder" :size="13" />
          <span>跟进归属</span>
          <span class="ap-form-group__hint">
            <ChBadge v-if="contacts.length" tone="cobalt" icon="dot">可联系 {{ contacts.length }} 人</ChBadge>
          </span>
        </div>
        <div class="af-cell__body">
          <div class="followup-form__row">
            <span class="followup-form__label"><ChIcon name="folder" :size="14" />所属商机</span>
            <div class="followup-form__value">
              <el-form-item prop="opportunityId" class="followup-form__item">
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
            </div>
          </div>
        </div>
        <div class="ap-form-grid-3 af-grid">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="calendar" :size="13" />跟进时间</div>
            <el-form-item prop="occurredTime">
              <el-date-picker
                v-model="formData.occurredTime"
                value-format="x"
                type="datetime"
                class="!w-full"
              />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="phone" :size="13" />跟进方式</div>
            <el-form-item prop="method">
              <el-select v-model="formData.method" class="!w-full"
                ><el-option
                  v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_FOLLOW_UP_METHOD)"
                  :key="dict.value"
                  :label="dict.label"
                  :value="dict.value"
              /></el-select>
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="user" :size="13" />沟通联系人</div>
            <el-form-item prop="contactId">
              <el-select
                v-model="formData.contactId"
                filterable
                clearable
                :loading="contactLoading"
                placeholder="选参与方联系人"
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
          </div>
        </div>
      </section>

      <!-- ② 说了什么：内容 + AI 提炼下一步 -->
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="file-text" :size="13" />
          <span>说了什么</span>
          <span class="ap-form-group__hint">客户原话最好，写清谁说了什么</span>
        </div>
        <el-form-item prop="content" class="followup-form__item--block">
          <el-input
            v-model="formData.content"
            type="textarea"
            :rows="4"
            maxlength="2000"
            show-word-limit
            placeholder="例如：王主任说预算已批，等他们内部走完流程就签，让我们这周把报价锁死"
          />
        </el-form-item>
        <div v-if="formData.opportunityId && formData.content?.trim()" class="followup-form__ai">
          <button
            v-hasPermi="['channel:assistant:query']"
            type="button"
            class="followup-form__ai-btn"
            :disabled="extracting"
            @click="extractNextActions"
          >
            <ChIcon name="sparkles" :size="13" />
            {{ extracting ? '正在提炼…' : 'AI 提炼下一步' }}
          </button>
          <div v-if="suggestedActions.length" class="followup-form__chips">
            <button
              v-for="action in suggestedActions"
              :key="action"
              type="button"
              class="followup-form__chip"
              @click="applyNextAction(action)"
            >
              {{ action }}
            </button>
          </div>
        </div>
      </section>

      <!-- ③ 下一步：双列 + 快捷日期胶囊 -->
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="arrow-right" :size="13" />
          <span>下一步</span>
          <span class="ap-form-group__hint">写清动作 + 哪天再看</span>
        </div>
        <div class="ap-form-grid-2 af-grid">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="check" :size="13" />下一步动作</div>
            <el-form-item prop="nextAction">
              <el-input v-model="formData.nextAction" placeholder="如：等对方回价" />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="calendar" :size="13" />下次跟进时间</div>
            <el-form-item prop="nextFollowUpTime">
              <el-date-picker
                v-model="formData.nextFollowUpTime"
                value-format="x"
                type="datetime"
                class="!w-full"
              />
              <div class="followup-form__quick">
                <button
                  v-for="option in quickDates"
                  :key="option.days"
                  type="button"
                  class="followup-form__quick-item"
                  @click="setFollowDate(option.days)"
                >
                  {{ option.label }}
                </button>
              </div>
            </el-form-item>
          </div>
        </div>
        <div class="followup-form__files">
          <div class="af-cell__head"><ChIcon name="inbox" :size="13" />跟进附件</div>
          <ChannelUploadFile v-model="formData.attachmentFileIds" :limit="10" />
        </div>
      </section>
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
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'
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

<style lang="scss" scoped>
.followup-form__row {
  display: flex;
  gap: 12px;
  align-items: center;
  min-height: 46px;
  border-top: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));

  &:first-child {
    border-top: 0;
  }
}

.followup-form__label {
  display: flex;
  flex: none;
  gap: 7px;
  align-items: center;
  width: 82px;
  font-size: 12.5px;
  color: var(--ap-ink-2, var(--el-text-color-regular));
}

.followup-form__value {
  flex: 1;
  min-width: 0;
}

.followup-form__item {
  margin-bottom: 6px;
}

.followup-form__item--block {
  margin-bottom: 8px;
}

/* AI 提炼：一枚细描边胶囊 + 建议动作丝绒小胶囊，不做蓝框气泡 */
.followup-form__ai {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
  padding: 0 0 12px;
}

.followup-form__ai-btn {
  display: inline-flex;
  gap: 5px;
  align-items: center;
  height: 24px;
  padding: 0 10px;
  font-size: 12px;
  color: var(--ap-cobalt, var(--el-color-primary));
  cursor: pointer;
  background: var(--ap-cobalt-bg, var(--el-color-primary-light-9));
  border: 0.5px solid var(--ap-cobalt-bd, var(--el-color-primary-light-7));
  border-radius: 999px;

  &:disabled {
    cursor: default;
    opacity: 0.6;
  }
}

.followup-form__chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.followup-form__chip {
  max-width: 100%;
  height: 22px;
  padding: 0 9px;
  overflow: hidden;
  font-size: 11.5px;
  color: var(--ap-ink-2, var(--el-text-color-regular));
  text-overflow: ellipsis;
  white-space: nowrap;
  cursor: pointer;
  background: transparent;
  border: 0.5px solid var(--ap-line, var(--el-border-color-lighter));
  border-radius: 999px;

  &:hover {
    color: var(--ap-cobalt, var(--el-color-primary));
    border-color: var(--ap-cobalt-bd, var(--el-color-primary-light-7));
  }
}

.followup-form__quick {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  padding-top: 4px;
}

.followup-form__quick-item {
  height: 22px;
  padding: 0 9px;
  font-size: 11.5px;
  color: var(--ap-ink-2, var(--el-text-color-regular));
  cursor: pointer;
  background: transparent;
  border: 0.5px solid var(--ap-line, var(--el-border-color-lighter));
  border-radius: 999px;

  &:hover {
    color: var(--ap-cobalt, var(--el-color-primary));
    background: var(--ap-cobalt-bg, var(--el-color-primary-light-9));
    border-color: var(--ap-cobalt-bd, var(--el-color-primary-light-7));
  }
}

.followup-form__files {
  padding: 2px 0 12px;
}

/* 老版：字段退回普通堆叠，胶囊退成朴素文字按钮 */
html[data-ui-edition='classic'] .followup-form__row {
  display: block;
  min-height: 0;
  border-top: 0;
}

html[data-ui-edition='classic'] .followup-form__label {
  display: none;
}

html[data-ui-edition='classic'] {
  .followup-form__ai-btn,
  .followup-form__chip,
  .followup-form__quick-item {
    height: auto;
    padding: 0 8px;
    color: var(--el-color-primary);
    background: transparent;
    border-color: var(--el-border-color-lighter);
    border-radius: 4px;
  }
}
</style>
