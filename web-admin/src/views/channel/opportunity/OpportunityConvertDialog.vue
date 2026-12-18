<template>
  <el-dialog
    :model-value="visible"
    title="转为交付项目"
    width="420px"
    append-to-body
    @update:model-value="emit('update:visible', $event)"
  >
    <div class="mb-12px text-13px text-[var(--el-text-color-secondary)]">
      按里程碑模板生成交付里程碑
    </div>
    <el-form label-position="top">
      <el-form-item label="里程碑模板">
        <el-select
          :model-value="templateId"
          placeholder="请选择里程碑模板"
          clearable
          :loading="loading"
          class="!w-full"
          @update:model-value="emit('update:templateId', $event)"
        >
          <el-option
            v-for="tpl in options"
            :key="tpl.id"
            :label="tpl.isDefault ? `${tpl.name}（默认）` : tpl.name"
            :value="tpl.id!"
          />
        </el-select>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="emit('update:visible', false)">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="emit('confirm')">
        确认转换
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import type { MilestoneTemplate } from '@/api/channel/milestonetemplate'

/** 商机转项目确认框（从 opportunity/index.vue 机械抽出，模板与样式零改动）。 */
defineOptions({ name: 'OpportunityConvertDialog' })

defineProps<{
  visible: boolean
  loading: boolean
  submitting: boolean
  templateId?: number
  options: MilestoneTemplate[]
}>()
const emit = defineEmits<{
  'update:visible': [value: boolean]
  'update:templateId': [value?: number]
  confirm: []
}>()
</script>
