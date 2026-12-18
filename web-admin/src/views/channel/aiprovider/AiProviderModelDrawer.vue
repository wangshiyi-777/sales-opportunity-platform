<template>
  <Drawer
    :model-value="modelVisible"
    :title="modelDrawerTitle"
    width="600px"
    @update:model-value="(v) => emit('update:modelVisible', v)"
  >
    <el-form :model="modelForm" label-width="110px">
      <el-form-item label="名称" required><el-input v-model="modelForm.name" /></el-form-item>
      <el-form-item label="模型标识" required
        ><el-input v-model="modelForm.code" placeholder="如 deepseek-chat"
      /></el-form-item>
      <el-form-item label="接入配置" required>
        <el-select v-model="modelForm.apiConfigId" class="!w-full">
          <el-option v-for="item in configs" :key="item.id!" :label="item.name" :value="item.id!" />
        </el-select>
      </el-form-item>
      <el-form-item label="类型" required>
        <el-select v-model="modelForm.modelType" class="!w-full">
          <el-option
            v-for="item in MODEL_TYPES"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </el-select>
      </el-form-item>
      <!-- 能力摘要：只读，帮用户一眼看懂这个模型能干嘛 -->
      <el-form-item label="能力">
        <div class="cap-summary">
          <template v-if="modelCapabilityTags.length">
            <el-tag v-for="t in modelCapabilityTags" :key="t.text" size="small" :type="t.tone">
              {{ t.text }}
            </el-tag>
          </template>
          <el-tag v-else size="small" type="info">文本</el-tag>
        </div>
      </el-form-item>
      <el-form-item label="设为默认"><el-switch v-model="modelForm.defaultModel" /></el-form-item>
      <el-form-item label="状态">
        <el-switch v-model="modelForm.status" :active-value="1" :inactive-value="0" />
      </el-form-item>

      <el-collapse v-model="modelAdvancedOpen" class="adv-collapse">
        <el-collapse-item name="adv" title="高级设置">
          <el-form-item label="能力预设">
            <el-select v-model="modelForm.capabilityPresetCode" clearable class="!w-full">
              <el-option
                v-for="p in presets"
                :key="p.code"
                :label="p.name || p.code"
                :value="p.code"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="上下文窗口">
            <el-input v-model.number="modelForm.contextWindow" placeholder="token 数，可留空" />
          </el-form-item>
          <el-form-item label="结构化输出">
            <div class="flex items-center gap-2 w-full">
              <el-select v-model="modelForm.structuredOutputLevel" class="!w-full">
                <el-option label="json_schema（原生约束，最稳）" value="json_schema" />
                <el-option label="json_object（只保证是 JSON 对象）" value="json_object" />
                <el-option label="prompt_only（仅靠提示词，默认）" value="prompt_only" />
              </el-select>
              <el-button :loading="probing" @click="probeStructured">测一下</el-button>
            </div>
            <div class="hint">
              后台分析智能体交结构化结果时用哪一档。不确定就点「测一下」，会从严到松试一遍并写回。
            </div>
            <div v-if="probeDetail" class="hint">{{ probeDetail }}</div>
          </el-form-item>
          <el-form-item label="最大并发">
            <el-input v-model.number="modelForm.maxConcurrency" />
          </el-form-item>
          <el-form-item label="多模态输入">
            <div class="flex items-center gap-2 w-full">
              <el-select
                v-model="modelForm.multimodalInputTypes"
                multiple
                clearable
                class="!w-full"
                placeholder="可留空；对话模型才可配置。选 image 即视为支持视觉"
                @change="onMultimodalTypesChange"
              >
                <el-option label="图片 image" value="image" />
                <el-option label="视频 video" value="video" />
                <el-option label="音频 audio" value="audio" />
                <el-option label="文件 file" value="file" />
              </el-select>
              <el-button :loading="probingVision" :disabled="!modelForm.id" @click="probeVision">
                探测看图
              </el-button>
            </div>
            <div class="hint">
              支持视觉由是否选「图片」决定，不用单独设；保存后可点「探测看图」自动识别。
            </div>
          </el-form-item>
          <el-form-item
            v-for="type in modelForm.multimodalInputTypes"
            :key="type"
            :label="`${typeLabel(type)}传输方式`"
          >
            <el-radio-group :model-value="transportOf(type)" @change="(v) => setTransport(type, v)">
              <el-radio value="base64">base64（服务端读文件发送，推荐）</el-radio>
              <el-radio value="url">url（把地址给模型，要求模型方能访问）</el-radio>
            </el-radio-group>
          </el-form-item>
          <div v-if="modelForm.multimodalInputTypes?.length" class="form-hint">
            图片走 image、PDF 合同走 file；发送方式默认 base64 最稳；url
            只有模型方能访问你的文件地址时才可用；单文件上限 10MB。
          </div>
          <el-form-item label="支持思考"
            ><el-switch v-model="modelForm.supportReasoning"
          /></el-form-item>
          <el-form-item v-if="modelForm.supportReasoning" label="思考等级">
            <el-select
              v-model="modelForm.reasoningEffortLevels"
              multiple
              filterable
              allow-create
              default-first-option
              class="!w-full"
              placeholder="如 low / medium / high，回车添加"
            />
          </el-form-item>
          <el-form-item label="说明"
            ><el-input v-model="modelForm.description" type="textarea" :rows="2"
          /></el-form-item>
        </el-collapse-item>
      </el-collapse>
    </el-form>
    <template #footer>
      <el-button @click="emit('update:modelVisible', false)">取消</el-button>
      <el-button type="primary" :loading="saving" @click="saveModel">保存</el-button>
    </template>
  </Drawer>

  <Dialog
    :model-value="addVisible"
    :title="addDrawerTitle"
    width="720px"
    @update:model-value="(v) => emit('update:addVisible', v)"
  >
    <div class="add-toolbar">
      <el-select v-model="addConfigId" class="!w-220px" @change="loadRemoteForAdd">
        <el-option v-for="c in configs" :key="c.id!" :label="c.name" :value="c.id!" />
      </el-select>
      <el-input v-model="addSearch" class="!w-220px" clearable placeholder="搜索模型名 / 标识">
        <template #prefix><Icon icon="ep:search" /></template>
      </el-input>
      <el-button :loading="addLoading" @click="loadRemoteForAdd">
        <Icon icon="ep:refresh" class="mr-5px" /> 刷新
      </el-button>
      <div class="flex-1"></div>
      <el-button @click="openManualModel(addConfigId)">
        <Icon icon="ep:plus" class="mr-5px" /> 手动新增
      </el-button>
    </div>

    <el-table :data="addFilteredModels" v-loading="addLoading" max-height="440">
      <el-table-column label="模型" min-width="240">
        <template #default="{ row }">
          <div class="add-model-name">{{ addModelTitle(row) }}</div>
          <div class="add-model-code">{{ row.id }}</div>
        </template>
      </el-table-column>
      <el-table-column label="能力" min-width="200">
        <template #default="{ row }">
          <template v-if="capabilityTags(row).length">
            <el-tag
              v-for="t in capabilityTags(row)"
              :key="t.text"
              size="small"
              :type="t.tone"
              class="mr-4px mb-2px"
            >
              {{ t.text }}
            </el-tag>
          </template>
          <span v-else class="hint">—</span>
        </template>
      </el-table-column>
      <el-table-column label="" width="100" align="center">
        <template #default="{ row }">
          <el-tag v-if="existingModel(addConfigId!, row.id)" size="small" type="success"
            >已添加</el-tag
          >
          <el-button
            v-else
            link
            type="primary"
            v-hasPermi="['channel:ai-provider:update']"
            @click="addRemoteModel(row)"
          >
            添加
          </el-button>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty
          :description="addLoading ? '正在拉取…' : '该供应商没有返回可用模型'"
          :image-size="80"
        />
      </template>
    </el-table>
  </Dialog>
