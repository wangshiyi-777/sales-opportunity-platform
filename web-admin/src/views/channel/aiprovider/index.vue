<template>
  <ContentWrap>
    <!-- 接入配置：供应商卡片墙 + 已接入列表 -->
    <div class="toolbar">
      <span class="hint"
        >点卡片接入常见厂商；已接入的卡片会打勾，点它查看供应商详情。密钥加密存储。</span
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
        <el-table-column label="操作" width="220" align="center" fixed="right">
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
  <Drawer v-model="providerVisible" :title="providerDrawerTitle" width="780px">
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
        <el-button
          v-hasPermi="['channel:ai-provider:update']"
          @click="openConfig(provider)"
        >
          编辑配置
        </el-button>
      </div>

      <div class="provider-models">
        <div class="provider-models__head">
          <span class="provider-models__title">已添加模型（{{ providerModels.length }}）</span>
          <div class="flex items-center gap-8px">
            <el-button
              v-hasPermi="['channel:ai-provider:update']"
              @click="openAddModel(provider.id)"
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

  <!-- 接入配置抽屉 -->
  <Drawer v-model="configVisible" :title="configDrawerTitle" width="560px">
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

  <!-- 模型抽屉 -->
  <Drawer v-model="modelVisible" :title="modelDrawerTitle" width="600px">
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

  <!-- 添加模型：选供应商 → 拉取 → 挑 -->
  <Dialog v-model="addVisible" :title="addDrawerTitle" width="720px">
    <div class="add-toolbar">
      <el-select v-model="addConfigId" class="!w-220px" @change="loadRemoteForAdd">
        <el-option v-for="c in configs" :key="c.id!" :label="c.name" :value="c.id!" />
      </el-select>
      <el-input
        v-model="addSearch"
        class="!w-220px"
        clearable
        placeholder="搜索模型名 / 标识"
      >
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
import {
  AiModel,
  AI_PLATFORMS,
  AiProviderApi,
  ApiConfig,
  MODEL_TYPES,
  PROVIDER_GROUPS,
  PROVIDER_PRESETS,
  ProviderPreset,
  RemoteModel
} from '@/api/channel/aiprovider'

defineOptions({ name: 'ChannelAiProvider' })

const message = useMessage()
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

const configDrawerTitle = computed(() =>
  configForm.id ? `编辑配置 · ${configForm.name || '未命名'}` : '接入配置'
)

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

