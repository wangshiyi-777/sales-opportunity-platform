import request from '@/config/axios'

export interface EvidenceProof {
  id: number
  evidenceId: number
  contentHash: string
  proofHash: string
  stampedTime: string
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
  stampedTime?: string | null
}

export const EvidenceProofApi = {
  stamp: async (id: number, remark?: string): Promise<EvidenceProof> =>
    await request.post({ url: `/channel/evidence-proof/stamp`, params: { id, remark } }),
  verify: async (id: number): Promise<EvidenceProofVerify> =>
    await request.get({ url: `/channel/evidence-proof/verify`, params: { id } })
}
