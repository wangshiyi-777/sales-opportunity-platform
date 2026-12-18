<template>
  <!-- 发给模型的完整内容（已打码） -->
  <el-dialog
    :model-value="aiInputVisible"
    title="发给模型的完整内容（已打码）"
    width="820px"
    append-to-body
    @update:model-value="(v) => emit('update:aiInputVisible', v)"
  >
    <div class="dev-detail__muted mb-8px">显示与复制的都是打码后的内容；保留 30 天。</div>
    <el-input :model-value="aiInputContent" type="textarea" :rows="22" readonly />
  </el-dialog>

  <!-- 设为内部项目：先选已有的，没有合适的再新建 -->
  <el-dialog
    :model-value="internalVisible"
    title="设为内部项目"
    width="480px"
    append-to-body
    @update:model-value="(v) => emit('update:internalVisible', v)"
  >
    <el-radio-group
      :model-value="internalSelected"
      class="dev-internal__list"
      @update:model-value="(v) => emit('update:internalSelected', v as number)"
    >
      <el-radio
        v-for="item in internalProjects"
        :key="item.id"
        :value="item.id"
        class="dev-internal__item"
        >{{ item.name }}</el-radio
      >
    </el-radio-group>
    <el-empty
      v-if="!internalProjects.length"
      description="还没有内部项目，下面直接新建"
      :image-size="60"
    />
    <div class="dev-internal__new">
      <el-input
        :model-value="internalNewName"
        placeholder="新建内部项目（选了上面的就不填）"
        clearable
        @update:model-value="(v) => emit('update:internalNewName', v)"
      />
    </div>
    <template #footer>
      <el-button @click="emit('update:internalVisible', false)">取消</el-button>
      <el-button type="primary" @click="emit('submitInternal')">确定</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
/**
 * 仓库抽屉的两个附属弹窗（从 DevRepositoryDrawer.vue 机械抽出，结构与类名原样搬）：
 * 「发给模型的完整内容（已打码）」只读预览、「设为内部项目」选择或新建。状态与提交由父组件持有。
 */
defineOptions({ name: 'DevRepositoryDialogs' })

defineProps<{
  aiInputVisible: boolean
  aiInputContent: string
  internalVisible: boolean
  internalProjects: { id: number; name: string }[]
  internalSelected?: number
  internalNewName: string
}>()
const emit = defineEmits<{
  'update:aiInputVisible': [v: boolean]
  'update:internalVisible': [v: boolean]
  'update:internalSelected': [v?: number]
  'update:internalNewName': [v: string]
  submitInternal: []
}>()
</script>

<style scoped lang="scss">
@use './drawer.scss';
</style>
