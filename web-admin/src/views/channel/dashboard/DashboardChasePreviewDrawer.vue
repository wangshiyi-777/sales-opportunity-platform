<template>
  <!--
    E-35：批量催办清单的预览抽屉。
    左边可切换范围（只看逾期 / 含开票未收），右边是拼好的一段话，可直接改再复制。
    抽屉只读不改数据：改的只是这段待发出去的文本。
  -->
  <el-drawer v-model="visible" title="合并催办清单" size="520px" append-to-body>
    <div class="cp">
      <div class="cp__scope">
        <span class="cp__label">范围</span>
        <el-radio-group v-model="scope" size="small" @change="emit('reload', scope)">
          <el-radio-button value="overdue">只看逾期</el-radio-button>
          <el-radio-button value="all">含开票未收</el-radio-button>
        </el-radio-group>
        <span class="cp__hint">共 {{ count }} 笔 · {{ channelCount }} 个渠道</span>
      </div>
      <div v-if="loading" class="cp__loading">正在按这单的实数生成…</div>
      <el-input
        v-else
        v-model="text"
        type="textarea"
        :rows="18"
        class="cp__text"
        placeholder="清单会出现在这里：可以随手补一句再发"
      />
      <div class="cp__tip">发出去之前核对一遍金额与项目名；复制后请自己粘贴到微信，不会自动外发。</div>
    </div>
    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
      <el-button type="primary" :disabled="loading || !text.trim()" @click="copy">复制</el-button>
    </template>
  </el-drawer>
</template>

<script setup lang="ts">
defineOptions({ name: 'DashboardChasePreviewDrawer' })

const visible = ref(false)
const loading = ref(false)
const text = ref('')
const scope = ref<'overdue' | 'all'>('overdue')
const count = ref(0)
const channelCount = ref(0)

const emit = defineEmits<{
  (e: 'reload', scope: 'overdue' | 'all'): void
}>()

/** 父组件算好文案后调它：打开抽屉并填入 */
const open = (payload: { text: string; count: number; channelCount: number; scope: 'overdue' | 'all' }) => {
  text.value = payload.text
  count.value = payload.count
  channelCount.value = payload.channelCount
  scope.value = payload.scope
  loading.value = false
  visible.value = true
}

const setLoading = (value: boolean) => {
  loading.value = value
}

const copy = async () => {
  const content = text.value
  try {
    await navigator.clipboard.writeText(content)
  } catch {
    const area = document.createElement('textarea')
    area.value = content
    area.style.position = 'fixed'
    area.style.opacity = '0'
    document.body.appendChild(area)
    area.select()
    document.execCommand('copy')
    document.body.removeChild(area)
  }
  visible.value = false
}

defineExpose({ open, setLoading })
</script>

<style scoped lang="scss">
.cp {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.cp__scope {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.cp__label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.cp__hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.cp__loading {
  padding: 24px 0;
  text-align: center;
  font-size: 13px;
  color: var(--el-text-color-placeholder);
}

.cp__text :deep(.el-textarea__inner) {
  font-size: 13px;
  line-height: 1.7;
}

.cp__tip {
  font-size: 12px;
  color: var(--el-text-color-placeholder);
}
</style>
