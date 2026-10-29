import request from '@/config/axios'

/** 备份文件 */
export interface BackupFile {
  name: string
  size?: number
  time?: number
}

/** 对账里的一条（一个渠道） */
export interface ReconcileRow {
  channel: string
  excel?: Record<string, number | null>
  system?: Record<string, number | null>
  diff: Record<string, number>
  balanced: boolean
}

export interface ReconcileResult {
  batch?: {
    id?: number
    fileName?: string
    appliedTime?: string
    excelTotals?: Record<string, any>
  } | null
  excel?: Record<string, any> | null
  system?: Record<string, any> | null
  rows: ReconcileRow[]
  balanced: boolean
}

// 渠道导入与备份 API
export const ChannelBackupApi = {
  // 备份文件列表
  list: async () => {
    return await request.get<BackupFile[]>({ url: `/channel/backup/list` })
  },
  // 立即导出一份全量 Excel
  export: async () => {
    return await request.post<string>({ url: `/channel/backup/export` })
  },
  // 下载某份备份
  download: async (name: string) => {
    return await request.download({ url: `/channel/backup/download`, params: { name } })
  },
  // 迁移对账：Excel 合计 vs 系统合计
  reconcile: async () => {
    return await request.get<ReconcileResult>({ url: `/channel/backup/reconcile` })
  }
}
