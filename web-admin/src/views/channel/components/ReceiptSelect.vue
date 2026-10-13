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
      :label="`${item.code}（${item.amount ?? '-'}）`"
      :value="item.id!"
    />
  </el-select>
</template>

<script setup lang="ts">
import { ReceiptApi, Receipt } from '@/api/channel/receipt'

defineOptions({ name: 'ChannelReceiptSelect' })

const props = withDefaults(
  defineProps<{
    modelValue?: number
    disabled?: boolean
    placeholder?: string
    onlyConfirmed?: boolean
  }>(),
  { disabled: false, placeholder: '搜索到账记录编码', onlyConfirmed: true }
)
const emit = defineEmits<{ 'update:modelValue': [value?: number] }>()

const options = ref<Receipt[]>([])
const loading = ref(false)
const value = computed({
  get: () => props.modelValue,
  set: (val) => emit('update:modelValue', val)
})

const search = async (code: string) => {
  loading.value = true
  try {
    options.value = (
      await ReceiptApi.getReceiptPage({
        pageNo: 1,
        pageSize: 30,
        code,
        status: props.onlyConfirmed ? 'confirmed' : undefined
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
        const receipt = await ReceiptApi.getReceipt(id)
        options.value = [receipt, ...options.value]
      } catch (error) {
        console.warn('加载到账记录失败', error)
      }
    }
  },
  { immediate: true }
)
</script>