</template>

<script setup lang="ts">
import { MODEL_TYPES, type ApiConfig } from '@/api/channel/aiprovider'
import { useAiModels } from './useAiModels'

/**
 * 模型抽屉 + 添加模型弹窗（从 aiprovider/index.vue 机械抽出）：模型表单（能力、多模态、推理、探测）
 * 与「拉取远端模型 → 挑选添加」弹窗。状态与动作沿用 useAiModels，表单字段与提示零改动。
 */
defineOptions({ name: 'AiProviderModelDrawer' })

const props = defineProps<{
  modelVisible: boolean
  addVisible: boolean
  configs: ApiConfig[]
  aiModels: ReturnType<typeof useAiModels>
}>()
const emit = defineEmits<{
  'update:modelVisible': [v: boolean]
  'update:addVisible': [v: boolean]
}>()

const {
  modelForm,
  modelDrawerTitle,
  modelAdvancedOpen,
  capabilityTags,
  modelCapabilityTags,
  typeLabel,
  transportOf,
  setTransport,
  onMultimodalTypesChange,
  probing,
  probeDetail,
  probeStructured,
  probingVision,
  probeVision,
  saveModel,
  saving,
  addDrawerTitle,
  addConfigId,
  addLoading,
  addSearch,
  addFilteredModels,
  addModelTitle,
  existingModel,
  addRemoteModel,
  loadRemoteForAdd,
  openManualModel,
  presets
} = props.aiModels
</script>

<style scoped>
.adv-collapse {
  margin: 8px 0;
  border-top: 1px solid var(--el-border-color-lighter);
}

.adv-collapse :deep(.el-collapse-item__header) {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.form-hint {
  margin-top: 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.form-hint {
  padding-left: 110px;
  margin: -6px 0 14px;
  font-size: 13px;
  line-height: 1.5;
  color: var(--el-text-color-secondary);
}

.cap-summary {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
  min-height: 24px;
}

.add-toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  margin-bottom: 12px;
}

.add-model-name {
  font-size: 14px;
  color: var(--el-text-color-primary);
}

.add-model-code {
  font-family: monospace;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.hint {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
</style>
