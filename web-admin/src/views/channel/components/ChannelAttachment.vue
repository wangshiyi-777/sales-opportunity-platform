<template>
  <div v-if="files.length" class="channel-attachment">
    <div v-for="file in files" :key="file.id" class="flex items-center mb-2px">
      <Icon icon="ep:document" class="mr-5px text-gray-500" />
      <span class="mr-8px">{{ file.name }}</span>
      <el-link v-if="file.url" :href="file.url" :underline="false" target="_blank" type="primary">
        下载
      </el-link>
    </div>
  </div>
  <span v-else class="text-gray-400">-</span>
</template>

<script setup lang="ts">
import { parseFileIds, resolveChannelFiles, type ChannelFileItem } from './useChannelFiles'

defineOptions({ name: 'ChannelAttachment' })

const props = defineProps<{ value?: string | null }>()

const files = ref<ChannelFileItem[]>([])

watch(
  () => props.value,
  async (value) => {
    const ids = parseFileIds(value)
    files.value = await resolveChannelFiles(ids)
  },
  { immediate: true }
)
</script>