/** 点卡片：已接入的打开该供应商详情；未接入的预填预设后只补 API Key */
const onPresetCard = (preset: ProviderPreset) => {
  const existing = configForPreset(preset)
  if (existing) {
    openProviderDetail(existing)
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

// ==================== 供应商详情：该供应商下的模型 ====================

const providerVisible = ref(false)
const providerId = ref<number | undefined>()

/** 当前供应商（随接入配置刷新而更新） */
const provider = computed(() => configs.value.find((c) => c.id === providerId.value))
const providerDrawerTitle = computed(() => `供应商 · ${provider.value?.name ?? ''}`)

/** 该供应商下已添加的模型（apiConfigId 命中） */
const providerModels = computed(() =>
  models.value.filter((m) => m.apiConfigId === providerId.value)
)

const openProviderDetail = (row: ApiConfig) => {
  providerId.value = row.id
  providerVisible.value = true
}

// ==================== 模型 ====================

const models = ref<AiModel[]>([])
const modelLoading = ref(false)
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

/** 模型抽屉「高级设置」折叠块（默认折叠） */
const modelAdvancedOpen = ref<string[]>([])

const modelDrawerTitle = computed(() =>
  modelForm.id ? `编辑模型 · ${modelForm.name || '未命名'}` : '新增模型'
)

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

interface CapTag {
  text: string
  tone?: 'success' | 'info' | 'warning' | 'danger'
}

/** 远端模型能力标签（拉取弹窗用） */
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

/** 已添加模型行的能力标签（供应商详情表格用） */
const modelRowTags = (m: AiModel): CapTag[] => {
  const tags: CapTag[] = []
  for (const type of m.multimodalInputTypes ?? []) {
    const t = MODEL_FORM_MODALITY_TAG[type]
    if (t) tags.push(t)
  }
  const ctx = formatContext(m.contextWindow ?? undefined)
  if (ctx) tags.push({ text: ctx, tone: 'info' })
  if (m.supportReasoning) tags.push({ text: '思考', tone: 'warning' })
  return tags
}

/** 新建 / 编辑模型抽屉；prefill 可带远端信息或仅预填供应商 */
const openModel = (prefill?: Partial<AiModel>) => {
  Object.assign(modelForm, {
    id: prefill?.id,
    name: prefill?.name ?? '',
    code: prefill?.code ?? '',
    apiConfigId: prefill?.apiConfigId ?? providerId.value ?? configs.value[0]?.id,
    modelType: prefill?.modelType ?? 1,
    modelProtocol: prefill?.modelProtocol ?? '',
    capabilityPresetCode: prefill?.capabilityPresetCode ?? '',
    contextWindow: prefill?.contextWindow ?? undefined,
    structuredOutputLevel: prefill?.structuredOutputLevel ?? 'prompt_only',
    maxConcurrency: prefill?.maxConcurrency ?? 5,
    supportVision: prefill?.supportVision ?? false,
    multimodalInputTypes: prefill?.multimodalInputTypes ?? [],
    multimodalInputTransports: { ...(prefill?.multimodalInputTransports ?? {}) },
    supportReasoning: prefill?.supportReasoning ?? false,
    reasoningEffortLevels: prefill?.reasoningEffortLevels ?? [],
    defaultModel: prefill?.defaultModel ?? false,
    status: prefill?.status ?? 1,
    description: prefill?.description ?? ''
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

/** 手动新增：直接打开空模型抽屉，预填当前供应商（添加模型弹窗里点则弹窗留在后面，保存后一起关） */
const openManualModel = (configId?: number) => {
  openModel({ apiConfigId: configId ?? providerId.value })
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
    addVisible.value = false
    await loadModels()
  } finally {
    saving.value = false
  }
}

/** 启用 / 禁用切换 */
const toggleModelStatus = async (row: AiModel) => {
  const next = row.status === 1 ? 0 : 1
  await AiProviderApi.modelUpdate({ ...row, status: next })
  message.success(next === 1 ? '已启用' : '已禁用')
  await loadModels()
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

// ==================== 添加模型：选供应商 → 拉取 → 挑 ====================

const addVisible = ref(false)
const addLoading = ref(false)
const addConfigId = ref<number | undefined>()
const addSearch = ref('')
const addModels = ref<RemoteModel[]>([])

const addConfigName = computed(() => configs.value.find((c) => c.id === addConfigId.value)?.name)
const addDrawerTitle = computed(() =>
  addConfigName.value ? `添加模型 · ${addConfigName.value}` : '添加模型'
)

const addModelTitle = (m: RemoteModel) => m.displayName || m.catalogName || m.id

const openAddModel = (configId?: number) => {
  addConfigId.value = configId ?? providerId.value ?? configs.value[0]?.id
  addSearch.value = ''
  addModels.value = []
  addVisible.value = true
  loadRemoteForAdd()
}

const loadRemoteForAdd = async () => {
  if (!addConfigId.value) return
  addLoading.value = true
  try {
    addModels.value = await AiProviderApi.remoteModels(addConfigId.value)
  } catch {
    addModels.value = []
    message.warning('拉取失败，请检查地址与密钥')
  } finally {
    addLoading.value = false
  }
}

/** 客户端过滤：模型多时按名称 / 标识搜索 */
const addFilteredModels = computed(() => {
  const q = addSearch.value.trim().toLowerCase()
  if (!q) return addModels.value
  return addModels.value.filter(
    (m) =>
      m.id.toLowerCase().includes(q) ||
      (m.displayName ?? '').toLowerCase().includes(q) ||
      (m.catalogName ?? '').toLowerCase().includes(q)
  )
})

const existingModel = (configId: number, code: string) =>
  models.value.find((m) => m.apiConfigId === configId && m.code === code)

/** 点「添加」：用远端信息预填模型抽屉（新建）；保存成功后由 saveModel 关闭本弹窗 */
const addRemoteModel = (remote: RemoteModel) => {
  const configId = addConfigId.value
  if (!configId) return
  const types = (remote.inputModalities ?? []).filter((m) =>
    ['image', 'video', 'audio', 'file'].includes(m)
  )
  openModel({
    name: addModelTitle(remote),
    code: remote.id,
    apiConfigId: configId,
    modelType: remote.modelType ?? 1,
    modelProtocol: remote.modelProtocol ?? '',
    capabilityPresetCode: remote.capabilityPresetCode ?? '',
    multimodalInputTypes: types,
    supportVision: types.includes('image'),
    contextWindow: remote.contextWindow,
    supportReasoning: remote.supportReasoning ?? false,
    reasoningEffortLevels: remote.reasoningEfforts ?? []
  })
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

/* 已接入列表整行可点，进入供应商详情 */
.clickable-rows :deep(.el-table__row) {
  cursor: pointer;
}

/* ===== 供应商详情抽屉 ===== */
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

/* ===== 添加模型弹窗 ===== */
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
