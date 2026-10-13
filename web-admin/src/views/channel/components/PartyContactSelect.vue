<template>
  <el-select
    v-model="value"
    filterable
    remote
    clearable
    :remote-method="search"
    :loading="loading"
    :disabled="disabled"
    :placeholder="placeholder"
    class="w-full"
    @focus="() => search('')"
  >
    <el-option
      v-for="item in options"
      :key="item.id"
      :label="`${item.name}${item.phone ? ' · ' + item.phone : item.email ? ' · ' + item.email : ''}`"
      :value="item.id!"
    />
  </el-select>
</template>

<script setup lang="ts">
import { PartyContactApi, PartyContact } from '@/api/channel/partycontact'

defineOptions({ name: 'ChannelPartyContactSelect' })

const props = withDefaults(
  defineProps<{
    modelValue?: number
    disabled?: boolean
    placeholder?: string
  }>(),
  { disabled: false, placeholder: '搜索联系人姓名' }
)
const emit = defineEmits<{ 'update:modelValue': [value?: number] }>()

const options = ref<PartyContact[]>([])
const loading = ref(false)
const value = computed({
  get: () => props.modelValue,
  set: (val) => emit('update:modelValue', val)
})

const search = async (name: string) => {
  loading.value = true
  try {
    options.value = (
      await PartyContactApi.getPartyContactPage({ pageNo: 1, pageSize: 30, name })
    ).list
  } finally {
    loading.value = false
  }
}

watch(
  () => props.modelValue,
  async (id) => {
    if (id && !options.value.some((item) => item.id === id)) {
      try {
        const contact = await PartyContactApi.getPartyContact(id)
        options.value = [contact, ...options.value]
      } catch (error) {
        console.warn('加载联系人失败', error)
      }
    }
  },
  { immediate: true }
)
</script>
