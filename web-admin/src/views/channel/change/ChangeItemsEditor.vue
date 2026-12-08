<!--
  变更明细编辑器（七期 A-13 从 ChangeForm 拆出）

  为什么单拆一个文件：ChangeForm 把 12 个表单字段 + 明细可编辑表格塞在一个抽屉里，
  模板早过了 200 行。这里只负责「明细表」这一段：加一行、填四格、删一行，
  字段校验仍由父抽屉在提交前统一把关，所以这里不做任何请求。
-->
<template>
  <div class="change-items">
    <div class="change-items__head">
      <span class="change-items__title">
        <ChIcon name="layers" :size="13" />
        变更明细
      </span>
      <span class="change-items__hint">至少 1 条，动作与功能名必填</span>
      <ChBadge :tone="items.length ? 'cobalt' : 'amber'" icon="dot" class="change-items__badge">
        {{ items.length }} 条
      </ChBadge>
      <button type="button" class="change-items__add" @click="addItem">
        <ChIcon name="plus" :size="12" />
        新增明细
      </button>
    </div>
    <el-table :data="items" class="change-items__table">
      <el-table-column label="动作" width="112">
        <template #default="{ row }">
          <el-select v-model="row.action" placeholder="动作" size="small" class="!w-full">
            <el-option
              v-for="dict in getStrDictOptions(DICT_TYPE.CHANNEL_CHANGE_ITEM_ACTION)"
              :key="dict.value"
              :label="dict.label"
              :value="dict.value"
            />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="功能名称" min-width="150">
        <template #default="{ row }">
          <el-input v-model="row.name" placeholder="变更后功能名称" size="small" />
        </template>
      </el-table-column>
      <el-table-column label="变更范围描述" min-width="180">
        <template #default="{ row }">
          <el-input v-model="row.description" size="small" />
        </template>
      </el-table-column>
      <el-table-column label="验收标准" min-width="150">
        <template #default="{ row }">
          <el-input v-model="row.acceptanceCriteria" size="small" />
        </template>
      </el-table-column>
      <el-table-column label="人天增减" width="128">
        <template #default="{ row }">
          <el-input-number
            v-model="row.estimatedDaysDelta"
            size="small"
            controls-position="right"
            class="!w-full"
          />
        </template>
      </el-table-column>
      <el-table-column label="" width="56" align="center">
        <template #default="{ $index }">
          <button
            type="button"
            class="change-items__remove"
            title="删掉这一条"
            @click="removeItem($index)"
          >
            <ChIcon name="close" :size="13" />
          </button>
        </template>
      </el-table-column>
      <template #empty>
        <div class="change-items__empty">还没有明细，点右上「新增明细」加第一条</div>
      </template>
    </el-table>
  </div>
</template>

<script setup lang="ts">
import { getStrDictOptions, DICT_TYPE } from '@/utils/dict'
import type { ChangeItemRequest } from '@/api/channel/change'
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'

defineOptions({ name: 'ChannelChangeItemsEditor' })

/** 父抽屉直接改这个数组里的行字段，所以用 v-model 双向绑定整份明细 */
const items = defineModel<ChangeItemRequest[]>({ required: true })

const addItem = () => {
  items.value = [...items.value, { action: 'add', name: '' }]
}

/** 用整份替换而不是原地 splice：父抽屉那份数组也能立刻看到少了一条 */
const removeItem = (index: number) => {
  items.value = items.value.filter((_, i) => i !== index)
}
</script>

<style lang="scss" scoped>
.change-items {
  margin-top: 2px;
}

.change-items__head {
  display: flex;
  gap: 8px;
  align-items: center;
  padding: 2px 0 8px;
}

.change-items__title {
  display: flex;
  gap: 6px;
  align-items: center;
  font-size: 12px;
  font-weight: 500;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
  letter-spacing: 0.3px;
}

.change-items__hint {
  font-size: 11.5px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
}

.change-items__badge {
  margin-left: auto;
}

.change-items__add {
  display: inline-flex;
  gap: 4px;
  align-items: center;
  height: 24px;
  padding: 0 10px;
  font-size: 12px;
  color: var(--ap-cobalt, var(--el-color-primary));
  cursor: pointer;
  background: var(--ap-cobalt-bg, var(--el-color-primary-light-9));
  border: 0.5px solid var(--ap-cobalt-bd, var(--el-color-primary-light-7));
  border-radius: 999px;
}

.change-items__table {
  border-radius: 10px;
}

.change-items__remove {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 22px;
  height: 22px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
  cursor: pointer;
  background: transparent;
  border: 0.5px solid transparent;
  border-radius: 999px;

  &:hover {
    color: var(--ap-ruby, var(--el-color-danger));
    background: var(--ap-ruby-bg, var(--el-color-danger-light-9));
    border-color: var(--ap-ruby-bd, var(--el-color-danger-light-7));
  }
}

.change-items__empty {
  padding: 14px 0;
  font-size: 12px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
}

/* 老版：新增按钮退回原来的朴素样式，不改变老版表格观感 */
html[data-ui-edition='classic'] .change-items__add {
  color: var(--el-color-primary);
  background: transparent;
  border-color: var(--el-color-primary-light-5);
}
</style>
