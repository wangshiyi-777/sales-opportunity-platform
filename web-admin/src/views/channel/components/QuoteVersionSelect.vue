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
    @focus="search"
  >
    <el-option
      v-for="item in options"
      :key="item.id"
      :label="`版本 v${item.versionNo} · 结算${item.channelSettlementAmount ?? '-'}`"
      :value="item.id!"
    />
  </el-select>
</template>

<script setup lang="ts">
import { QuoteVersionApi, QuoteVersion } from '@/api/channel/quoteversion'

defineOptions({ name: 'ChannelQuoteVersionSelect' })

const props = withDefaults(
  defineProps<{
    modelValue?: number
    disabled?: boolean
    placeholder?: string
    opportunityId?: number
    status?: string
  }>(),
  { disabled: false, placeholder: '搜索报价版本', opportunityId: undefined, status: 'confirmed' }
)
const emit = defineEmits<{ 'update:modelValue': [value?: number] }>()

const options = ref<QuoteVersion[]>([])
const loading = ref(false)
const value = computed({
  get: () => props.modelValue,
  set: (val) => emit('update:modelValue', val)
})

const search = async () => {
  loading.value = true
  try {
    options.value = (
      await QuoteVersionApi.getQuoteVersionPage({
        pageNo: 1,
        pageSize: 30,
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
        const version = await QuoteVersionApi.getQuoteVersion(id)
        options.value = [version, ...options.value]
      } catch (error) {
        console.warn('加载报价版本失败', error)
      }
    }
  },
  { immediate: true }
)
</script>
