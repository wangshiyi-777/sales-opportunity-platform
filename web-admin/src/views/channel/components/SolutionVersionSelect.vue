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
      :label="`版本 v${item.versionNo} · ${item.title}`"
      :value="item.id!"
    />
  </el-select>
</template>

<script setup lang="ts">
import { SolutionVersionApi, SolutionVersion } from '@/api/channel/solutionversion'

defineOptions({ name: 'ChannelSolutionVersionSelect' })

const props = withDefaults(
  defineProps<{
    modelValue?: number
    disabled?: boolean
    placeholder?: string
    opportunityId?: number
    status?: string
  }>(),
  { disabled: false, placeholder: '搜索方案版本', opportunityId: undefined, status: 'confirmed' }
)
const emit = defineEmits<{ 'update:modelValue': [value?: number] }>()

const options = ref<SolutionVersion[]>([])
const loading = ref(false)
const value = computed({
  get: () => props.modelValue,
  set: (val) => emit('update:modelValue', val)
})

const search = async (title: string) => {
  loading.value = true
  try {
    options.value = (
      await SolutionVersionApi.getSolutionVersionPage({
        pageNo: 1,
        pageSize: 30,
        title,
        opportunityId: props.opportunityId,
        status: props.status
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
        const version = await SolutionVersionApi.getSolutionVersion(id)
        options.value = [version, ...options.value]
      } catch (error) {
        console.warn('加载方案版本失败', error)
      }
    }
  },
  { immediate: true }
)
</script>
