<template>
  <Drawer
    :model-value="providerVisible"
    :title="providerDrawerTitle"
    width="780px"
    @update:model-value="(v) => emit('update:providerVisible', v)"
  >
    <template v-if="provider">
      <div class="provider-head">
        <div class="provider-head__main">
          <div class="provider-head__name">{{ provider.name }}</div>
          <div class="provider-head__meta">
            <el-tag size="small">{{ platformLabel(provider.platform) }}</el-tag>
            <el-tag size="small" :type="provider.status === 1 ? 'success' : 'info'">{{
              provider.status === 1 ? '启用' : '停用'
            }}</el-tag>
            <span class="hint">{{ provider.apiUrl || '平台默认' }}</span>
          </div>
        </div>
        <el-button v-hasPermi="['channel:ai-provider:update']" @click="openConfig(provider)">
          编辑配置
        </el-button>
      </div>

      <div class="provider-models">
        <div class="provider-models__head">
          <span class="provider-models__title">已添加模型（{{ providerModels.length }}）</span>
          <div class="flex items-center gap-8px">
            <el-button
              v-hasPermi="['channel:ai-provider:update']"
              @click="emit('openAddModel', provider.id)"
            >
              <Icon icon="ep:download" class="mr-5px" /> 添加模型
            </el-button>
            <el-button
              type="primary"
              v-hasPermi="['channel:ai-provider:update']"
              @click="openManualModel(provider.id)"
            >
              <Icon icon="ep:plus" class="mr-5px" /> 手动新增
            </el-button>
          </div>
        </div>

        <el-table v-loading="modelLoading" :data="providerModels" :stripe="true">
          <el-table-column label="名称" prop="name" min-width="140" show-overflow-tooltip />
          <el-table-column label="模型标识" prop="code" min-width="150" show-overflow-tooltip />
          <el-table-column label="能力" min-width="170">
            <template #default="{ row }">
              <template v-if="modelRowTags(row).length">
                <el-tag
                  v-for="t in modelRowTags(row)"
                  :key="t.text"
                  size="small"
                  :type="t.tone"
                  class="mr-4px mb-2px"
                >
                  {{ t.text }}
                </el-tag>
              </template>
              <span v-else class="hint">文本</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="80" align="center">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">{{
                row.status === 1 ? '启用' : '禁用'
              }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="190" align="center" fixed="right">
            <template #default="{ row }">
              <el-button
                link
                type="primary"
                v-hasPermi="['channel:ai-provider:update']"
                @click="openModel(row)"
              >
                编辑
              </el-button>
              <el-button
                link
                type="primary"
                v-hasPermi="['channel:ai-provider:update']"
                @click="toggleModelStatus(row)"
              >
                {{ row.status === 1 ? '禁用' : '启用' }}
              </el-button>
              <el-button
                link
                type="danger"
                v-hasPermi="['channel:ai-provider:update']"
                @click="removeModel(row)"
              >
                删除
              </el-button>
            </template>
          </el-table-column>
          <template #empty>
            <el-empty
              description="还没有模型，点「添加模型」从该供应商拉取，或手动新增"
              :image-size="80"
            />
          </template>
        </el-table>
      </div>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import type { AiModel } from '@/api/channel/aiprovider'
import { useAiProvider } from './useAiProvider'
import { useAiModels } from './useAiModels'

/**
 * 供应商详情抽屉（从 aiprovider/index.vue 机械抽出）：头部信息、已添加模型表格与行内动作。
 * 数据与动作复用同一份 useAiProvider / useAiModels，与其他抽屉同源。
 */
defineOptions({ name: 'AiProviderDetailDrawer' })

const props = defineProps<{
  providerVisible: boolean
  providerModels: AiModel[]
  modelLoading: boolean
  aiProvider: ReturnType<typeof useAiProvider>
  aiModels: ReturnType<typeof useAiModels>
}>()
const emit = defineEmits<{ 'update:providerVisible': [v: boolean]; openAddModel: [id?: number] }>()

const { provider, providerDrawerTitle, platformLabel, openConfig } = props.aiProvider
const { modelRowTags, openModel, openManualModel, toggleModelStatus, removeModel } = props.aiModels
</script>

<style scoped>
.provider-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 12px;
  margin-bottom: 16px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.provider-head__main {
  min-width: 0;
}

.provider-head__name {
  font-size: 16px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.provider-head__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  margin-top: 8px;
}

.provider-models__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 10px;
}

.provider-models__title {
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-regular);
}

.hint {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
</style>
