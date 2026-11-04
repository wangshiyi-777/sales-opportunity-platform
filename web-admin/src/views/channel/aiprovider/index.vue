<template>
  <ContentWrap>
    <el-tabs v-model="activeTab">
      <!-- 接入配置 -->
      <el-tab-pane label="接入配置" name="config">
        <div class="mb-8px flex items-center justify-between">
          <span class="hint">管理 AI 服务接入（API Key、地址、协议、代理）。密钥加密存储。</span>
          <el-button
            type="primary"
            plain
            v-hasPermi="['channel:ai-provider:update']"
            @click="openConfig()"
          >
            <Icon icon="ep:plus" class="mr-5px" /> 新增接入配置
          </el-button>
        </div>
        <el-table v-loading="configLoading" :data="configs" :stripe="true">
          <el-table-column label="名称" prop="name" min-width="140" />
          <el-table-column label="平台" width="140">
            <template #default="{ row }">{{ platformLabel(row.platform) }}</template>
          </el-table-column>
          <el-table-column label="接口地址" prop="apiUrl" min-width="200" show-overflow-tooltip>
            <template #default="{ row }">{{ row.apiUrl || '平台默认' }}</template>
          </el-table-column>
          <el-table-column label="密钥" width="90" align="center">
            <template #default="{ row }">
              <el-tag size="small" :type="row.apiKey ? 'success' : 'info'">{{
                row.apiKey ? '已配置' : '未配置'
              }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="90" align="center">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">{{
                row.status === 1 ? '启用' : '停用'
              }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="220" align="center" fixed="right">
            <template #default="{ row }">
              <el-button
                link
                type="primary"
                v-hasPermi="['channel:ai-provider:update']"
                @click="fetchRemote(row)"
              >
                拉取模型
              </el-button>
              <el-button
                link
                type="primary"
                v-hasPermi="['channel:ai-provider:update']"
                @click="openConfig(row)"
              >
                编辑
              </el-button>
              <el-button
                link
                type="danger"
                v-hasPermi="['channel:ai-provider:update']"
                @click="removeConfig(row)"
              >
                删除
              </el-button>
            </template>
          </el-table-column>
          <template #empty><el-empty description="还没有接入配置" :image-size="80" /></template>
        </el-table>
      </el-tab-pane>

      <!-- 模型 -->
      <el-tab-pane label="模型" name="model">
        <div class="mb-8px flex items-center justify-between">
          <span class="hint">配置可用模型：协议、能力预设、多模态、思考等级、上下文窗口。</span>
          <el-button
            type="primary"
            plain
            v-hasPermi="['channel:ai-provider:update']"
            @click="openModel()"
          >
            <Icon icon="ep:plus" class="mr-5px" /> 新增模型
          </el-button>
        </div>
        <el-table v-loading="modelLoading" :data="models" :stripe="true">
          <el-table-column label="名称" prop="name" min-width="140" />
          <el-table-column label="模型标识" prop="code" min-width="160" />
          <el-table-column label="类型" width="100">
            <template #default="{ row }">{{ modelTypeLabel(row.modelType) }}</template>
          </el-table-column>
          <el-table-column label="接入配置" width="140">
            <template #default="{ row }">{{ configName(row.apiConfigId) }}</template>
          </el-table-column>
          <el-table-column label="能力" min-width="180">
            <template #default="{ row }">
              <el-tag v-if="row.supportVision" size="small" class="mr-4px">视觉</el-tag>
              <el-tag v-if="row.supportReasoning" size="small" type="warning" class="mr-4px"
                >思考</el-tag
              >
              <el-tag v-if="row.capabilityPresetCode" size="small" type="info">{{
                row.capabilityPresetCode
              }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="默认" width="70" align="center">
            <template #default="{ row }">
              <el-tag v-if="row.defaultModel" size="small" type="success">默认</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="90" align="center">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">{{
                row.status === 1 ? '启用' : '停用'
              }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="140" align="center" fixed="right">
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
                type="danger"
                v-hasPermi="['channel:ai-provider:update']"
                @click="removeModel(row)"
              >
                删除
              </el-button>
            </template>
          </el-table-column>
          <template #empty><el-empty description="还没有模型" :image-size="80" /></template>
        </el-table>
      </el-tab-pane>
    </el-tabs>
  </ContentWrap>

  <!-- 接入配置弹窗 -->
  <Drawer v-model="configVisible" title="接入配置" width="560px">
    <el-form :model="configForm" label-width="110px">
      <el-form-item label="名称" required><el-input v-model="configForm.name" /></el-form-item>
      <el-form-item label="供应商预设">
        <el-select
          v-model="configPresetKey"
          clearable
          class="!w-full"
          placeholder="选常见供应商，自动填平台与接口地址"
          @change="onPresetChange"
        >
          <el-option
            v-for="item in PROVIDER_PRESETS"
            :key="item.key"
            :label="item.label"
            :value="item.key"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="平台" required>
        <el-select v-model="configForm.platform" class="!w-full">
          <el-option
            v-for="item in AI_PLATFORMS"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="接口地址">
        <el-input
          v-model="configForm.apiUrl"
          placeholder="留空用平台默认；OpenAI 兼容填到域名即可"
        />
      </el-form-item>
      <el-form-item label="API Key">
        <el-input v-model="configForm.apiKey" placeholder="留空表示不修改" show-password />
      </el-form-item>
      <el-form-item label="文本协议">
        <el-input
          v-model="configForm.textProtocol"
          placeholder="如 openai_chat / openai_responses，留空用默认"
        />
      </el-form-item>
      <el-form-item label="OpenAI 补 /v1">
        <el-switch v-model="configForm.autoAppendV1Path" />
      </el-form-item>
      <el-form-item label="代理类型">
        <el-select v-model="configForm.proxyType" clearable class="!w-full" placeholder="不启用">
          <el-option label="HTTP" value="http" />
          <el-option label="SOCKS5" value="socks5" />
        </el-select>
      </el-form-item>
      <template v-if="configForm.proxyType">
        <el-form-item label="代理主机"><el-input v-model="configForm.proxyHost" /></el-form-item>
        <el-form-item label="代理端口"
          ><el-input v-model.number="configForm.proxyPort"
        /></el-form-item>
        <el-form-item label="代理用户名"
          ><el-input v-model="configForm.proxyUsername"
        /></el-form-item>
        <el-form-item label="代理密码">
          <el-input v-model="configForm.proxyPassword" show-password />
        </el-form-item>
      </template>
      <el-form-item label="状态">
        <el-switch v-model="configForm.status" :active-value="1" :inactive-value="0" />
      </el-form-item>
      <el-form-item label="备注"><el-input v-model="configForm.remark" /></el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="configVisible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="saveConfig">保存</el-button>
    </template>
  </Drawer>

  <!-- 模型弹窗 -->
  <Drawer v-model="modelVisible" title="模型" width="600px">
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
      <el-form-item label="能力预设">
        <el-select v-model="modelForm.capabilityPresetCode" clearable class="!w-full">
          <el-option v-for="p in presets" :key="p.code" :label="p.name || p.code" :value="p.code" />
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
        <div class="hint">支持视觉由是否选「图片」决定，不用单独设；保存后可点「探测看图」自动识别。</div>
      </el-form-item>
      <el-form-item v-for="type in modelForm.multimodalInputTypes" :key="type" :label="`${typeLabel(type)}传输方式`">
        <el-checkbox-group v-model="(modelForm.multimodalInputTransports || {})[type]">
          <el-checkbox label="url">URL</el-checkbox>
          <el-checkbox label="base64">Base64</el-checkbox>
        </el-checkbox-group>
      </el-form-item>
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
      <el-form-item label="设为默认"><el-switch v-model="modelForm.defaultModel" /></el-form-item>
      <el-form-item label="状态">
        <el-switch v-model="modelForm.status" :active-value="1" :inactive-value="0" />
      </el-form-item>
      <el-form-item label="说明"
        ><el-input v-model="modelForm.description" type="textarea" :rows="2"
      /></el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="modelVisible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="saveModel">保存</el-button>
    </template>
  </Drawer>

  <!-- 远端模型 -->
  <Dialog v-model="remoteVisible" title="远端可用模型（点击可带入新建模型）" width="620px">
    <el-table :data="remoteModels" v-loading="remoteLoading" max-height="420">
      <el-table-column label="模型 ID" prop="id" min-width="180" show-overflow-tooltip />
      <el-table-column label="类型" width="90">
        <template #default="{ row }">{{ modelTypeLabel(row.modelType) }}</template>
      </el-table-column>
      <el-table-column label="能力" min-width="150">
        <template #default="{ row }">
          <template v-if="row.inputModalities?.length">
            <el-tag
              v-for="m in row.inputModalities"
              :key="m"
              size="small"
              class="mr-4px mb-2px"
              >{{ m }}</el-tag
            >
          </template>
          <span v-else>—</span>
        </template>
      </el-table-column>
      <el-table-column label="上下文" width="100" align="right">
        <template #default="{ row }">{{ formatContextWindow(row.contextWindow) }}</template>
      </el-table-column>
      <el-table-column label="" width="80" align="center">
        <template #default="{ row }">
          <el-button link type="primary" @click="useRemote(row)">带入</el-button>
        </template>
      </el-table-column>
    </el-table>
  </Dialog>
