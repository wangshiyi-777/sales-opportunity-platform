import request from '@/config/axios'

/**
 * 发票照片识别（第 25 条）。
 * 说明：后端未接入 OCR 模型，上传后仅登记「待确认」，金额/号码/日期由用户手工填写。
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
}

export const InvoiceRecognitionApi = {
  list: async (): Promise<InvoiceRecognition[]> =>
    await request.get({ url: `/channel/invoice-recognition/list` }),
  create: async (data: { fileId: number; opportunityId?: number; remark?: string }) =>
    await request.post({ url: `/channel/invoice-recognition/create`, data }),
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
