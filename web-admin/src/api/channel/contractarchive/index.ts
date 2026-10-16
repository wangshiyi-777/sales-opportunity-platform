import request from '@/config/axios'

/**
 * 合同文件归档与核对（第 44 条）。
 * 说明：后端未接入 OCR 模型，合同金额由用户手工填写后与系统合同额比对。
 */
export interface ContractArchive {
  id: number
  contractId?: number | null
  contractName?: string | null
  contractAmount?: number | null
  fileId: number
  recognizedAmount?: number | null
  matched?: boolean | null
  diff?: number | null
  remark?: string | null
  creator?: string
  createTime?: string
}

export const ContractArchiveApi = {
  list: async (): Promise<ContractArchive[]> =>
    await request.get({ url: `/channel/contract-archive/list` }),
  create: async (data: {
    contractId?: number | null
    fileId: number
    amount?: number | string | null
    remark?: string
  }): Promise<ContractArchive> =>
    await request.post({ url: `/channel/contract-archive/create`, data })
}
