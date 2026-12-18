<template>
  <!--
    E-40：新建商机「必填体检」。
    不弹长提示，只在表单顶部给一张四项清单：渠道 / 预算 / 预计签约日 / 客户联系方式的准备度，
    缺哪项写清「为什么要有」，点一下就滚到那个字段。全部具备时缩成一行绿字。
  -->
  <div class="mcheck" :class="{ 'is-ok': !missing.length }">
    <div class="mcheck__head">
      <span class="mcheck__title">{{
        missing.length
          ? `还差 ${missing.length} 项，补全后新单进入可推进状态`
          : '四项都齐了，可以直接建单'
      }}</span>
      <span class="mcheck__hint">只提示不拦你保存</span>
    </div>
    <div v-if="missing.length" class="mcheck__list">
      <button
        v-for="item in missing"
        :key="item.key"
        type="button"
        class="mcheck__item"
        :title="item.why"
        @click="emit('focus', item.key)"
      >
        <span class="mcheck__dot"></span>
        <span class="mcheck__label">{{ item.label }}</span>
        <span class="mcheck__why">{{ item.why }}</span>
      </button>
    </div>
  </div>
</template>

<script setup lang="ts">
defineOptions({ name: 'OpportunityReadinessCheck' })

const props = defineProps<{
  channelPartyId?: number | null
  customerBudget?: string | number | null
  expectedSignDate?: string | null
  /** 有没有登记最终客户联系人（新单里可能还没有） */
  hasCustomerContact?: boolean
  /** 是否只在新建时显示（编辑时数据早就有了，不必再提示） */
  createOnly?: boolean
}>()

const emit = defineEmits<{ (e: 'focus', field: 'channel' | 'budget' | 'date' | 'contact'): void }>()

const missing = computed(() => {
  const list: { key: 'channel' | 'budget' | 'date' | 'contact'; label: string; why: string }[] = []
  if (!props.channelPartyId) {
    list.push({
      key: 'channel',
      label: '主渠道',
      why: '没有渠道，后面的结算价和回款都归不到渠道账上'
    })
  }
  if (props.customerBudget == null || String(props.customerBudget).trim() === '') {
    list.push({ key: 'budget', label: '客户预算', why: '预算给了才知道这单能谈多大' })
  }
  if (!props.expectedSignDate) {
    list.push({
      key: 'date',
      label: '预计签约日',
      why: '有了签约日，看板才能算出这单什么时候该催签'
    })
  }
  if (!props.hasCustomerContact) {
    list.push({
      key: 'contact',
      label: '最终客户联系人',
      why: '交付与催款都要找人，没留到最后只能在现场问'
    })
  }
  return list
})
</script>

<style scoped lang="scss">
.mcheck {
  margin-bottom: 12px;
  padding: 8px 10px;
  font-size: 12px;
  border: 1px solid var(--el-color-warning-light-5);
  border-radius: 6px;
  background: var(--el-color-warning-light-9);

  &.is-ok {
    border-color: var(--el-color-success-light-7);
    background: var(--el-color-success-light-9);
  }
}

.mcheck__head {
  display: flex;
  align-items: baseline;
  gap: 8px;
}

.mcheck__title {
  color: var(--el-color-warning-dark-2);
  font-weight: 500;
}

.is-ok .mcheck__title {
  color: var(--el-color-success);
}

.mcheck__hint {
  color: var(--el-text-color-secondary);
}

.mcheck__list {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 6px;
}

.mcheck__item {
  display: inline-flex;
  align-items: baseline;
  gap: 6px;
  padding: 4px 8px;
  text-align: left;
  background: var(--el-bg-color);
  border: 1px dashed var(--el-color-warning-light-5);
  border-radius: 4px;
  cursor: pointer;

  &:hover {
    border-color: var(--el-color-primary-light-5);
  }
}

.mcheck__dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--el-color-warning);
}

.mcheck__label {
  font-size: 12px;
  color: var(--el-text-color-primary);
}

.mcheck__why {
  font-size: 11px;
  color: var(--el-text-color-secondary);
}
</style>
