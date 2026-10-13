import request from '@/config/axios'

/** 租户业务提醒规则信息 */
export interface ReminderRule {
  id?: number
  code?: string
  name?: string
  kind?: string
  enabled?: boolean
  thresholdDays?: number
  repeatIntervalDays?: number
  notifyChannels?: string
  parameters?: string | null
  remark?: string | null
  createTime?: string
}

// 租户业务提醒规则 API
export const ReminderRuleApi = {
  // 查询租户业务提醒规则分页
  getReminderRulePage: async (params: any) => {
    return await request.get({ url: `/channel/reminder-rule/page`, params })
  },

  // 查询租户业务提醒规则详情
  getReminderRule: async (id: number) => {
    return await request.get({ url: `/channel/reminder-rule/get?id=` + id })
  },

  // 新增租户业务提醒规则
  createReminderRule: async (data: ReminderRule) => {
    return await request.post({ url: `/channel/reminder-rule/create`, data })
  },

  // 修改租户业务提醒规则
  updateReminderRule: async (data: ReminderRule) => {
    return await request.put({ url: `/channel/reminder-rule/update`, data })
  },

  // 删除租户业务提醒规则
  deleteReminderRule: async (id: number) => {
    return await request.delete({ url: `/channel/reminder-rule/delete?id=` + id })
  },

  // 导出租户业务提醒规则 Excel
  exportReminderRule: async (params) => {
    return await request.download({ url: `/channel/reminder-rule/export-excel`, params })
  }
}
