import request from '@/config/axios'

export interface DevSetting {
  id?: number
  domain?: string
  organizationId?: string
  /** 已保存时是打码值；提交打码值视为不修改，清空表示删除 */
  token?: string
  reviewEnabled?: boolean
  reviewPushEnabled?: boolean
  dailyTokenBudget?: number
  defaultReviewRules?: string
  lastFullSyncAt?: string
  /** 本地代码副本 */
  mirrorRoot?: string
  mirrorQuotaMb?: number
  /** 深度分析并发数 */
  deepConcurrency?: number
  /** 单仓库深度分析 token 上限 */
  deepTokenLimit?: number
}

/** 研发设置（Codeup 连接 / AI Review / 成员映射） */
export const DevSettingApi = {
  get: async (): Promise<DevSetting> =>
    await request.get({ url: '/channel/dev-setting/get' }),
  update: async (data: DevSetting): Promise<boolean> =>
    await request.put({ url: '/channel/dev-setting/update', data }),
  testConnection: async (params?: {
    domain?: string
    organizationId?: string
    token?: string
  }): Promise<number> =>
    await request.post({ url: '/channel/dev-setting/test-connection', params })
}
