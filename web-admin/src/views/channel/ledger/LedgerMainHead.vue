<template>
  <!-- 头 -->
  <div class="main-head">
    <div class="main-head__title">
      <!-- 只有一个渠道时，渠道列表收成这里的一个下拉 -->
      <el-select
        v-if="!hasMultipleChannels"
        :model-value="selectedId"
        size="small"
        class="main-head__picker"
        @change="(v) => emit('select', v as number)"
      >
        <el-option
          v-for="item in channels"
          :key="item.channelPartyId ?? 0"
          :label="item.channelName ?? ''"
          :value="item.channelPartyId ?? 0"
        />
      </el-select>
      <b v-else>{{ current.channelName }}</b>
      <!-- 健康度说明（为什么是这个等级）收进标签的悬停里，不占正文 -->
      <span v-if="health" class="main-head__health">
        <el-tag size="small" :type="partyHealthLevel(health.level).type">
          健康度{{ partyHealthLevel(health.level).label }} {{ health.score }}
        </el-tag>
        <el-tooltip
          :content="healthReason ? `健康度这样算：${healthReason}` : '健康度综合压价、回款速度、当前欠款与承诺兑现率计算'"
          placement="top"
        >
          <span class="main-head__help" aria-label="健康度怎么算">?</span>
        </el-tooltip>
      </span>
      <span v-if="parentName" class="main-head__parent">上级：{{ parentName }}</span>
    </div>
    <div class="main-head__actions">
      <el-dropdown trigger="click" @command="(c) => emit('collectionCommand', c)">
        <el-button size="small"> 催款 <Icon icon="ep:arrow-down" class="ml-4px" /> </el-button>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item v-if="canCollectionLog" command="log">
              <Icon icon="ep:phone" class="mr-4px" /> 记催款
            </el-dropdown-item>
            <el-dropdown-item v-if="canCollectionPack" command="pack">
              生成催款材料包
            </el-dropdown-item>
            <el-dropdown-item v-if="canStatement" command="statement">
              <Icon icon="ep:document" class="mr-4px" /> 生成对账单
            </el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
      <el-button
        size="small"
        type="primary"
        v-hasPermi="['channel:debt:create']"
        @click="emit('openRepay')"
      >
        <Icon icon="ep:money" class="mr-4px" /> 登记还款
      </el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { Icon } from '@/components/Icon'
import { partyHealthLevel } from '@/api/channel/partyhealth'

/**
 * 渠道账正文头部（从 ledger/index.vue 机械抽出，结构与类名原样搬）：
 * 渠道名 / 单渠道下拉、健康度标签与说明、催款下拉、登记还款。动作通过 emit 交回父组件。
 */
defineOptions({ name: 'LedgerMainHead' })

defineProps<{
  hasMultipleChannels: boolean
  selectedId?: number
  channels: any[]
  current: any
  health?: any
  healthReason: string
  healthLevelLabel: string
  parentName: string
  canCollectionLog: boolean
  canCollectionPack: boolean
  canStatement: boolean
}>()
const emit = defineEmits<{
  select: [channelPartyId?: number]
  collectionCommand: [command: string]
  openRepay: []
}>()
</script>

<style scoped lang="scss">
.main-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;

  &__title {
    display: flex;
    align-items: center;
    gap: 10px;

    b {
      font-size: 18px;
    }
  }

  &__picker {
    width: 220px;
  }

  &__parent {
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }

  &__health {
    display: inline-flex;
    gap: 4px;
    align-items: center;
  }

  &__help {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 15px;
    height: 15px;
    font-size: 11px;
    color: var(--el-text-color-secondary);
    cursor: help;
    border: 1px solid var(--el-border-color);
    border-radius: 50%;
  }

  &__actions {
    display: flex;
    gap: 8px;
  }
}
</style>
