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
      v-for="item in displayOptions"
      :key="item.id"
      :label="optionLabel(item)"
      :value="item.id!"
    />
  </el-select>
</template>

<script setup lang="ts">
import { OpportunityApi, Opportunity } from '@/api/channel/opportunity'

defineOptions({ name: 'ChannelOpportunitySelect' })

const props = withDefaults(
  defineProps<{
    modelValue?: number | null
    disabled?: boolean
    placeholder?: string
    /** 详情拉不到（无本单权限 403）时的兜底显示名，避免退化成裸数字 ID */
    fallbackLabel?: string
  }>(),
  { disabled: false, placeholder: '搜索商机名称', fallbackLabel: '' }
)
const emit = defineEmits<{ 'update:modelValue': [value?: number | null] }>()

const options = ref<Opportunity[]>([])
const loading = ref(false)
const value = computed({
  get: () => props.modelValue,
  set: (val) => emit('update:modelValue', val)
})

/** 当前值找不到对应商机但调用方给了兜底名时，补一条只用于展示的选项 */
const fallbackOption = computed<Opportunity | null>(() => {
  const id = props.modelValue
  const label = (props.fallbackLabel || '').trim()
  if (!id || !label) return null
  if (options.value.some((item) => item.id === id)) return null
  return { id, name: label }
})

const displayOptions = computed<Opportunity[]>(() =>
  fallbackOption.value ? [fallbackOption.value, ...options.value] : options.value
)

/** 兜底项没有编码，只显示名称，不出「（undefined）」 */
const optionLabel = (item: Opportunity) =>
  item.code ? `${item.name}（${item.code}）` : item.name || ''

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
        if (opportunity && opportunity.id) options.value = [opportunity, ...options.value]
      } catch (error) {
        console.warn('加载商机信息失败', error)
      }
    }
  },
  { immediate: true }
)
</script>
