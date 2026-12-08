<template>
  <!--
    E-70：看板行内换负责人。
    项目名右上角一枚「负责人」小标签，点开选人，选完立刻存：
    只发「换谁 + 版本号」三件事，不夹带名称 / 合同 / 日期，所以不会误改别的字段；
    别人刚好也改过就报「有人刚改过这一单」，请刷新再试，而不是悄悄盖掉。
  -->
  <el-popover
    v-if="writable"
    v-model:visible="visible"
    placement="bottom-start"
    :width="220"
    trigger="click"
    popper-class="board-owner__pop"
  >
    <template #reference>
      <button type="button" class="board-owner" :class="{ 'is-empty': !row.ownerName }" @click.stop="toggle">
        <span class="board-owner__label">负责人</span>
        <span class="board-owner__name">{{ row.ownerName || '未指定' }}</span>
      </button>
    </template>
    <div class="board-owner__panel">
      <div class="board-owner__tip">选一个人接这个项目</div>
      <el-select
        v-model="picked"
        size="small"
        filterable
        placeholder="按姓名找"
        :loading="usersLoading"
        class="board-owner__select"
        @change="submit"
      >
        <el-option
          v-for="user in users.filter((item) => item.id !== row.projectOwnerUserId)"
          :key="user.id"
          :label="user.nickname"
          :value="user.id"
        />
      </el-select>
      <div class="board-owner__note">换人后「我的项目」会同步变，并留一条变更记录</div>
    </div>
  </el-popover>
  <span v-else class="board-owner board-owner--ro">{{ row.ownerName || '未指定' }}</span>
</template>

<script setup lang="ts">
import * as UserApi from '@/api/system/user'
import { ProjectApi, type ProjectBoardRow } from '@/api/channel/project'
import { ElMessage } from 'element-plus'

defineOptions({ name: 'BoardOwnerPicker' })

const props = defineProps<{
  row: ProjectBoardRow
  writable: boolean
}>()

const emit = defineEmits<{ (e: 'changed', ownerName: string, lockVersion?: number | null): void }>()

const visible = ref(false)
const picked = ref<number>()
const saving = ref(false)
const usersLoading = ref(false)
const users = ref<{ id: number; nickname: string }[]>([])

const toggle = async () => {
  visible.value = !visible.value
  if (visible.value && !users.value.length) {
    usersLoading.value = true
    try {
      const list = await UserApi.getSimpleUserList()
      users.value = (list ?? []).map((item) => ({
        id: Number(item.id),
        nickname: String(item.nickname ?? item.id)
      }))
    } finally {
      usersLoading.value = false
    }
  }
}

const submit = async () => {
  if (!picked.value || saving.value) return
  saving.value = true
  try {
    const lockVersion = await ProjectApi.changeOwner(props.row.opportunityId, picked.value, props.row.lockVersion)
    const name = users.value.find((item) => item.id === picked.value)?.nickname ?? ''
    emit('changed', name, lockVersion)
    ElMessage.success(`负责人已换成「${name}」`)
    visible.value = false
    picked.value = undefined
  } catch {
    // 版本冲突与权限问题由请求层给出统一提示
  } finally {
    saving.value = false
  }
}
</script>

<style scoped lang="scss">
.board-owner {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  max-width: 180px;
  padding: 0 6px;
  height: 20px;
  font-size: 12px;
  color: var(--el-text-color-regular);
  background: var(--el-fill-color-light);
  border: none;
  border-radius: 3px;
  cursor: pointer;

  &:hover {
    color: var(--el-color-primary);
    background: var(--el-color-primary-light-9);
  }

  &--ro {
    cursor: default;
    color: var(--el-text-color-secondary);
  }

  &__label {
    color: var(--el-text-color-placeholder);
  }

  &__name {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &.is-empty &__name {
    color: var(--el-color-warning-dark-2);
  }
}

.board-owner__panel {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.board-owner__tip {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.board-owner__select {
  width: 100%;
}

.board-owner__note {
  font-size: 11px;
  color: var(--el-text-color-placeholder);
  line-height: 1.5;
}
</style>
