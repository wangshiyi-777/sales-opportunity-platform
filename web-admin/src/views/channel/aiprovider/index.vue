<template>
  <ContentWrap>
    <!-- 接入配置：供应商卡片墙 + 已接入列表 -->
    <div class="toolbar">
      <span class="hint"
        >点卡片接入常见厂商；已接入的卡片会打勾，点它查看供应商详情。密钥加密存储。</span
      >
      <el-input v-model="presetSearch" class="!w-260px" clearable placeholder="搜索厂商名称 / 域名">
        <template #prefix><Icon icon="ep:search" /></template>
      </el-input>
    </div>

    <div v-for="group in presetGroups" :key="group.key" class="preset-group">
      <div class="preset-group__title">{{ group.label }}</div>
      <div class="preset-grid">
        <button
          v-for="item in group.items"
          :key="item.key"
          type="button"
          class="preset-card"
          :class="{ 'is-connected': !!configForPreset(item) }"
          @click="onPresetCard(item)"
        >
          <span class="preset-card__logo" :style="{ background: brandOf(item.key).color }">
            {{ brandOf(item.key).short }}
          </span>
          <span class="preset-card__body">
            <span class="preset-card__name">{{ item.label }}</span>
            <span class="preset-card__domain">{{ presetDomain(item) }}</span>
          </span>
          <Icon v-if="configForPreset(item)" icon="ep:check" class="preset-card__check" />
        </button>
      </div>
    </div>
    <el-empty v-if="!presetGroups.length" description="没有匹配的厂商" :image-size="80" />

    <div class="preset-group">
      <div class="preset-group__title">已接入</div>
      <el-table
        v-loading="configLoading"
        :data="configs"
        :stripe="true"
        class="clickable-rows"
        @row-click="openProviderDetail"
      >
        <el-table-column label="名称" prop="name" min-width="140" />
        <el-table-column label="平台" width="130">
          <template #default="{ row }">{{ platformLabel(row.platform) }}</template>
        </el-table-column>
        <el-table-column label="接口地址" prop="apiUrl" min-width="200" show-overflow-tooltip>
          <template #default="{ row }">{{ row.apiUrl || '平台默认' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">{{
              row.status === 1 ? '启用' : '停用'
            }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="220" align="center">
          <template #default="{ row }">
            <el-button
              link
              type="primary"
              v-hasPermi="['channel:ai-provider:update']"
              @click.stop="openConfig(row)"
            >
              编辑
            </el-button>
            <el-button
              link
              type="primary"
              v-hasPermi="['channel:ai-provider:update']"
              @click.stop="openAddModel(row.id)"
            >
              拉取模型
            </el-button>
            <el-button
              link
              type="danger"
              v-hasPermi="['channel:ai-provider:update']"
              @click.stop="removeConfig(row)"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="还没有接入配置，点上面的卡片开始" :image-size="80" />
        </template>
      </el-table>
    </div>
  </ContentWrap>

  <!-- 供应商详情抽屉 -->
  <AiProviderDetailDrawer
    v-model:provider-visible="providerVisible"
    :provider-models="providerModels"
    :model-loading="modelLoading"
    :ai-provider="aiProvider"
    :ai-models="aiModels"
    @open-add-model="openAddModel"
  />

  <!-- 接入配置抽屉 -->
  <AiProviderConfigDrawer v-model:config-visible="configVisible" :ai-provider="aiProvider" />

  <!-- 模型抽屉 + 添加模型弹窗 -->
  <AiProviderModelDrawer
    v-model:model-visible="modelVisible"
    v-model:add-visible="addVisible"
    :configs="configs"
    :ai-models="aiModels"
  />
</template>

<script setup lang="ts">
import {
  AI_PLATFORMS,
  AiProviderApi,
  MODEL_TYPES,
  PROVIDER_PRESETS
} from '@/api/channel/aiprovider'
import { useAiProvider } from './useAiProvider'
import { useAiModels } from './useAiModels'
import AiProviderDetailDrawer from './AiProviderDetailDrawer.vue'
import AiProviderConfigDrawer from './AiProviderConfigDrawer.vue'
import AiProviderModelDrawer from './AiProviderModelDrawer.vue'

defineOptions({ name: 'ChannelAiProvider' })

const message = useMessage()

// 供应商详情 / 接入配置 / 模型抽屉的状态统一由 useAiProvider / useAiModels 持有

// ==================== 模型 ====================

const providerModels = computed(() =>
  models.value.filter((m) => m.apiConfigId === providerId.value)
)

const aiProvider = useAiProvider(message)
const aiModels = useAiModels({
  message,
  configs: aiProvider.configs,
  providerId: aiProvider.providerId,
  providerModels,
  formatContext: aiProvider.formatContext
})
const { models, modelLoading, modelVisible, addVisible, openAddModel } = aiModels
const {
  configs,
  configLoading,
  configVisible,
  presetSearch,
  brandOf,
  presetDomain,
  configForPreset,
  presetGroups,
  platformLabel,
  openConfig,
  onPresetCard,
  removeConfig,
  providerVisible,
  providerId,
  openProviderDetail
} = aiProvider
void aiProvider.provider

onMounted(async () => {
  await Promise.all([aiProvider.loadConfigs(), aiModels.loadModels(), aiModels.loadPresets()])
})
</script>

<style scoped>
.hint {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.preset-group {
  margin-bottom: 18px;
}

.preset-group__title {
  margin-bottom: 8px;
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-regular);
}

.preset-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(210px, 1fr));
  gap: 10px;
}

.preset-card {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  font: inherit;
  text-align: left;
  cursor: pointer;
  background: transparent;
  border: 0;
  border-bottom: 1px solid var(--el-border-color-lighter);
  border-radius: 0;
  transition: background-color 0.2s;
}

.preset-card:hover {
  background: var(--el-fill-color-light);
}

.preset-card.is-connected {
  background: var(--el-color-primary-light-9);
}

.preset-card__logo {
  display: flex;
  flex: 0 0 34px;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  font-size: 12px;
  font-weight: 600;
  color: #fff;
  border-radius: 50%;
}

.preset-card__body {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
}

.preset-card__name {
  overflow: hidden;
  font-size: 14px;
  color: var(--el-text-color-primary);
  white-space: nowrap;
  text-overflow: ellipsis;
}

.preset-card__domain {
  overflow: hidden;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  white-space: nowrap;
  text-overflow: ellipsis;
}

.preset-card__check {
  font-size: 16px;
  color: var(--el-color-primary);
}

.clickable-rows :deep(.el-table__row) {
  cursor: pointer;
}
</style>
