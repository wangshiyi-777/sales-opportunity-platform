import { computed, reactive, ref } from 'vue'
import {
  AiProviderApi,
  ApiConfig,
  AI_PLATFORMS,
  PROVIDER_GROUPS,
  PROVIDER_PRESETS,
  ProviderPreset
} from '@/api/channel/aiprovider'

/**
 * 接入配置 + 供应商卡片墙（从 aiprovider/index.vue 机械抽出）：已接入列表、卡片墙分组、预设预填、
 * 接入配置抽屉的打开/保存/删除，以及供应商详情抽屉的开关。密钥加密存储，这里不打印任何密钥。
 */
export const useAiProvider = (message: ReturnType<typeof useMessage>) => {
  const providerVisible = ref(false)
  const providerId = ref<number | undefined>()

  const saving = ref(false)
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
    (url ?? '')
      .trim()
      .toLowerCase()
      .replace(/^https?:\/\//, '')
      .replace(/\/+$/, '')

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

  const provider = computed(() => configs.value.find((c) => c.id === providerId.value))
  const providerDrawerTitle = computed(() => `供应商 · ${provider.value?.name ?? ''}`)

  const openProviderDetail = (row: ApiConfig) => {
    providerId.value = row.id
    providerVisible.value = true
  }

  return {
    saving,
    configs,
    configLoading,
    configVisible,
    configForm,
    configPresetKey,
    configAdvancedOpen,
    presetSearch,
    CUSTOM_PRESET,
    BRAND,
    brandOf,
    presetDomain,
    configForPreset,
    presetGroups,
    onPresetChange,
    platformLabel,
    formatContext,
    loadConfigs,
    configDrawerTitle,
    openConfig,
    onPresetCard,
    saveConfig,
    removeConfig,
    providerVisible,
    providerId,
    provider,
    providerDrawerTitle,
    openProviderDetail
  }
}