</template>

<script setup lang="ts">
import {
  AiModel,
  AI_PLATFORMS,
  AiProviderApi,
  ApiConfig,
  MODEL_TYPES,
  PROVIDER_PRESETS,
  RemoteModel
} from '@/api/channel/aiprovider'

defineOptions({ name: 'ChannelAiProvider' })

const message = useMessage()
const activeTab = ref<'config' | 'model'>('config')
const saving = ref(false)

const configs = ref<ApiConfig[]>([])
const configLoading = ref(false)
const configVisible = ref(false)
const configForm = reactive<ApiConfig>({ name: '', platform: 'openai_compatible', status: 1 })
/** 当前选中的供应商预设（仅作填表辅助，不落库） */
const configPresetKey = ref<string>('')

/** 选中预设后自动填平台 / 接口地址 / 文本协议，用户仍可手改 */
const onPresetChange = (key?: string) => {
  const preset = PROVIDER_PRESETS.find((p) => p.key === key)
  if (!preset) return
  configForm.platform = preset.platform
  if (preset.baseUrl !== undefined) configForm.apiUrl = preset.baseUrl
  configForm.textProtocol = preset.protocol ?? ''
  if (preset.autoAppendV1Path !== undefined) configForm.autoAppendV1Path = preset.autoAppendV1Path
}

