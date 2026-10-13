<template>
  <div class="channel-upload-file">
    <el-upload
      v-if="!disabled"
      :limit="limit"
      :multiple="limit > 1"
      :show-file-list="false"
      :http-request="handleUpload"
      :before-upload="beforeUpload"
      :on-exceed="handleExceed"
    >
      <el-button type="primary" plain>
        <Icon icon="ep:upload-filled" class="mr-5px" /> 选取文件
      </el-button>
      <template #tip>
        <div class="text-12px text-gray-400">
          单个文件不超过 {{ fileSize }}MB，最多 {{ limit }} 个
        </div>
      </template>
    </el-upload>

    <div v-if="files.length" class="mt-5px">
      <div v-for="file in files" :key="file.id" class="flex items-center mb-5px">
        <Icon icon="ep:document" class="mr-5px text-gray-500" />
        <span class="mr-10px">{{ file.name }}</span>
        <el-link v-if="file.url" :href="file.url" :underline="false" target="_blank" type="primary">
          下载
        </el-link>
        <el-link
          v-if="file.url"
          class="ml-10px"
          :underline="false"
          type="primary"
          @click="handlePreview(file)"
        >
          预览
        </el-link>
        <el-button v-if="!disabled" link type="danger" class="ml-10px" @click="handleRemove(file)">
          删除
        </el-button>
      </div>
    </div>
    <div v-else class="text-12px text-gray-400">暂无附件</div>
  </div>
</template>

<script setup lang="ts">
import type { UploadProps, UploadRawFile, UploadRequestOptions } from 'element-plus'
import {
  parseFileIds,
  resolveChannelFiles,
  serializeFileIds,
  uploadChannelFile,
  type ChannelFileItem
} from './useChannelFiles'

defineOptions({ name: 'ChannelUploadFile' })

const props = withDefaults(
  defineProps<{
    modelValue?: string | null
    limit?: number
    fileSize?: number
    disabled?: boolean
  }>(),
  {
    limit: 10,
    fileSize: 20,
    disabled: false
  }
)
const emit = defineEmits<{ 'update:modelValue': [value: string] }>()

const message = useMessage()
const files = ref<ChannelFileItem[]>([])

const syncFromValue = async (value?: string | null) => {
  const ids = parseFileIds(value)
  files.value = await resolveChannelFiles(ids)
}

watch(
  () => props.modelValue,
  (value) => {
    syncFromValue(value)
  },
  { immediate: true }
)

const emitValue = () => {
  emit('update:modelValue', serializeFileIds(files.value.map((file) => file.id)))
}

const beforeUpload: UploadProps['beforeUpload'] = (file: UploadRawFile) => {
  if (file.size > props.fileSize * 1024 * 1024) {
    message.error(`上传文件大小不能超过 ${props.fileSize}MB!`)
    return false
  }
  if (files.value.length >= props.limit) {
    message.error(`上传文件数量不能超过 ${props.limit} 个!`)
    return false
  }
  return true
}

const handleUpload = async (options: UploadRequestOptions) => {
  try {
    const item = await uploadChannelFile(options.file as unknown as File)
    if (!item) {
      message.error('文件上传成功，但未获取到文件编号，请稍后重试')
      return
    }
    if (!files.value.some((file) => file.id === item.id)) {
      files.value = [...files.value, item]
      emitValue()
    }
    message.success('上传成功')
  } catch {
    message.error('文件上传失败，请重新上传')
  }
}

const handleExceed: UploadProps['onExceed'] = () => {
  message.error(`上传文件数量不能超过 ${props.limit} 个!`)
}

const handlePreview = (file: ChannelFileItem) => {
  if (file.url) window.open(file.url, '_blank')
}

const handleRemove = (file: ChannelFileItem) => {
  files.value = files.value.filter((item) => item.id !== file.id)
  emitValue()
}

defineExpose({ files })
</script>

<style lang="scss" scoped>
.channel-upload-file {
  width: 100%;
}
</style>
