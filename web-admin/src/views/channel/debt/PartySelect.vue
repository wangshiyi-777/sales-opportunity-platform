<template>
  <el-select
    :model-value="modelValue ?? undefined"
    filterable
    remote
    clearable
    :remote-method="search"
    :loading="loading"
    :placeholder="placeholder"
    class="!w-full"
    @update:model-value="(value) => emit('update:modelValue', value ?? null)"
    @visible-change="(open: boolean) => open && !options.length && search('')"
  >
    <el-option v-for="item in options" :key="item.id" :label="item.name" :value="item.id!" />
  </el-select>
</template>

<script setup lang="ts">
import { PartyApi, Party } from '@/api/channel/party'

/** 主体选择（按名称远程搜索），回显已选主体 */
defineOptions({ name: 'ChannelPartySelect' })

const props = withDefaults(defineProps<{ modelValue?: number | null; placeholder?: string }>(), {
  modelValue: null,
  placeholder: '搜索主体名称'
})
const emit = defineEmits<{ 'update:modelValue': [value: number | null] }>()
const options = ref<Party[]>([])
const loading = ref(false)

const search = async (name: string) => {
  loading.value = true
  try {
    options.value = (await PartyApi.getPartyPage({ pageNo: 1, pageSize: 30, name, status: 0 })).list
  } finally {
    loading.value = false
  }
}

// 已选主体不在当前选项里时补上，保证显示名称而不是编号
watch(
  () => props.modelValue,
  async (id) => {
    if (!id || options.value.some((item) => item.id === id)) return
    try {
      const party = await PartyApi.getParty(id)
      if (party) options.value = [party, ...options.value]
    } catch {
      // 主体不可见时只显示编号
    }
  },
  { immediate: true }
)
</script>
