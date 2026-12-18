<template>
  <el-select
    :model-value="modelValue ?? undefined"
    filterable
    remote
    clearable
    :remote-method="search"
    :loading="loading"
    :placeholder="placeholder"
    class="channel-party-select"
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

<style scoped>
/* 默认撑满所在表单格；调用方传 class（如 !w-320px）时以调用方为准。
   旧写法根节点写死 !w-full，与调用方的 !w-320px 同为 !important，行内筛选栏里不是被拉满整行就是塌成 28px 小方块 */
.channel-party-select {
  width: 100%;
}
</style>
