import { computed, reactive, ref } from 'vue'
import { AiModel, AiProviderApi, RemoteModel } from '@/api/channel/aiprovider'

export interface CapTag {
  text: string
  tone?: 'success' | 'info' | 'warning' | 'danger'
}

/**
 * 模型抽屉 / 能力标签 / 添加模型弹窗（从 aiprovider/index.vue 机械抽取）：
 * 模型列表、增改删、启用停用、远端模型拉取与挑选择。密钥 / 地址均经 Api 层加密，提示文案保持不变。
 */
export const useAiModels = (deps: {
  message: ReturnType<typeof useMessage>
  configs: { value: { id?: number; name?: string }[] }
  providerId: { value?: number }
  providerModels: { value: AiModel[] }
  formatContext: (v?: number | null) => string
}) => {
  const { message, configs, providerId, formatContext } = deps
  void deps.providerModels
  const saving = ref(false)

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

  return {
    models,
    modelLoading,
    presets,
    modelVisible,
    modelForm,
    modelAdvancedOpen,
    modelDrawerTitle,
    loadModels,
    loadPresets,
    capabilityTags,
    modelCapabilityTags,
    modelRowTags,
    openModel,
    openManualModel,
    saveModel,
    toggleModelStatus,
    removeModel,
    addVisible,
    addLoading,
    addConfigId,
    addSearch,
    addModels,
    addConfigName,
    addDrawerTitle,
    addModelTitle,
    openAddModel,
    loadRemoteForAdd,
    addFilteredModels,
    existingModel,
    addRemoteModel,
    typeLabel,
    transportOf,
    setTransport,
    onMultimodalTypesChange,
    probing,
    probeDetail,
    probeStructured,
    probingVision,
    probeVision,
    saving
  }
}