const models = ref<AiModel[]>([])
const modelLoading = ref(false)
const modelVisible = ref(false)
const presets = ref<any[]>([])
const modelForm = reactive<AiModel>({
  name: '',
  code: '',
  modelType: 1,
  status: 1,
  maxConcurrency: 5,
  structuredOutputLevel: 'prompt_only'
})

/** 结构化输出探测 */
const probing = ref(false)
const probeDetail = ref('')
const probeStructured = async () => {
  if (!modelForm.id) {
    message.warning('请先保存模型，再点「测一下」')
    return
  }
  probing.value = true
  try {
    const res = await AiProviderApi.modelProbeStructuredOutput(modelForm.id)
    modelForm.structuredOutputLevel = res.level
    probeDetail.value = `${res.level}：${res.detail || ''}`
    message.success(`探测结果：${res.level}`)
  } finally {
    probing.value = false
  }
}

/** 看图能力探测（仅编辑已有模型可用） */
const probingVision = ref(false)
const probeVision = async () => {
  if (!modelForm.id) {
    message.warning('请先保存模型，再点「探测看图」')
    return
  }
  probingVision.value = true
  try {
    const res = await AiProviderApi.modelProbeVision(modelForm.id)
    // 用后端识别到的类型覆盖表单，并同步传输方式与支持视觉
    modelForm.multimodalInputTypes = res.multimodalInputTypes ?? []
    onMultimodalTypesChange()
    message[res.accepted ? 'success' : 'warning'](res.detail || '探测完成')
  } catch {
    // 失败不弹错误框，只做提示
    message.warning('探测失败，请检查接入配置与密钥')
  } finally {
    probingVision.value = false
  }
}

