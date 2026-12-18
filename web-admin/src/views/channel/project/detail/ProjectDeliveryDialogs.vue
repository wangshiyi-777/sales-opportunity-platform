<template>
  <!-- 登记 -->
  <el-dialog v-model="model.createVisible" title="登记交付事项" width="640px" append-to-body>
    <el-form label-position="top">
      <div class="deliv__common">
        <el-form-item label="派给谁" class="deliv__common-item">
          <UserSelect v-model="model.assigneeId" placeholder="研发或实施" />
        </el-form-item>
        <el-form-item label="挂哪个里程碑" class="deliv__common-item">
          <el-select v-model="model.milestoneId" clearable placeholder="不挂则不参与交期预警">
            <el-option v-for="m in milestones" :key="m.id" :label="m.name" :value="m.id!" />
          </el-select>
        </el-form-item>
        <el-form-item label="期望完成日" class="deliv__common-item">
          <el-date-picker
            v-model="model.dueDate"
            type="date"
            value-format="YYYY-MM-DD"
            class="!w-full"
          />
        </el-form-item>
      </div>
      <el-form-item v-for="(row, index) in model.draft" :key="index" :label="`第 ${index + 1} 条`">
        <div class="deliv__draft">
          <el-select v-model="row.kind" class="deliv__draft-kind">
            <el-option
              v-for="(label, key) in DELIVERY_KIND_LABELS"
              :key="key"
              :label="label"
              :value="key"
            />
          </el-select>
          <el-input v-model="row.title" placeholder="一句话说清要改什么" />
          <el-input-number
            v-model="row.estimatedManDays"
            :min="0"
            :step="0.5"
            :precision="2"
            :controls="false"
            class="deliv__draft-days"
          />
          <el-button
            link
            type="danger"
            :disabled="model.draft.length === 1"
            @click="model.draft.splice(index, 1)"
            >删</el-button
          >
        </div>
      </el-form-item>
      <el-button link type="primary" @click="emit('addDraft')">+ 再加一条</el-button>
      <div class="deliv__hint">
        「新增功能」和累计超预算 15% 的「沟通微调」会自动锁为待拍板，研发不能直接开工。
      </div>
    </el-form>
    <template #footer>
      <el-button @click="model.createVisible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="emit('submitCreate')">登记</el-button>
    </template>
  </el-dialog>

  <!-- 出口 A：选已有的正式变更单 -->
  <el-dialog v-model="model.changeVisible" title="算正式变更（加钱）" width="480px" append-to-body>
    <el-form label-position="top">
      <el-form-item label="挂到哪个变更单">
        <el-select
          v-model="model.pickedChangeId"
          filterable
          placeholder="选一张变更单"
          class="!w-full"
        >
          <el-option
            v-for="c in changes"
            :key="c.id"
            :label="`${c.title}（${changeStatusText(c.status)}）`"
            :value="c.id!"
          />
        </el-select>
        <div class="deliv__hint">
          变更单在项目「交付 → 变更」里建。没有合适的，先去建一张再回来。
        </div>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="model.changeVisible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="emit('submitChangeGate')">确定</el-button>
    </template>
  </el-dialog>

  <!-- 客户回复 -->
  <el-dialog
    v-model="model.replyVisible"
    title="客户同步清单（已脱敏）"
    width="560px"
    append-to-body
  >
    <div class="deliv__hint">已去掉内部人天、成本、赠送标记和谁写的 Bug，可直接复制发微信群。</div>
    <el-input :model-value="replyText" type="textarea" :rows="12" readonly />
    <template #footer>
      <el-button @click="model.replyVisible = false">关闭</el-button>
      <el-button type="primary" @click="emit('copyReply')">复制</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { DELIVERY_KIND_LABELS } from '@/api/channel/deliveryitem'
import type { Acceptance } from '@/api/channel/acceptance'
import UserSelect from '../../components/UserSelect.vue'

/**
 * 交付修改 / 任务池底部的三个弹出框（登记 / 转为正式变更 / 客户回复）。
 * 状态与提交动作全部由父组件 ProjectDeliveryItemPanel 持有，这里只按原样渲染并转交动作。
 */
defineOptions({ name: 'ProjectDeliveryDialogs' })

defineProps<{
  milestones: Acceptance[]
  saving: boolean
  changes: { id?: number; title: string; status: string }[]
  /** 当前正在编辑的客户回复文本（父组件持有，只读展示） */
  replyText: string
}>()

const emit = defineEmits<{
  addDraft: []
  submitCreate: []
  submitChangeGate: []
  copyReply: []
}>()

type DeliveryDraft = { kind: string; title: string; estimatedManDays: number }
const model = defineModel<{
  createVisible: boolean
  changeVisible: boolean
  replyVisible: boolean
  assigneeId?: number
  milestoneId?: number
  dueDate?: string
  draft: DeliveryDraft[]
  pickedChangeId?: number
}>({
  default: () => ({ createVisible: false, changeVisible: false, replyVisible: false, draft: [] })
})

const CHANGE_STATUS: Record<string, string> = {
  draft: '草稿',
  assessing: '评估中',
  pending_confirmation: '待确认',
  confirmed: '已确认',
  implemented: '已实施'
}
const changeStatusText = (status: string) => CHANGE_STATUS[status] ?? status
</script>

<style scoped>
.deliv__draft {
  display: flex;
  gap: 6px;
  align-items: center;
  width: 100%;
}

.deliv__draft-kind {
  width: 120px;
}

.deliv__draft-days {
  width: 90px;
}

.deliv__common {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(160px, 1fr));
  gap: 8px;
}

.deliv__common-item :deep(.el-form-item__label) {
  font-size: 12px;
}

.deliv__hint {
  margin-top: 8px;
  font-size: 12px;
  color: var(--ch-ink-3);
}
</style>
