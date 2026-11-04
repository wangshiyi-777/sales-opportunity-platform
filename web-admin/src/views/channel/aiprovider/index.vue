<template>
  <ContentWrap>
    <el-tabs v-model="activeTab">
      <!-- 接入配置：供应商卡片墙 -->
      <el-tab-pane label="接入配置" name="config">
        <div class="toolbar">
          <span class="hint"
            >点卡片接入常见厂商；已接入的卡片会打勾，点它可编辑。密钥加密存储。</span
          >
          <el-input
            v-model="presetSearch"
            class="!w-260px"
            clearable
            placeholder="搜索厂商名称 / 域名"
          >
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
          <el-table v-loading="configLoading" :data="configs" :stripe="true">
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
            <el-table-column label="操作" width="200" align="center" fixed="right">
              <template #default="{ row }">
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
                  type="primary"
                  v-hasPermi="['channel:ai-provider:update']"
                  @click="fetchRemote(row)"
                >
                  拉取模型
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
            <template #empty>
              <el-empty description="还没有接入配置，点上面的卡片开始" :image-size="80" />
            </template>
          </el-table>
        </div>
      </el-tab-pane>

      <!-- 模型：全局模型选择器 -->
      <el-tab-pane label="模型" name="model">
        <div class="toolbar">
          <span class="hint">点一行模型即可接入或编辑；也可以直接输入模型 id 新建。</span>
          <div class="flex items-center gap-8px">
            <el-input
              v-model="modelSearch"
              class="!w-260px"
              clearable
              placeholder="搜索模型名 / 标识，或直接输入 id"
            >
              <template #prefix><Icon icon="ep:search" /></template>
            </el-input>
            <el-button :loading="availableLoading" @click="loadAvailable(true)">
              <Icon icon="ep:refresh" class="mr-5px" /> 刷新
            </el-button>
          </div>
        </div>

        <div v-if="modelSearch.trim()" class="mb-10px">
          <el-button link type="primary" @click="openModelFromSearch">
            <Icon icon="ep:plus" class="mr-4px" /> 新建模型「{{ modelSearch.trim() }}」
          </el-button>
        </div>

        <div class="model-picker">
          <div class="model-picker__aside">
            <button
              type="button"
              class="model-provider"
              :class="{ 'is-active': activeConfigId === 'all' }"
              @click="activeConfigId = 'all'"
            >
              <span class="model-provider__logo">全</span>
              <span class="model-provider__name">全部</span>
            </button>
            <button
              v-for="c in configs"
              :key="c.id"
              type="button"
              class="model-provider"
              :class="{ 'is-active': activeConfigId === c.id }"
              @click="activeConfigId = c.id!"
            >
              <span class="model-provider__logo">{{ firstChar(c.name) }}</span>
              <span class="model-provider__name">{{ c.name }}</span>
            </button>
          </div>

          <div v-loading="availableLoading" class="model-picker__main">
            <!-- 默认态：不铺列表，先提示去搜索 / 选供应商 -->
            <div v-if="!shouldPick" class="model-picker__hint">
              <Icon icon="ep:search" class="model-picker__hint-icon" />
              <p>输入模型名 / 标识搜索，或选一个供应商</p>
            </div>
            <template v-else>
              <el-empty
                v-if="!filteredGroups.length"
                :description="
                  modelSearch.trim()
                    ? '没有匹配的模型'
                    : '还没有可接入的模型，先去「接入配置」添加供应商'
                "
                :image-size="80"
              />
              <template v-else>
                <div v-for="g in displayGroups" :key="g.configId" class="model-group">
                  <div class="model-group__head">
                    <span class="model-group__title">{{ g.configName }}</span>
                    <span class="hint">{{ platformLabel(g.platform) }}</span>
                  </div>
                  <div v-if="!g.ok" class="model-group__error">
                    <Icon icon="ep:warning-filled" class="mr-4px" />
                    {{ g.error || '拉取失败，请检查地址与密钥' }}
                  </div>
                  <template v-else>
                    <div
                      v-for="m in g.models"
                      :key="g.configId + ':' + m.id"
                      class="model-row"
                      @click="onModelRow(g, m)"
                    >
                      <span class="model-row__name">{{ modelTitle(m) }}</span>
                      <span class="model-row__code">{{ m.id }}</span>
                      <span class="model-row__tags">
                        <el-tag
                          v-for="t in capabilityTags(m)"
                          :key="t.text"
                          size="small"
                          :type="t.tone"
                        >
                          {{ t.text }}
                        </el-tag>
                      </span>
                      <span class="model-row__side">
                        <template v-if="existingModel(g.configId, m.id)">
                          <el-tag size="small" type="success">已接入</el-tag>
                          <el-button
                            link
                            type="danger"
                            class="ml-6px"
                            v-hasPermi="['channel:ai-provider:update']"
                            @click.stop="removeRemoteModel(g.configId, m.id)"
                          >
                            删除
                          </el-button>
                        </template>
                        <Icon v-else icon="ep:plus" class="model-row__add" />
                      </span>
                    </div>
                    <div v-if="!g.models.length" class="model-group__empty hint">
                      没有匹配的模型
                    </div>
                  </template>
                </div>
                <div v-if="hiddenModelCount > 0" class="model-group__more hint">
                  还有 {{ hiddenModelCount }} 个，输入关键词缩小范围
                </div>
              </template>
            </template>
          </div>
        </div>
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
      <el-form-item label="接口地址">
        <el-input
          v-model="configForm.apiUrl"
          placeholder="留空用平台默认；OpenAI 兼容填到域名即可"
        />
      </el-form-item>
      <el-form-item label="API Key">
        <el-input v-model="configForm.apiKey" placeholder="留空表示不修改" show-password />
      </el-form-item>
      <el-form-item label="状态">
        <el-switch v-model="configForm.status" :active-value="1" :inactive-value="0" />
      </el-form-item>
      <el-form-item label="备注"><el-input v-model="configForm.remark" /></el-form-item>

      <el-collapse v-model="configAdvancedOpen" class="adv-collapse">
        <el-collapse-item name="adv" title="高级设置">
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
        </el-collapse-item>
      </el-collapse>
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
      <!-- 能力摘要：只读，帮用户一眼看懂这个模型能干嘛 -->
      <el-form-item label="能力">
        <div class="cap-summary">
          <template v-if="modelCapabilityTags.length">
            <el-tag
              v-for="t in modelCapabilityTags"
              :key="t.text"
              size="small"
              :type="t.tone"
            >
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
        <template #default="{ row }">{{ formatContext(row.contextWindow) || '—' }}</template>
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
  AvailableModelGroup,
  MODEL_TYPES,
  PROVIDER_GROUPS,
  PROVIDER_PRESETS,
  ProviderPreset,
  RemoteModel
} from '@/api/channel/aiprovider'

