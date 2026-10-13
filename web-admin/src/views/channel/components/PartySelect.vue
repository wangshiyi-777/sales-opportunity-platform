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

defineOptions({ name: 'ChannelPartySelect' })

const props = withDefaults(
  defineProps<{ modelValue?: number; disabled?: boolean; placeholder?: string }>(),
  { disabled: false, placeholder: '搜索主体名称' }
)
const emit = defineEmits<{ 'update:modelValue': [value?: number] }>()

const options = ref<Party[]>([])
const loading = ref(false)
const value = computed({
  get: () => props.modelValue,
  set: (val) => emit('update:modelValue', val)
})

const search = async (name: string) => {
  loading.value = true
  try {
    options.value = (await PartyApi.getPartyPage({ pageNo: 1, pageSize: 30, name, status: 0 })).list
  } finally {
    loading.value = false
  }
}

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
