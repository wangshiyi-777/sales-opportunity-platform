<template>
  <!--
    E-74：锁定金额快照。
    对内说「大概还欠 300 万」，对渠道要的是一句能对得上的话：
    「截至 2026-12-08 10:20，华东电信还欠 302.40 万元（逾期 42.00 万元）」。
    点一下就把这句复制走，时点、口径都带上，谁问都是同一个数。
  -->
  <el-popover placement="bottom-end" :width="300" trigger="click" v-model:visible="visible">
    <template #reference>
      <el-button plain size="small" title="把「截至此刻还欠多少」拼成一句话，方便对外沟通">
        <Icon icon="ep:stopwatch" class="mr-4px" /> 锁定金额
      </el-button>
    </template>
    <div class="snap">
      <div class="snap__title">对外沟通口径</div>
      <div class="snap__text">{{ sentence }}</div>
      <div class="snap__hint"
        >括号里是其中已经逾期、要先讲清楚的那一部分；复制后这串数字和时点就固定住了。</div
      >
      <el-button type="primary" size="small" class="snap__btn" :loading="copying" @click="copy"
        >复制这句话</el-button
      >
    </div>
  </el-popover>
</template>

<script setup lang="ts">
import { ElMessage } from 'element-plus'
import { formatAmount, formatDateTime } from '../components/useChannelFormat'

defineOptions({ name: 'DebtSnapshotLock' })

const props = defineProps<{
  /** 当前范围的名字：渠道名或「全部渠道」 */
  scopeName: string
  /** 当前范围还欠合计 */
  outstanding: number
  /** 其中已逾期 */
  overdue?: number
  /** 数据加载完成时间，作为「截至」的时点 */
  loadedAt?: string | null
}>()

const visible = ref(false)
const copying = ref(false)
/** 打开面板那一刻的时点就冻住，边看边变会让人怀疑数字 */
const frozenAt = ref<string>('')

watch(visible, (open) => {
  if (open) frozenAt.value = props.loadedAt || new Date().toISOString()
})

const when = computed(() => {
  const text = formatDateTime(frozenAt.value)
  return text || formatDateTime(new Date().toISOString())
})

const sentence = computed(() => {
  const base = `截至 ${when.value}，${props.scopeName}还欠 ${formatAmount(props.outstanding)}`
  const overdue = Number(props.overdue ?? 0)
  return overdue > 0 ? `${base}（其中逾期 ${formatAmount(overdue)}）` : base
})

const copy = async () => {
  copying.value = true
  try {
    await navigator.clipboard.writeText(sentence.value)
    ElMessage.success('已复制，可直接发给渠道对账')
    visible.value = false
  } catch {
    // HTTP 站点没有 clipboard 权限：退回临时 textarea
    const area = document.createElement('textarea')
    area.value = sentence.value
    area.style.position = 'fixed'
    area.style.opacity = '0'
    document.body.appendChild(area)
    area.select()
    const ok = document.execCommand('copy')
    document.body.removeChild(area)
    ElMessage[ok ? 'success' : 'warning'](
      ok ? '已复制这句话' : '浏览器不给复制权限，请手动画选复制'
    )
  } finally {
    copying.value = false
  }
}
</script>

<style scoped lang="scss">
.snap__title {
  margin-bottom: 6px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.snap__text {
  padding: 8px 10px;
  font-size: 13px;
  line-height: 1.6;
  color: var(--el-text-color-primary);
  background: var(--el-fill-color-light);
  border-radius: 6px;
  word-break: break-all;
}

.snap__hint {
  margin-top: 6px;
  font-size: 11px;
  color: var(--el-text-color-placeholder);
  line-height: 1.5;
}

.snap__btn {
  width: 100%;
  margin-top: 8px;
}
</style>
