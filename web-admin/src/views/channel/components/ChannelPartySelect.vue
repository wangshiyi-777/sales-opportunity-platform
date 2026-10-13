<template>
  <el-select
    v-model="value"
    filterable
    clearable
    :disabled="disabled"
    :placeholder="placeholder"
    class="w-full"
  >
    <el-option
      v-for="item in options"
      :key="item.id"
      :label="`${item.name}（${item.code}）`"
      :value="item.id!"
    />
  </el-select>
</template>

<script setup lang="ts">
import { PartyApi, Party } from '@/api/channel/party'
import { OpportunityPartyApi } from '@/api/channel/opportunityparty'

/**
 * 渠道主体选择器：只列出指定商机下指定角色（默认 channel）的参与主体。
 * 用于合同结算渠道、报价面向渠道等“必须为该商机渠道主体”的字段，避免选到无关主体。
 */
defineOptions({ name: 'ChannelPartySelect' })

const props = withDefaults(
  defineProps<{
    modelValue?: number | null
    opportunityId?: number
    role?: string
    disabled?: boolean
    placeholder?: string
  }>(),
  { role: 'channel', disabled: false, placeholder: '请选择渠道主体' }
)
const emit = defineEmits<{ 'update:modelValue': [value?: number] }>()

const options = ref<Party[]>([])
const value = computed({
  get: () => props.modelValue ?? undefined,
  set: (val) => emit('update:modelValue', val)
})

const load = async () => {
  if (!props.opportunityId) {
    options.value = []
    return
  }
  try {
    const parties = (
      await OpportunityPartyApi.getOpportunityPartyPage({
        pageNo: 1,
        pageSize: 100,
        opportunityId: props.opportunityId,
        role: props.role
      })
    ).list
    const details = await Promise.all(parties.map((item) => PartyApi.getParty(item.partyId!)))
    options.value = details.filter(Boolean) as Party[]
  } catch (error) {
    console.warn('加载渠道主体失败', error)
    options.value = []
  }
}

watch(() => props.opportunityId, load, { immediate: true })

watch(
  () => props.modelValue,
  async (id) => {
    if (id && !options.value.some((item) => item.id === id)) {
      try {
        const party = await PartyApi.getParty(id)
        options.value = [party, ...options.value]
      } catch (error) {
        console.warn('加载主体信息失败', error)
      }
    }
  },
  { immediate: true }
)
</script>
