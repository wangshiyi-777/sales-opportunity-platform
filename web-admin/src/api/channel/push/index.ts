import request from '@/config/axios'

/** 推送分组键：本周必催回款 / 超期里程碑 / 到期还款承诺 / 已签上游待补本方合同 */
export type DigestGroupKey =
  | 'collect_due'
  | 'milestone_overdue'
  | 'debt_promise_due'
  | 'own_contract_unsigned'

/** 风险类型编码 */
export type DigestKind =
  | 'overdue_receivable'
  | 'invoiced_not_received'
  | 'receivable_due_soon'
  | 'milestone_overdue'
  | 'debt_promise_due'
  | 'own_contract_unsigned'

/** 我的推送摘要里的一条待办（站内明细可带金额） */
export interface DigestItem {
  taskId?: number
  kind?: DigestKind | string
  kindLabel?: string
  opportunityId?: number | null
  opportunityName?: string | null
  /** 到期日 yyyy-MM-dd */
  dueDate?: string | null
  /** 逾期天数（未逾期为 0） */
  daysLate?: number | null
  /** 金额（元），仅站内下发，Webhook 不带 */
  amount?: number | string | null
}

export interface DigestGroup {
  key: DigestGroupKey | string
  title?: string
  items?: DigestItem[]
}

/** 我的推送摘要（站内接口，可带金额） */
export interface PushDigest {
  /** 推送正文（零金额，与 Webhook 一致） */
  text?: string
  /** 待办总条数 */
  itemCount?: number
  groups?: DigestGroup[]
}

/** 推送平台 */
export type PushPlatform = 'wecom' | 'feishu' | 'dingtalk'

/** 本人推送端点（Webhook 与签名密钥均打码回显） */
export interface PushEndpoint {
  id?: number
  userId?: number
  platform?: PushPlatform | string
  webhookUrl?: string | null
  signSecret?: string | null
  enabled?: boolean | null
  lastStatus?: string | null
  lastTime?: string | null
  lockVersion?: number
  createTime?: string
  updateTime?: string
}

/** 保存推送端点入参；打码值回传表示不修改该字段 */
export interface PushEndpointSaveReq {
  platform: PushPlatform | string
  webhookUrl?: string
  signSecret?: string
  enabled?: boolean
  lockVersion?: number
}

export const PUSH_PLATFORM_LABELS: Record<string, string> = {
  wecom: '企业微信',
  feishu: '飞书',
  dingtalk: '钉钉'
}

/** 7 个标准角色码 → 中文名（与后端角色码逐字一致，绝不臆造） */
export const ROLE_GROUP_LABELS: Record<string, string> = {
  channel_boss: '老板 / 总控',
  channel_sales_mgr: '商务主管',
  channel_sales: '商务跟单',
  channel_pm: '交付 PM',
  channel_impl: '现场实施',
  channel_dev: '研发',
  channel_finance: '财务'
}

/** 角色群推送端点（Webhook 与签名密钥均打码回显） */
export interface PushRoleGroup {
  id?: number
  roleCode: string
  platform: string
  webhookUrl: string
  signSecret?: string | null
  enabled: boolean
  lastStatus?: string | null
  lastTime?: string | null
  lockVersion?: number
}

export const RoleGroupApi = {
  /** 全部角色群推送配置 */
  list: async (): Promise<PushRoleGroup[]> =>
    await request.get({ url: '/channel/push/role-group/list' }),
  /** 保存某个角色的群推送；打码值回传表示不修改该字段 */
  save: async (data: {
    roleCode: string
    platform: string
    webhookUrl: string
    signSecret?: string
    enabled: boolean
    lockVersion?: number
  }): Promise<PushRoleGroup> =>
    await request.put({ url: '/channel/push/role-group/save', data }),
  /** 发一条不含业务数据的测试消息 */
  test: async (id: number): Promise<string> =>
    await request.post({ url: '/channel/push/role-group/test', params: { id } }),
  /** 删除某个角色的群推送配置 */
  remove: async (id: number): Promise<boolean> =>
    await request.delete({ url: '/channel/push/role-group/delete', params: { id } })
}

export const PushApi = {
  /** 我的今日待办摘要（站内，可带金额） */
  myDigest: async (): Promise<PushDigest> =>
    await request.get({ url: '/channel/push/my-digest' }),
  /** 我的推送端点（Webhook 打码） */
  mine: async (): Promise<PushEndpoint[]> =>
    await request.get({ url: '/channel/push/endpoint/mine' }),
  /** 保存本人的推送端点；回传打码值表示不修改该字段 */
  saveMine: async (data: PushEndpointSaveReq): Promise<number> =>
    await request.put({ url: '/channel/push/endpoint/mine', data }),
  /** 发一条不含业务数据的测试消息，验证 Webhook 是否通 */
  test: async (platform?: PushPlatform | string): Promise<string> =>
    await request.post({ url: '/channel/push/endpoint/test', params: { platform } })
}
