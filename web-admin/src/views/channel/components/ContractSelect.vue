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
import { ContractApi, Contract } from '@/api/channel/contract'

defineOptions({ name: 'ChannelContractSelect' })

const props = withDefaults(
  defineProps<{
    modelValue?: number | null
    disabled?: boolean
    placeholder?: string
    kind?: string
  }>(),
  { disabled: false, placeholder: '搜索合同名称', kind: undefined }
)
const emit = defineEmits<{ 'update:modelValue': [value?: number | null] }>()

const options = ref<Contract[]>([])
const loading = ref(false)
const value = computed({
  get: () => props.modelValue,
  set: (val) => emit('update:modelValue', val)
})

const search = async (name: string) => {
  loading.value = true
  try {
    options.value = (
      await ContractApi.getContractPage({ pageNo: 1, pageSize: 30, name, kind: props.kind })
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
        const contract = await ContractApi.getContract(id)
        options.value = [contract, ...options.value]
      } catch (error) {
        console.warn('加载合同信息失败', error)
      }
    }
  },
  { immediate: true }
)
</script>