const remoteVisible = ref(false)
const remoteLoading = ref(false)
const remoteModels = ref<RemoteModel[]>([])
let remoteConfigId: number | undefined

const platformLabel = (v?: string) => AI_PLATFORMS.find((p) => p.value === v)?.label ?? v ?? ''
const modelTypeLabel = (v?: number) => MODEL_TYPES.find((m) => m.value === v)?.label ?? '-'
const configName = (id?: number | null) => configs.value.find((c) => c.id === id)?.name ?? '-'
/** 上下文窗口展示：带千分位，无值显示 — */
const formatContextWindow = (v?: number) =>
  v == null ? '—' : v.toLocaleString('en-US')

const loadConfigs = async () => {
  configLoading.value = true
  try {
    configs.value = await AiProviderApi.apiConfigList()
  } finally {
    configLoading.value = false
  }
}

const loadModels = async () => {
  modelLoading.value = true
  try {
    models.value = await AiProviderApi.modelList()
  } finally {
    modelLoading.value = false
  }
}

const loadPresets = async () => {
  try {
    presets.value = await AiProviderApi.presets()
  } catch {
    presets.value = []
  }
}

const openConfig = (row?: ApiConfig) => {
  configPresetKey.value = ''
  Object.assign(configForm, {
    id: row?.id,
    name: row?.name ?? '',
    platform: row?.platform ?? 'openai_compatible',
    apiUrl: row?.apiUrl ?? '',
    apiKey: '',
    textProtocol: row?.textProtocol ?? '',
    autoAppendV1Path: row?.autoAppendV1Path ?? true,
    proxyType: row?.proxyType ?? '',
    proxyHost: row?.proxyHost ?? '',
    proxyPort: row?.proxyPort ?? undefined,
    proxyUsername: row?.proxyUsername ?? '',
    proxyPassword: '',
    status: row?.status ?? 1,
    remark: row?.remark ?? ''
  })
  configVisible.value = true
}

const saveConfig = async () => {
  if (!configForm.name || !configForm.platform) {
    message.warning('请填写名称与平台')
    return
  }
  saving.value = true
  try {
    const data = { ...configForm }
    if (configForm.id) await AiProviderApi.apiConfigUpdate(data)
    else await AiProviderApi.apiConfigCreate(data)
    message.success('已保存')
    configVisible.value = false
    await loadConfigs()
  } finally {
    saving.value = false
  }
}

const removeConfig = async (row: ApiConfig) => {
  await message.dangerConfirm('删除后这条接入配置不可恢复，引用它的模型会失去这个接入配置。', {
    title: `删除接入配置「${row.name}」？`,
    action: '删除'
  })
  await AiProviderApi.apiConfigDelete(row.id!)
  message.success('已删除')
  await loadConfigs()
}

const fetchRemote = async (row: ApiConfig) => {
  remoteConfigId = row.id
  remoteVisible.value = true
  remoteLoading.value = true
  try {
    remoteModels.value = await AiProviderApi.remoteModels(row.id!)
  } catch {
    remoteModels.value = []
    message.warning('拉取失败，请检查地址与密钥')
  } finally {
    remoteLoading.value = false
  }
}

