<template>
  <Drawer title="关联商机参与方" v-model="dialogVisible" width="560">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-position="top"
      v-loading="loading"
      class="party-link-form"
    >
      <!-- ① 关联到哪一单：只读一行 -->
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="folder" :size="13" />
          <span>关联到哪一单</span>
          <span class="ap-form-group__hint">
            <ChBadge v-if="contacts.length" tone="emerald" icon="dot">
              可选联系人 {{ contacts.length }}
            </ChBadge>
          </span>
        </div>
        <div class="af-cell__body">
          <div class="party-link-form__row">
            <span class="party-link-form__label"><ChIcon name="file-text" :size="14" />商机</span>
            <span class="party-link-form__value">{{ opportunity?.name || '—' }}</span>
          </div>
        </div>
      </section>

      <!-- ② 哪家、什么角色、对接谁：三列并排一屏看完 -->
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="building" :size="13" />
          <span>参与主体与角色</span>
          <span class="ap-form-group__hint">渠道、最终客户、集成商都算参与方</span>
        </div>
        <div class="ap-form-grid-3 af-grid">
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="building" :size="13" />参与主体</div>
            <el-form-item prop="partyId">
              <PartySelect v-model="formData.partyId" @update:model-value="loadContacts" />
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="layers" :size="13" />角色</div>
            <el-form-item prop="role">
              <el-select v-model="formData.role" placeholder="请选择角色" class="!w-full">
                <el-option
                  v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_OPPORTUNITY_PARTY_ROLE)"
                  :key="dict.value"
                  :label="dict.label"
                  :value="dict.value"
                />
              </el-select>
            </el-form-item>
          </div>
          <div class="af-cell">
            <div class="af-cell__head"><ChIcon name="user" :size="13" />联系人</div>
            <el-form-item prop="contactId">
              <el-select
                v-model="formData.contactId"
                filterable
                clearable
                :loading="contactLoading"
                :placeholder="formData.partyId ? '选择该主体的联系人' : '先选参与主体'"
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
        <div class="af-foot-note">
          联系人只负责这一单的对接，不会自动变成渠道主联系人。
        </div>
      </section>

      <!-- ③ 合作说明：留一句给后面接手的人看 -->
      <section class="ap-form-group">
        <div class="ap-form-group__title">
          <ChIcon name="file-text" :size="13" />
          <span>合作说明</span>
          <span class="ap-form-group__hint">可选</span>
        </div>
        <el-form-item prop="remark" class="party-link-form__remark">
          <el-input
            v-model="formData.remark"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            placeholder="例如：甲方指定集成商，接口由他们对，走他们的合同"
          />
        </el-form-item>
      </section>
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
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'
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

<style lang="scss" scoped>
.party-link-form__row {
  display: flex;
  gap: 12px;
  align-items: center;
  min-height: 44px;
  border-top: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));

  &:first-child {
    border-top: 0;
  }
}

.party-link-form__label {
  display: flex;
  flex: none;
  gap: 7px;
  align-items: center;
  width: 82px;
  font-size: 12.5px;
  color: var(--ap-ink-2, var(--el-text-color-regular));
}

.party-link-form__value {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  font-size: 13px;
  color: var(--ap-ink-1, var(--el-text-color-primary));
  text-overflow: ellipsis;
  white-space: nowrap;
}

.party-link-form__remark {
  margin-bottom: 10px;
}
</style>
