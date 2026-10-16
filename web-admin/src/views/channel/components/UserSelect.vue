<template>
  <el-select
    v-model="value"
    :multiple="multiple"
    :disabled="disabled"
    :clearable="clearable"
    filterable
    :placeholder="placeholder"
    class="w-full"
  >
    <el-option v-for="user in users" :key="user.id" :label="user.nickname" :value="user.id" />
  </el-select>
</template>

<script setup lang="ts">
import { getSimpleUserList, UserVO } from '@/api/system/user'

defineOptions({ name: 'ChannelUserSelect' })

const props = withDefaults(
  defineProps<{
    modelValue?: number | number[] | null
    multiple?: boolean
    disabled?: boolean
    clearable?: boolean
    placeholder?: string
  }>(),
  { multiple: false, disabled: false, clearable: true, placeholder: '请选择负责人' }
)
const emit = defineEmits<{ 'update:modelValue': [value: any] }>()

const users = ref<UserVO[]>([])
const value = computed({
  get: () => props.modelValue,
  set: (val) => emit('update:modelValue', val)
})

onMounted(async () => {
  try {
    users.value = await getSimpleUserList()
  } catch (error) {
    console.warn('加载用户列表失败', error)
  }
})
</script>