const openModel = (row?: AiModel) => {
  Object.assign(modelForm, {
    id: row?.id,
    name: row?.name ?? '',
    code: row?.code ?? '',
    apiConfigId: row?.apiConfigId ?? remoteConfigId ?? configs.value[0]?.id,
    modelType: row?.modelType ?? 1,
    modelProtocol: row?.modelProtocol ?? '',
    capabilityPresetCode: row?.capabilityPresetCode ?? '',
    contextWindow: row?.contextWindow ?? undefined,
    structuredOutputLevel: row?.structuredOutputLevel ?? 'prompt_only',
    maxConcurrency: row?.maxConcurrency ?? 5,
    supportVision: row?.supportVision ?? false,
    multimodalInputTypes: row?.multimodalInputTypes ?? [],
    multimodalInputTransports: { ...(row?.multimodalInputTransports ?? {}) },
    supportReasoning: row?.supportReasoning ?? false,
    reasoningEffortLevels: row?.reasoningEffortLevels ?? [],
    defaultModel: row?.defaultModel ?? false,
    status: row?.status ?? 1,
    description: row?.description ?? ''
  })
  // 后端要求这两个字段必须是数组/对象，不能为 null
  if (!Array.isArray(modelForm.multimodalInputTypes)) modelForm.multimodalInputTypes = []
  if (!modelForm.multimodalInputTransports || typeof modelForm.multimodalInputTransports !== 'object') {
    modelForm.multimodalInputTransports = {}
  }
  // transports 的 key 必须恰好等于已启用类型：清掉多余的、补上缺的
  const types = modelForm.multimodalInputTypes
  const transports: Record<string, string[]> = {}
  for (const type of types) {
    transports[type] = modelForm.multimodalInputTransports[type]?.length
      ? modelForm.multimodalInputTransports[type]
      : ['base64']
  }
  modelForm.multimodalInputTransports = transports
  modelVisible.value = true
}

const typeLabel = (type: string) =>
  ({ image: '图片', video: '视频', audio: '音频', file: '文件' })[type] ?? type
const onMultimodalTypesChange = () => {
  const types: string[] = modelForm.multimodalInputTypes ?? []
  const transports: Record<string, string[]> = {}
  for (const type of types) {
    transports[type] = modelForm.multimodalInputTransports?.[type]?.length
      ? modelForm.multimodalInputTransports[type]
      : ['base64']
  }
  modelForm.multimodalInputTransports = transports
  modelForm.supportVision = types.includes('image')
}

const useRemote = (row: RemoteModel) => {
  remoteVisible.value = false
  // 输入模态映射到表单可选项（text 忽略）
  const multimodalInputTypes = (row.inputModalities ?? []).filter((m) =>
    ['image', 'video', 'audio', 'file'].includes(m)
  )
  openModel({
    name: row.displayName || row.id,
    code: row.id,
    apiConfigId: remoteConfigId,
    modelType: row.modelType ?? 1,
    modelProtocol: row.modelProtocol ?? '',
    capabilityPresetCode: row.capabilityPresetCode ?? '',
    multimodalInputTypes,
    supportVision: multimodalInputTypes.includes('image'),
    contextWindow: row.contextWindow,
    supportReasoning: row.supportReasoning ?? false,
    reasoningEffortLevels: row.reasoningEfforts ?? []
  } as AiModel)
}

const saveModel = async () => {
  if (!modelForm.name || !modelForm.code || !modelForm.apiConfigId) {
    message.warning('请填写名称、模型标识与接入配置')
    return
  }
  saving.value = true
  try {
    const types: string[] = modelForm.multimodalInputTypes ?? []
    const transports: Record<string, string[]> = {}
    for (const type of types) {
      transports[type] = modelForm.multimodalInputTransports?.[type]?.length
        ? modelForm.multimodalInputTransports[type]
        : ['base64']
    }
    const data = {
      ...modelForm,
      multimodalInputTypes: types,
      multimodalInputTransports: transports,
      supportVision: types.includes('image')
    }
    if (modelForm.id) await AiProviderApi.modelUpdate(data)
    else await AiProviderApi.modelCreate(data)
    message.success('已保存')
    modelVisible.value = false
    await loadModels()
  } finally {
    saving.value = false
  }
}

const removeModel = async (row: AiModel) => {
  await message.dangerConfirm('删除后这个模型不再可用，不可恢复。', {
    title: `删除模型「${row.name}」？`,
    action: '删除'
  })
  await AiProviderApi.modelDelete(row.id!)
  message.success('已删除')
  await loadModels()
}

onMounted(async () => {
  await Promise.all([loadConfigs(), loadModels(), loadPresets()])
})
</script>

<style scoped>
.hint {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
</style>
