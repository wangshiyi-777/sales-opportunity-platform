<script lang="ts" setup>
/**
 * 空状态：一句话 + 一个可选按钮（界面优化方案 规则 9）。
 *
 * 用法：
 *   <EmptyState description="还没有商机" action-text="新建商机" @action="openForm" />
 *   <EmptyState description="没有查询到数据" />
 *
 * 不传 action-text 时只显示 el-empty 的文案，等价于原来的 <el-empty :image-size="80" />。
 */
defineOptions({ name: 'EmptyState' })

const props = withDefaults(
  defineProps<{
    /** 说明文案（一句话） */
    description?: string
    /** 行动按钮文字；为空则不渲染按钮 */
    actionText?: string
    /** 行动按钮图标（Element 图标名） */
    actionIcon?: string
    /** 图片尺寸，默认 80 */
    imageSize?: number
  }>(),
  {
    description: '暂无数据',
    actionText: '',
    actionIcon: '',
    imageSize: 80
  }
)

const emits = defineEmits<{ (e: 'action'): void }>()
</script>

<template>
  <div class="channel-empty">
    <el-empty :description="props.description" :image-size="props.imageSize">
      <slot>
        <el-button v-if="props.actionText" type="primary" @click="emits('action')">
          <Icon v-if="props.actionIcon" :icon="props.actionIcon" class="mr-4px" />
          {{ props.actionText }}
        </el-button>
      </slot>
    </el-empty>
  </div>
</template>

<style lang="scss" scoped>
.channel-empty {
  padding: 8px 0;
}
</style>
