<template>
  <el-popover placement="bottom-end" trigger="click" width="220">
    <template #reference>
      <el-button plain>
        <Icon icon="ep:operation" class="mr-5px" /> 列设置
      </el-button>
    </template>
    <div class="max-h-320px overflow-auto">
      <div class="mb-10px text-13px text-[var(--el-text-color-secondary)]">勾选需要显示的列</div>
      <el-checkbox
        v-for="col in columns"
        :key="col.key"
        :model-value="!modelValue.includes(col.key)"
        class="block"
        @change="(val) => onToggle(col.key, val)"
      >
        {{ col.label }}
      </el-checkbox>
    </div>
  </el-popover>
</template>

<script setup lang="ts">
import type { ChannelColumnOption } from './useChannelColumns'

defineOptions({ name: 'ChannelColumnSetting' })

const props = defineProps<{
  columns: ChannelColumnOption[]
  modelValue: string[]
}>()

const emit = defineEmits<{ 'update:modelValue': [value: string[]] }>()

const onToggle = (key: string, visible: string | number | boolean) => {
  const hidden = new Set(props.modelValue)
  if (visible) {
    hidden.delete(key)
  } else {
    hidden.add(key)
  }
  emit('update:modelValue', Array.from(hidden))
}
</script>
