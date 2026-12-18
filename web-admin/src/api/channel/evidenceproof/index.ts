import request from '@/config/axios'

export interface EvidenceProof {
  id: number
  evidenceId: number
  contentHash: string
  proofHash: string
  /** 存证时间：后端 LocalDateTime 序列化为 epoch 毫秒（F-24），显示走 formatDateTime */
  stampedTime: number
  remark?: string | null
  creator?: string
}

export interface EvidenceProofVerify {
  evidenceId: number
  stamped: boolean
  contentHash?: string | null
  proofHash?: string | null
  recomputedHash?: string | null
  matched: boolean
  stampedTime?: number | null
}

export const EvidenceProofApi = {
  stamp: async (id: number, remark?: string): Promise<EvidenceProof> =>
    await request.post({ url: `/channel/evidence-proof/stamp`, params: { id, remark } }),
  verify: async (id: number): Promise<EvidenceProofVerify> =>
    await request.get({ url: `/channel/evidence-proof/verify`, params: { id } })
}
