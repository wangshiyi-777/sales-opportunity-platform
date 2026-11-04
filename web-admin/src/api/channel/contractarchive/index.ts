import request from '@/config/axios'

/**
 * 合同文件归档与核对（第 44 条）。
 * 上传盖章合同后，若配了支持看图的模型会先识别合同金额预填，再与系统合同额比对。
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

/** 看图识别结果：recognized=false 时 message 说明原因（如没配看图模型），由人工填写 */
export interface ContractRecognitionResult {
  recognized: boolean
  message?: string | null
  amount?: number | null
  contractName?: string | null
  signedDate?: string | null
  partyA?: string | null
  partyB?: string | null
  modelName?: string | null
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
    await request.post({ url: `/channel/contract-archive/create`, data }),
  recognize: async (fileId: number): Promise<ContractRecognitionResult> =>
    await request.post({
      url: `/channel/contract-archive/recognize?fileId=` + fileId,
      timeout: 200000
    })
}
