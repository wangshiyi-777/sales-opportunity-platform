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
import { OpportunityApi, Opportunity } from '@/api/channel/opportunity'

defineOptions({ name: 'ChannelOpportunitySelect' })

const props = withDefaults(
  defineProps<{ modelValue?: number | null; disabled?: boolean; placeholder?: string }>(),
  { disabled: false, placeholder: '搜索商机名称' }
)
const emit = defineEmits<{ 'update:modelValue': [value?: number | null] }>()

const options = ref<Opportunity[]>([])
const loading = ref(false)
const value = computed({
  get: () => props.modelValue,
  set: (val) => emit('update:modelValue', val)
})

const search = async (name: string) => {
  loading.value = true
  try {
    options.value = (
      await OpportunityApi.getOpportunityPage({ pageNo: 1, pageSize: 30, name })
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
        const opportunity = await OpportunityApi.getOpportunity(id)
        options.value = [opportunity, ...options.value]
      } catch (error) {
        console.warn('加载商机信息失败', error)
      }
    }
  },
  { immediate: true }
)
</script>
