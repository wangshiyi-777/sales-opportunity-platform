<template>
  <!--
    整页拖入时的引导浮层：克制的虚线框 + 一句「松手会怎样」，不铺满颜色。
    只在真拖文件进来时出现，鼠标划过去不会触发。
  -->
  <Teleport to="body">
    <transition name="drop">
      <div v-if="active" class="dropzone" aria-live="polite">
        <div class="dropzone__panel">
          <Icon icon="ep:upload-filled" :size="28" class="dropzone__icon" />
          <div class="dropzone__title">松手，自动读文件拆成待确认记录</div>
          <div class="dropzone__desc">
            支持合同 Word / PDF、Excel 清单、微信聊天截图、现场照片；拆出的每一条都要你点「确认入库」才写进账本
          </div>
          <div v-if="count > 0" class="dropzone__count">
            这次 {{ count }} 个文件<span v-if="count > maxFiles">，只处理前 {{ maxFiles }} 个</span>
          </div>
        </div>
      </div>
    </transition>
  </Teleport>
</template>

<script setup lang="ts">
import { Icon } from '@/components/Icon'

defineOptions({ name: 'ProjectDropOverlay' })

withDefaults(defineProps<{ active: boolean; count?: number; maxFiles?: number }>(), {
  count: 0,
  maxFiles: 5
})
</script>

<style scoped>
.dropzone {
  position: fixed;
  inset: 0;
  z-index: 2500;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 32px;
  background: var(--el-mask-color);
}

.dropzone__panel {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  width: min(520px, 100%);
  padding: 36px 28px;
  text-align: center;
  background: var(--el-bg-color);
  border: 1px dashed var(--el-color-primary);
  border-radius: 10px;
}

.dropzone__icon {
  color: var(--el-color-primary);
}

.dropzone__title {
  font-size: 15px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.dropzone__desc {
  font-size: 13px;
  line-height: 1.7;
  color: var(--el-text-color-secondary);
}

.dropzone__count {
  margin-top: 4px;
  font-size: 12px;
  color: var(--el-color-primary);
}

.drop-enter-active,
.drop-leave-active {
  transition: opacity 0.14s ease;
}

.drop-enter-from,
.drop-leave-to {
  opacity: 0;
}
</style>
