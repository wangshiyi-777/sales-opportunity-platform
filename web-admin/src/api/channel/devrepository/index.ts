import request from '@/config/axios'

export interface DevRepository {
  id: number
  codeupRepositoryId: number
  name: string
  pathWithNamespace?: string | null
  description?: string | null
  webUrl?: string | null
  defaultBranch?: string | null
  visibility?: string | null
  archived?: boolean
  lastActivityAt?: string | null
  remoteDeleted?: boolean
  matchStatus: 'unanalyzed' | 'pending' | 'matched' | 'shelved' | 'ignored' | 'internal'
  projectId?: number | null
  opportunityId?: number | null
}

export interface DevSyncResult {
  fetched: number
  created: number
  updated: number
  removed: number
  incremental: boolean
}

/** 代码仓库目录 */
export const DevRepositoryApi = {
  page: async (params: any) =>
    await request.get({ url: '/channel/dev-repository/page', params }),
  counts: async (): Promise<Record<string, number>> =>
    await request.get({ url: '/channel/dev-repository/counts' }),
  sync: async (): Promise<DevSyncResult> =>
    await request.post({ url: '/channel/dev-repository/sync' })
}