defineOptions({ name: 'ChannelAiProvider' })

const message = useMessage()
const activeTab = ref<'config' | 'model'>('config')
const saving = ref(false)

// ==================== 接入配置 ====================

const configs = ref<ApiConfig[]>([])
const configLoading = ref(false)
const configVisible = ref(false)
const configForm = reactive<ApiConfig>({ name: '', platform: 'openai_compatible', status: 1 })
/** 当前选中的供应商预设（仅作填表辅助，不落库） */
const configPresetKey = ref<string>('')
/** 接入配置抽屉「高级设置」折叠块（默认折叠） */
const configAdvancedOpen = ref<string[]>([])

/** 卡片墙搜索：按名称 / 域名过滤 */
const presetSearch = ref('')

/** 自定义接入卡片：不属于任何预设，单独渲染在「本地 / 自定义」组 */
const CUSTOM_PRESET: ProviderPreset = {
  key: '__custom__',
  label: '自定义接入',
  platform: 'openai_compatible',
  group: 'local'
}

/** 品牌色与简称：仅 logo 圆点用品牌色，其余界面一律走 Element 变量 */
const BRAND: Record<string, { short: string; color: string }> = {
  openai: { short: 'OA', color: '#10a37f' },
  moonshot: { short: 'KM', color: '#111827' },
  dashscope: { short: '阿里', color: '#ff6a00' },
  openrouter: { short: 'OR', color: '#6366f1' },
  together: { short: 'TG', color: '#0f6fff' },
  groq: { short: 'GQ', color: '#f55036' },
  xai: { short: 'xAI', color: '#111111' },
  hunyuan: { short: '混元', color: '#0052d9' },
  qianfan: { short: '千帆', color: '#2468f2' },
  zhipu: { short: 'GLM', color: '#3859ff' },
  volcengine: { short: '豆包', color: '#1664ff' },
  siliconflow: { short: '硅基', color: '#6e29f6' },
  deepseek: { short: 'DS', color: '#4d6bfe' },
  newapi: { short: 'NA', color: '#409eff' },
  ollama: { short: 'OL', color: '#333333' },
  anthropic: { short: 'A', color: '#d97757' },
  gemini: { short: 'G', color: '#4285f4' },
  __custom__: { short: '+', color: 'var(--el-color-info)' }
}
const brandOf = (key: string) =>
  BRAND[key] ?? { short: key.slice(0, 2).toUpperCase(), color: 'var(--el-color-primary)' }

