<template>
  <!--
    E-53：看板行内「推进到下一阶段」。
    谈单阶段是有序的（新线索 → 接触 → 方案 → 报价 → 谈判），相邻推进不需要写原因；
    到「赢单」是关闭动作、回退是纠错，后端都要求说明，这里先问一句再提交。
    成功只补当前行（阶段文字与四格条），不重拉整表。
  -->
  <span class="adv" @click.stop>
    <el-button
      v-if="next"
      link
      type="primary"
      size="small"
      class="adv__btn"
      :title="`推进到「${next.label}」`"
      :loading="busy"
      @click="advance"
    >
      推进到{{ next.label }}
    </el-button>
    <span v-else-if="row.stage === 'negotiation'" class="adv__muted">已到谈判，下一步是赢单</span>
    <span v-else-if="row.stage === 'won' && !row.projectCount" class="adv__muted">赢单后去立项</span>
  </span>
</template>

<script setup lang="ts">
import { ElMessage, ElMessageBox } from 'element-plus'
import { OpportunityApi } from '@/api/channel/opportunity'
import type { ProjectBoardRow } from '@/api/channel/project'

defineOptions({ name: 'BoardStageAdvance' })

const props = defineProps<{
  row: ProjectBoardRow
  /** 行级许可：canWriteCommercial === true 才允许推进 */
  writable: boolean
}>()

const emit = defineEmits<{
  (e: 'advanced', payload: { stage: string; label: string }): void
}>()

/** 与后端 ACTIVE_STAGES 同序；赢单单独作为「关闭」动作 */
const STAGES = [
  { value: 'new', label: '新线索' },
  { value: 'discovery', label: '接触中' },
  { value: 'proposal', label: '方案中' },
  { value: 'quotation', label: '报价中' },
  { value: 'negotiation', label: '谈判中' }
]

const busy = ref(false)

const next = computed(() => {
  if (!props.writable) return null
  const index = STAGES.findIndex((item) => item.value === props.row.stage)
  if (index < 0 || index >= STAGES.length - 1) return null
  return STAGES[index + 1]
})

const advance = async () => {
  if (!next.value || busy.value) return
  busy.value = true
  try {
    await OpportunityApi.changeStage({
      id: props.row.opportunityId,
      lockVersion: Number(props.row.lockVersion ?? 0),
      status: next.value.value
    })
    emit('advanced', { stage: next.value.value, label: next.value.label })
  } catch (error) {
    // 后端对「跳过中间阶段 / 回退需说明原因」会直接拒绝：把原因带回给用户，不吞掉
    const text = (error as { msg?: string; message?: string })?.msg ?? (error as Error)?.message ?? ''
    if (text.includes('原因')) {
      const { value } = await ElMessageBox.prompt('这次推进需要写一句原因（时间线会记下）', '补充原因', {
        inputValue: '',
        inputPlaceholder: '如：对方主动约了下一轮方案评审'
      }).catch(() => ({ value: '' }))
      if (value && value.trim()) {
        await OpportunityApi.changeStage({
          id: props.row.opportunityId,
          lockVersion: Number(props.row.lockVersion ?? 0),
          status: next.value.value,
          reason: value.trim()
        })
        emit('advanced', { stage: next.value.value, label: next.value.label })
      }
      return
    }
    ElMessage.error(text || '没推进成功，稍后再试')
  } finally {
    busy.value = false
  }
}
</script>

<style scoped lang="scss">
.adv {
  display: inline-flex;
  align-items: center;
}

.adv__btn {
  font-size: 12px;
  padding: 0;
}

.adv__muted {
  font-size: 12px;
  color: var(--el-text-color-placeholder);
}
</style>
