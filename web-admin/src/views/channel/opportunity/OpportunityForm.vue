<template>
  <Dialog :title="dialogTitle" v-model="dialogVisible" width="640">
    <el-form
      ref="formRef"
      :model="formData"
      :rules="formRules"
      label-width="120px"
      v-loading="formLoading"
    >
      <el-form-item label="商机编码" prop="code"><el-input v-model="formData.code" /></el-form-item>
      <el-form-item label="商机名称" prop="name"><el-input v-model="formData.name" /></el-form-item>
      <el-form-item label="负责人" prop="ownerUserId">
        <el-select v-model="formData.ownerUserId" filterable class="!w-full">
          <el-option v-for="user in users" :key="user.id" :label="user.nickname" :value="user.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="阶段"
        ><dict-tag :type="DICT_TYPE.CHANNEL_OPPORTUNITY_STAGE" :value="formData.stage ?? 'new'"
      /></el-form-item>
      <el-form-item v-if="formType === 'create'" label="主渠道" prop="primaryChannelPartyId">
        <el-select
          v-model="formData.primaryChannelPartyId"
          filterable
          remote
          clearable
          :remote-method="searchParties"
          :loading="partyLoading"
          placeholder="搜索渠道主体名称"
          class="!w-full"
        >
          <el-option
            v-for="party in parties"
            :key="party.id"
            :label="party.name"
            :value="party.id!"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="来源" prop="source"><el-input v-model="formData.source" /></el-form-item>
      <el-form-item label="客户预算" prop="customerBudget"
        ><el-input v-model="formData.customerBudget" placeholder="未知可留空，最多两位小数"
          ><template #append>元</template></el-input
        ></el-form-item
      >
      <el-form-item label="中标金额" prop="awardedAmount"
        ><el-input v-model="formData.awardedAmount" placeholder="未知可留空，最多两位小数"
          ><template #append>元</template></el-input
        ></el-form-item
      >
      <el-form-item label="成本价" prop="costPrice"
        ><el-input v-model="formData.costPrice" placeholder="我们报的开发成本，未知可留空"
          ><template #append>元</template></el-input
        ></el-form-item
      >
      <el-form-item label="约定价" prop="agreedPrice"
        ><el-input v-model="formData.agreedPrice" placeholder="电信约定给我们的价格，未知可留空"
          ><template #append>元</template></el-input
        ></el-form-item
      >
      <template v-if="formType === 'create'">
        <el-form-item label="结算方式" prop="settlementMethod">
          <el-select
            v-model="formData.settlementMethod"
            placeholder="未知"
            clearable
            class="!w-full"
          >
            <el-option
              v-for="item in SETTLEMENT_OPTIONS"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="回款通道" prop="collectionPartyId">
          <PartySelect
            v-model="formData.collectionPartyId"
            placeholder="经谁回款，如季总；直接回款留空"
          />
        </el-form-item>
      </template>
      <el-form-item label="预计签约日期" prop="expectedSignDate"
        ><el-date-picker v-model="formData.expectedSignDate" value-format="YYYY-MM-DD" type="date"
      /></el-form-item>
      <el-form-item label="备注" prop="remark"
        ><el-input v-model="formData.remark" type="textarea" :rows="3"
      /></el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" :loading="formLoading" @click="submitForm">确定</el-button>
      <el-button @click="dialogVisible = false">取消</el-button>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import { DICT_TYPE } from '@/utils/dict'
import { useUserStore } from '@/store/modules/user'
import { OpportunityApi, Opportunity } from '@/api/channel/opportunity'
import { PartyApi, Party } from '@/api/channel/party'
import { getSimpleUserList, UserVO } from '@/api/system/user'
import { SETTLEMENT_OPTIONS } from '@/api/channel/debt'
import PartySelect from '../debt/PartySelect.vue'

defineOptions({ name: 'ChannelOpportunityForm' })
const { t } = useI18n()
const message = useMessage()
const dialogVisible = ref(false)
const dialogTitle = ref('')
const formLoading = ref(false)
const formType = ref<'create' | 'update'>('create')
const formRef = ref()
const users = ref<UserVO[]>([])
const parties = ref<Party[]>([])
const partyLoading = ref(false)
const moneyRule = {
  pattern: /^\d{1,16}(\.\d{1,2})?$/,
  message: '请输入非负金额，最多两位小数',
  trigger: 'blur'
}
const formData = ref<Opportunity>({
  currency: 'CNY',
  stage: 'new',
  ownerUserId: useUserStore().getUser.id
})
const formRules = {
  code: [{ required: true, message: '商机编码不能为空', trigger: 'blur' }],
  name: [{ required: true, message: '商机名称不能为空', trigger: 'blur' }],
  ownerUserId: [{ required: true, message: '负责人不能为空', trigger: 'blur' }],
  customerBudget: [moneyRule],
  awardedAmount: [moneyRule],
  costPrice: [moneyRule],
  agreedPrice: [moneyRule]
}
const searchParties = async (name: string) => {
  partyLoading.value = true
  try {
    parties.value = (await PartyApi.getPartyPage({ pageNo: 1, pageSize: 30, name, status: 0 })).list
  } finally {
    partyLoading.value = false
  }
}
const resetForm = () => {
  formData.value = { currency: 'CNY', stage: 'new', ownerUserId: useUserStore().getUser.id }
  formRef.value?.resetFields()
}
const open = async (type: 'create' | 'update', id?: number) => {
  dialogVisible.value = true
  dialogTitle.value = t(`action.${type}`)
  formType.value = type
  resetForm()
  users.value = await getSimpleUserList()
  if (type === 'update' && id) {
    formLoading.value = true
    try {
      formData.value = await OpportunityApi.getOpportunity(id)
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
    const data: Opportunity = {
      id: formData.value.id,
      lockVersion: formData.value.lockVersion,
      code: formData.value.code,
      name: formData.value.name,
      ownerUserId: formData.value.ownerUserId,
      source: formData.value.source,
      primaryChannelPartyId: formData.value.primaryChannelPartyId,
      customerBudget: formData.value.customerBudget === '' ? null : formData.value.customerBudget,
      awardedAmount: formData.value.awardedAmount === '' ? null : formData.value.awardedAmount,
      costPrice: formData.value.costPrice === '' ? null : formData.value.costPrice,
      agreedPrice: formData.value.agreedPrice === '' ? null : formData.value.agreedPrice,
      ...(formType.value === 'create'
        ? {
            settlementMethod: formData.value.settlementMethod || null,
            collectionPartyId: formData.value.collectionPartyId || null
          }
        : {}),
      currency: 'CNY',
      expectedSignDate: formData.value.expectedSignDate,
      remark: formData.value.remark
    }
    if (formType.value === 'create') {
      await OpportunityApi.createOpportunity(data)
      message.success(t('common.createSuccess'))
    } else {
      await OpportunityApi.updateOpportunity(data)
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