/** 地址归一化：去协议、去尾斜杠、小写，便于比对 */
const normalizeUrl = (url?: string | null) =>
  (url ?? '').trim().toLowerCase().replace(/^https?:\/\//, '').replace(/\/+$/, '')

/** 卡片上的域名（去掉协议） */
const presetDomain = (p: ProviderPreset) => {
  if (p.key === '__custom__') return '自填地址'
  if (p.baseUrl) return p.baseUrl.replace(/^https?:\/\//, '')
  return p.platform === 'newapi' ? '自建网关地址' : '平台默认地址'
}

/**
 * 预设是否已接入：优先按接口地址（域名 / 路径）匹配；
 * 预设没有固定地址（如 NewAPI）时，退化为按平台匹配；
 * 最后再退化为名称完全一致。
 */
const configForPreset = (preset: ProviderPreset): ApiConfig | undefined => {
  if (preset.key === '__custom__') return undefined
  if (preset.baseUrl) {
    const target = normalizeUrl(preset.baseUrl)
    const hit = configs.value.find((c) => {
      const u = normalizeUrl(c.apiUrl)
      return !!u && (u === target || u.startsWith(target + '/'))
    })
    if (hit) return hit
  } else {
    const hit = configs.value.find((c) => c.platform === preset.platform)
    if (hit) return hit
  }
  return configs.value.find((c) => c.name === preset.label)
}

const matchesPreset = (p: ProviderPreset) => {
  const q = presetSearch.value.trim().toLowerCase()
  if (!q) return true
  return (
    p.label.toLowerCase().includes(q) ||
    p.key.toLowerCase().includes(q) ||
    presetDomain(p).toLowerCase().includes(q)
  )
}

/** 分组后的卡片墙数据（含自定义卡片） */
const presetGroups = computed(() => {
  const all = [...PROVIDER_PRESETS, CUSTOM_PRESET]
  return PROVIDER_GROUPS.map((g) => ({
    ...g,
    items: all.filter((p) => (p.group ?? 'common') === g.key).filter(matchesPreset)
  })).filter((g) => g.items.length)
})

/** 选中预设后自动填平台 / 接口地址 / 文本协议，用户仍可手改 */
const onPresetChange = (key?: string) => {
  const preset = PROVIDER_PRESETS.find((p) => p.key === key)
  if (!preset) return
  configForm.platform = preset.platform
  if (preset.baseUrl !== undefined) configForm.apiUrl = preset.baseUrl
  configForm.textProtocol = preset.protocol ?? ''
  if (preset.autoAppendV1Path !== undefined) configForm.autoAppendV1Path = preset.autoAppendV1Path
}

const platformLabel = (v?: string) => AI_PLATFORMS.find((p) => p.value === v)?.label ?? v ?? ''
const modelTypeLabel = (v?: number) => MODEL_TYPES.find((m) => m.value === v)?.label ?? '-'

/** 上下文窗口展示：1,000,000 → 1.0M，128000 → 128K */
const formatContext = (v?: number | null) => {
  if (!v) return ''
  if (v >= 1_000_000) return `${(v / 1_000_000).toFixed(1)}M`
  if (v >= 1000) return `${Math.round(v / 1000)}K`
  return String(v)
}

const loadConfigs = async () => {
  configLoading.value = true
  try {
    configs.value = await AiProviderApi.apiConfigList()
  } finally {
    configLoading.value = false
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

/** 点卡片：已接入的编辑该配置；未接入的预填预设后只补 API Key */
const onPresetCard = (preset: ProviderPreset) => {
  const existing = configForPreset(preset)
  if (existing) {
    openConfig(existing)
    return
  }
  openConfig()
  if (preset.key === '__custom__') return
  configPresetKey.value = preset.key
  configForm.name = preset.label
  onPresetChange(preset.key)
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

// ==================== 远端模型（接入配置里「拉取模型」仍复用） ====================

const remoteVisible = ref(false)
const remoteLoading = ref(false)
const remoteModels = ref<RemoteModel[]>([])
let remoteConfigId: number | undefined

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

// ==================== 模型 ====================

const models = ref<AiModel[]>([])
const presets = ref<any[]>([])
const modelVisible = ref(false)
const modelForm = reactive<AiModel>({
  name: '',
  code: '',
  modelType: 1,
  status: 1,
  maxConcurrency: 5,
  structuredOutputLevel: 'prompt_only'
})

/** 全局模型选择器状态 */
const availableGroups = ref<AvailableModelGroup[]>([])
const availableLoading = ref(false)
/** 是否已经拉取过可用模型（懒加载：没拉过之前不请求） */
const availableLoaded = ref(false)
const modelSearch = ref('')
const activeConfigId = ref<number | 'all'>('all')
/** 模型抽屉「高级设置」折叠块（默认折叠） */
const modelAdvancedOpen = ref<string[]>([])

/** 只有「选了某个供应商」或「输入了关键词」才需要展示并拉取模型 */
const shouldPick = computed(
  () => activeConfigId.value !== 'all' || !!modelSearch.value.trim()
)

const firstChar = (name?: string) => (name?.trim().charAt(0) || '?').toUpperCase()
const modelTitle = (m: RemoteModel) => m.displayName || m.catalogName || m.id

const loadModels = async () => {
  models.value = await AiProviderApi.modelList()
}

const loadPresets = async () => {
  try {
    presets.value = await AiProviderApi.presets()
  } catch {
    presets.value = []
  }
}

/** 拉取全局可用模型；refresh=true 强制刷新（走后端刷新而非缓存） */
const loadAvailable = async (refresh = false) => {
  availableLoading.value = true
  try {
    const res = await AiProviderApi.availableModels(refresh)
    availableGroups.value = res?.groups ?? []
    availableLoaded.value = true
    // 选中的供应商已不存在时回到「全部」
    if (
      activeConfigId.value !== 'all' &&
      !configs.value.some((c) => c.id === activeConfigId.value)
    ) {
      activeConfigId.value = 'all'
    }
  } catch {
    availableGroups.value = []
    message.warning('拉取可用模型失败，请稍后重试')
  } finally {
    availableLoading.value = false
  }
}

/** 懒加载：真正需要展示模型时才拉一次，之后复用缓存（刷新按钮可强制重拉） */
const ensureAvailable = () => {
  if (availableLoaded.value || availableLoading.value) return
  loadAvailable(false)
}

watch([activeConfigId, () => modelSearch.value.trim()], () => {
  if (shouldPick.value) ensureAvailable()
})

const matchesModel = (m: RemoteModel, q: string) =>
  m.id.toLowerCase().includes(q) ||
  (m.displayName ?? '').toLowerCase().includes(q) ||
  (m.catalogName ?? '').toLowerCase().includes(q)

const filterModels = (list: RemoteModel[]) => {
  const q = modelSearch.value.trim().toLowerCase()
  if (!q) return list
  return list.filter((m) => matchesModel(m, q))
}

/** 按左侧供应商过滤；搜索时只保留有命中模型的组 */
const filteredGroups = computed(() => {
  const q = modelSearch.value.trim().toLowerCase()
  return availableGroups.value
    .filter((g) => activeConfigId.value === 'all' || g.configId === activeConfigId.value)
    .filter((g) => !q || (g.ok && g.models.some((m) => matchesModel(m, q))))
})

/** 单次最多渲染的模型条数 */
const MODEL_LIMIT = 60

/** 实际渲染的组：总条数封顶 MODEL_LIMIT，超出部分不渲染 */
const displayGroups = computed(() => {
  let remaining = MODEL_LIMIT
  const out: AvailableModelGroup[] = []
  for (const g of filteredGroups.value) {
    if (remaining <= 0) break
    if (!g.ok) {
      out.push({ ...g, models: [] })
      continue
    }
    const models = filterModels(g.models)
    const take = models.slice(0, remaining)
    remaining -= take.length
    out.push({ ...g, models: take })
  }
  return out
})

/** 命中但被 60 条上限截掉的模型数 */
const hiddenModelCount = computed(() => {
  let total = 0
  for (const g of filteredGroups.value) {
    if (g.ok) total += filterModels(g.models).length
  }
  const shown = displayGroups.value.reduce((n, g) => n + g.models.length, 0)
  return Math.max(0, total - shown)
})

const existingModel = (configId: number, code: string) =>
  models.value.find((m) => m.apiConfigId === configId && m.code === code)

interface CapTag {
  text: string
  tone?: 'success' | 'info' | 'warning' | 'danger'
}

const MODALITY_TAG: Record<string, CapTag> = {
  image: { text: '图片', tone: 'success' },
  pdf: { text: 'PDF', tone: 'info' },
  video: { text: '视频', tone: 'warning' },
  audio: { text: '音频', tone: 'success' },
  file: { text: '文件', tone: 'info' }
}

const capabilityTags = (m: RemoteModel): CapTag[] => {
  const tags: CapTag[] = []
  for (const mod of m.inputModalities ?? []) {
    const t = MODALITY_TAG[mod]
    if (t) tags.push(t)
  }
  const ctx = formatContext(m.contextWindow)
  if (ctx) tags.push({ text: ctx, tone: 'info' })
  if (m.supportReasoning) tags.push({ text: '思考', tone: 'warning' })
  return tags
}

/** 模型抽屉里的能力摘要（只读）：把表单当前的多模态 / 上下文 / 思考渲染成小标签 */
const MODEL_FORM_MODALITY_TAG: Record<string, CapTag> = {
  image: { text: '图片', tone: 'success' },
  file: { text: 'PDF / 文件', tone: 'info' },
  video: { text: '视频', tone: 'warning' },
  audio: { text: '音频', tone: 'success' }
}

const modelCapabilityTags = computed<CapTag[]>(() => {
  const tags: CapTag[] = []
  for (const type of modelForm.multimodalInputTypes ?? []) {
    const t = MODEL_FORM_MODALITY_TAG[type]
    if (t) tags.push(t)
  }
  const ctx = formatContext(modelForm.contextWindow ?? undefined)
  if (ctx) tags.push({ text: ctx, tone: 'info' })
  if (modelForm.supportReasoning) tags.push({ text: '思考', tone: 'warning' })
  return tags
})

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
  if (
    !modelForm.multimodalInputTransports ||
    typeof modelForm.multimodalInputTransports !== 'object'
  ) {
    modelForm.multimodalInputTransports = {}
  }
  // transports 的 key 必须恰好等于已启用类型：清掉多余的、补上缺的（默认 base64）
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

/** 点远端模型行：已接入的按该模型编辑，未接入的预填新建 */
const onModelRow = (group: AvailableModelGroup, remote: RemoteModel) => {
  const existing = existingModel(group.configId, remote.id)
  if (existing) {
    openModel(existing)
    return
  }
  const types = (remote.inputModalities ?? []).filter((m) =>
    ['image', 'video', 'audio', 'file'].includes(m)
  )
  openModel({
    name: modelTitle(remote),
    code: remote.id,
    apiConfigId: group.configId,
    modelType: remote.modelType ?? 1,
    modelProtocol: remote.modelProtocol ?? '',
    capabilityPresetCode: remote.capabilityPresetCode ?? '',
    multimodalInputTypes: types,
    supportVision: types.includes('image'),
    contextWindow: remote.contextWindow,
    supportReasoning: remote.supportReasoning ?? false,
    reasoningEffortLevels: remote.reasoningEfforts ?? []
  } as AiModel)
}

/** 直接输入模型 id 新建 */
const openModelFromSearch = () => {
  const id = modelSearch.value.trim()
  if (!id) return
  const fallbackConfigId =
    activeConfigId.value === 'all' ? configs.value[0]?.id : activeConfigId.value
  openModel({ name: id, code: id, apiConfigId: fallbackConfigId } as AiModel)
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

const typeLabel = (type: string) =>
  ({ image: '图片', video: '视频', audio: '音频', file: '文件' })[type] ?? type

/** 传输方式：界面上是单选，落库仍是单元素数组，兼容后端 Record<string, string[]> */
const transportOf = (type: string) => modelForm.multimodalInputTransports?.[type]?.[0] ?? 'base64'
const setTransport = (type: string, value: unknown) => {
  modelForm.multimodalInputTransports = {
    ...(modelForm.multimodalInputTransports ?? {}),
    [type]: [String(value)]
  }
}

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

const saveModel = async () => {
  if (!modelForm.name || !modelForm.code || !modelForm.apiConfigId) {
    message.warning('请填写名称、模型标识与接入配置')
    return
  }
  saving.value = true
  try {
    const types: string[] = modelForm.multimodalInputTypes ?? []
    // transports 恰好覆盖已启用类型，缺省补 base64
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

/** 在模型选择器里直接删除某个已接入模型 */
const removeRemoteModel = async (configId: number, code: string) => {
  const model = existingModel(configId, code)
  if (model) await removeModel(model)
}

onMounted(async () => {
  // 可用模型懒加载：进页面不拉，等用户选供应商或输入关键词再拉
  await Promise.all([loadConfigs(), loadModels(), loadPresets()])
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

/* ===== 接入配置：供应商卡片墙 ===== */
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
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 10px;
  transition:
    border-color 0.2s,
    box-shadow 0.2s;
}

.preset-card:hover {
  border-color: var(--el-color-primary-light-5);
  box-shadow: var(--el-box-shadow-light);
}

.preset-card.is-connected {
  border-color: var(--el-color-primary);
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

/* ===== 模型：全局模型选择器 ===== */
.model-picker {
  display: flex;
  align-items: flex-start;
  gap: 14px;
}

.model-picker__aside {
  display: flex;
  flex: 0 0 150px;
  flex-direction: column;
  gap: 4px;
  width: 150px;
  max-height: 520px;
  padding: 6px;
  overflow-y: auto;
  background: var(--el-fill-color-lighter);
  border-radius: 10px;
}

.model-provider {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px 8px;
  font: inherit;
  color: var(--el-text-color-regular);
  text-align: left;
  cursor: pointer;
  background: transparent;
  border: 0;
  border-radius: 8px;
}

.model-provider:hover {
  background: var(--el-fill-color);
}

.model-provider.is-active {
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
}

.model-provider__logo {
  display: flex;
  flex: 0 0 24px;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  font-size: 12px;
  font-weight: 600;
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  border-radius: 50%;
}

.model-provider__name {
  overflow: hidden;
  font-size: 13px;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.model-picker__main {
  flex: 1;
  min-width: 0;
}

/* 默认态提示：不铺列表 */
.model-picker__hint {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  min-height: 220px;
  color: var(--el-text-color-secondary);
}

.model-picker__hint-icon {
  font-size: 34px;
  color: var(--el-text-color-placeholder);
}

.model-picker__hint p {
  margin: 0;
  font-size: 14px;
}

.model-group {
  margin-bottom: 16px;
}

.model-group__head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin-bottom: 6px;
}

.model-group__title {
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-regular);
}

.model-group__error {
  display: flex;
  align-items: center;
  padding: 8px 10px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
  background: var(--el-fill-color-lighter);
  border-radius: 8px;
}

.model-group__empty {
  padding: 6px 2px;
}

.model-group__more {
  padding: 6px 2px;
}

.model-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 10px;
  margin-bottom: 6px;
  cursor: pointer;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  transition:
    border-color 0.2s,
    background 0.2s;
}

.model-row:hover {
  background: var(--el-color-primary-light-9);
  border-color: var(--el-color-primary-light-5);
}

.model-row__name {
  max-width: 260px;
  overflow: hidden;
  font-size: 14px;
  color: var(--el-text-color-primary);
  white-space: nowrap;
  text-overflow: ellipsis;
}

.model-row__code {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  font-family: monospace;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  white-space: nowrap;
  text-overflow: ellipsis;
}

.model-row__tags {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  align-items: center;
}

.model-row__side {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  width: 110px;
}

.model-row__add {
  color: var(--el-text-color-placeholder);
}

.form-hint {
  padding-left: 110px;
  margin: -6px 0 14px;
  font-size: 13px;
  line-height: 1.5;
  color: var(--el-text-color-secondary);
}

/* ===== 抽屉：能力摘要 + 高级设置折叠 ===== */
.cap-summary {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
  min-height: 24px;
}

.adv-collapse {
  margin-top: 8px;
  border-top: 1px solid var(--el-border-color-lighter);
}

.adv-collapse :deep(.el-collapse-item__header) {
  font-weight: 600;
  color: var(--el-text-color-regular);
}
</style>
