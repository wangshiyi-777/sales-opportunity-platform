<template>
  <!--
    交付事项行内快改：
    - 责任人：单元格显示名字，鼠标移上去浮出「改」，点开变搜索框，选中即保存；
    - 截止日：点击变日期选择，改完即存；
    - 只有派单权（db-create）才进编辑态；没权限的人看到的就是纯文字，连铅笔都不出。
  -->
  <div class="quick" @click.stop>
    <el-select
      v-if="editing === 'assignee'"
      ref="assigneeRef"
      v-model="draftAssignee"
      filterable
      remote
      clearable
      :remote-method="searchUsers"
      placeholder="输入姓名找人"
      size="small"
      class="quick__select"
      @change="commitAssignee"
      @visible-change="(open: boolean) => !open && (editing = '')"
    >
      <el-option v-for="user in users" :key="user.id" :label="user.nickname" :value="user.id!" />
    </el-select>

    <template v-else>
      <span
        class="quick__text"
        :class="{ 'is-empty': !assigneeName, 'is-editable': editable }"
        @click="editable && startAssignee()"
      >
        {{ assigneeName || '未派单' }}
        <Icon v-if="editable" icon="ep:edit-pen" class="quick__pen" />
      </span>
    </template>

    <el-date-picker
      v-if="editing === 'due'"
      v-model="draftDue"
      type="date"
      size="small"
      value-format="YYYY-MM-DD"
      placeholder="选截止日"
      class="quick__date"
      @change="commitDue"
    />
    <span
      v-else
      class="quick__due"
      :class="{ 'is-empty': !due, 'is-late': late, 'is-editable': editable }"
      @click="editable && startDue()"
    >
      {{ due || '不限期' }}
      <Icon v-if="editable && late" icon="ep:edit-pen" class="quick__pen" />
    </span>
  </div>
</template>

<script setup lang="ts">
import { Icon } from '@/components/Icon'
import { getSimpleUserListByNickname } from '@/api/system/user'
import { DeliveryItemApi, DeliveryItem } from '@/api/channel/deliveryitem'

defineOptions({ name: 'DeliveryQuickEdit' })

const props = defineProps<{
  item: DeliveryItem
  /** 有派单权才允许改责任人与截止日 */
  editable: boolean
  overdueDays?: number
}>()

const emit = defineEmits<{
  (
    e: 'saved',
    payload: { id: number; assigneeUserId?: number | null; dueDate?: string | null }
  ): void
}>()

const editing = ref<'' | 'assignee' | 'due'>('')
const draftAssignee = ref<number>()
const draftDue = ref<string>()
const users = ref<{ id?: number; nickname: string }[]>([])
const assigneeRef = ref()

/** 本地补的名字优先：刚改完父组件还没刷新时也不能闪回旧名字 */
const localName = ref<string | null>(null)
const assigneeName = computed(() => localName.value ?? props.item.assignee_name ?? '')
const due = computed(() => (props.item.due_date ? String(props.item.due_date).slice(0, 10) : ''))
const late = computed(() => Number(props.overdueDays ?? 0) > 0)

/**
 * 找人用现有用户接口（与登记抽屉里的 UserSelect 同一数据源）。
 * 默认先给 20 个常用的人，输入再远程搜。
 */
const searchUsers = async (keyword: string) => {
  try {
    // 按昵称模糊搜：先给空关键字拿常用名单，输入后再缩
    const list = await getSimpleUserListByNickname(keyword ?? '')
    users.value = (list ?? [])
      .slice(0, 20)
      .map((user) => ({ id: user.id, nickname: user.nickname ?? '' }))
  } catch {
    users.value = []
  }
}

const startAssignee = async () => {
  if (!props.editable) return
  draftAssignee.value = props.item.assignee_user_id ?? undefined
  editing.value = 'assignee'
  await searchUsers('')
  nextTick(() => assigneeRef.value?.focus?.())
}

const startDue = () => {
  if (!props.editable) return
  draftDue.value = due.value || undefined
  editing.value = 'due'
}

const commitAssignee = async (value?: number) => {
  editing.value = ''
  try {
    await DeliveryItemApi.assign({ id: props.item.id, assigneeUserId: value ?? null })
    const name = users.value.find((user) => user.id === value)?.nickname
    localName.value = value ? (name ?? '') : ''
    emit('saved', { id: props.item.id, assigneeUserId: value ?? null })
  } catch {
    // 失败由请求层弹原因；值回到原样
  }
}

const commitDue = async (value?: string) => {
  editing.value = ''
  try {
    await DeliveryItemApi.assign({ id: props.item.id, dueDate: value || null })
    emit('saved', { id: props.item.id, dueDate: value || null })
  } catch {
    // 同上
  }
}
</script>

<style scoped lang="scss">
.quick {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.quick__text,
.quick__due {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  font-size: 12px;
  color: var(--el-text-color-regular);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;

  &.is-empty {
    color: var(--el-text-color-placeholder);
  }

  &.is-late {
    color: var(--el-color-danger);
  }

  &.is-editable {
    cursor: text;
    border-radius: 3px;

    &:hover {
      background: var(--el-fill-color-light);
    }

    &:hover .quick__pen {
      opacity: 1;
    }
  }
}

.quick__pen {
  opacity: 0;
  color: var(--el-text-color-placeholder);
  transition: opacity 0.12s ease;
}

.quick__select {
  width: 150px;
}

.quick__date {
  width: 130px !important;
}
</style>
