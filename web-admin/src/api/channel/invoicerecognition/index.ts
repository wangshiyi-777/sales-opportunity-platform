import request from '@/config/axios'

/**
 * 发票照片识别（第 25 条）。
 * 上传后登记「待确认」；若配了支持看图的模型，会先识别票面字段预填确认表单，人工核对后再生成开票。
 */
export interface InvoiceRecognition {
  id: number
  opportunityId?: number | null
  opportunityName?: string | null
  fileId: number
  recognizedAmount?: number | null
  recognizedNo?: string | null
  recognizedDate?: string | null
  /** pending 待确认、confirmed 已确认、rejected 已拒绝 */
  status: 'pending' | 'confirmed' | 'rejected'
  confirmedInvoiceId?: number | null
  remark?: string | null
  creator?: string
  createTime?: string
  /** 这个发票号以前出现过（另一张待确认照片或已有正式发票）时给出，提醒别再生成一张 */
  duplicateNo?: string | null
}

/** 看图识别结果：recognized=false 时 message 说明原因（如没配看图模型），由人工填写 */
export interface InvoiceRecognitionResult {
  recognized: boolean
  message?: string | null
  amount?: number | null
  invoiceNo?: string | null
  invoiceDate?: string | null
  buyerName?: string | null
  sellerName?: string | null
  modelName?: string | null
}

export const InvoiceRecognitionApi = {
  list: async (): Promise<InvoiceRecognition[]> =>
    await request.get({ url: `/channel/invoice-recognition/list` }),
  create: async (data: { fileId: number; opportunityId?: number; remark?: string }) =>
    await request.post({ url: `/channel/invoice-recognition/create`, data }),
  recognize: async (fileId: number): Promise<InvoiceRecognitionResult> =>
    await request.post({
      url: `/channel/invoice-recognition/recognize?fileId=` + fileId,
      timeout: 200000
    }),
  confirm: async (data: {
    id: number
    amount: number | string
    invoiceNo: string
    invoiceDate: string
    opportunityId?: number
  }) => await request.post({ url: `/channel/invoice-recognition/confirm`, data }),
  reject: async (id: number) =>
    await request.post({ url: `/channel/invoice-recognition/reject?id=` + id })
}
