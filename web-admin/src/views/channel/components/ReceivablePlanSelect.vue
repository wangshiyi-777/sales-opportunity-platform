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
      :label="`${item.name}（第${item.installmentNo}期 ${item.amount ?? '-'}）`"
      :value="item.id!"
    />
  </el-select>
</template>

<script setup lang="ts">
import { ReceivablePlanApi, ReceivablePlan } from '@/api/channel/receivableplan'

defineOptions({ name: 'ChannelReceivablePlanSelect' })

const props = withDefaults(
  defineProps<{
    modelValue?: number | null
    disabled?: boolean
    placeholder?: string
    contractId?: number
    onlyActive?: boolean
  }>(),
  { disabled: false, placeholder: '搜索应收计划', contractId: undefined, onlyActive: true }
)
const emit = defineEmits<{ 'update:modelValue': [value?: number | null] }>()

const options = ref<ReceivablePlan[]>([])
const loading = ref(false)
const value = computed({
  get: () => props.modelValue,
  set: (val) => emit('update:modelValue', val)
})

const search = async (name: string) => {
  loading.value = true
  try {
    options.value = (
      await ReceivablePlanApi.getReceivablePlanPage({
        pageNo: 1,
        pageSize: 30,
        name,
        contractId: props.contractId,
        status: props.onlyActive ? 'active' : undefined
      })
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
        const plan = await ReceivablePlanApi.getReceivablePlan(id)
        options.value = [plan, ...options.value]
      } catch (error) {
        console.warn('加载应收计划失败', error)
      }
    }
  },
  { immediate: true }
)
</script>
