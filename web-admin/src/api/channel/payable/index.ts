import request from '@/config/axios'

/** 背靠背应付 */
export interface Payable {
  id?: number
  opportunityId?: number | null
  opportunityName?: string | null
  contractId?: number | null
  contractName?: string | null
  payee: string
  amount: number | string
  dueDate?: string | null
  status?: 'open' | 'paid'
  paidDate?: string | null
  remark?: string | null
  receivedAmount?: number
  covered?: boolean
  conditionMet?: boolean
  cashSufficient?: boolean
  cashShortfall?: number
  availableCashPool?: number
  /** 未绑定时为 null：绑定后该期核销到账才允许付款 */
  linkedReceivablePlanId?: number | null
  /** 关联期次已收清、这笔还挂着待付时的提示；没有则不给 */
  linkWarning?: string | null
  costCategory?: 'outsource' | 'purchase' | 'other'
  inputInvoiceStatus?: 'none' | 'pending' | 'received'
  inputTaxRate?: number | null
  inputInvoiceNo?: string
  fileIds?: string
  /** 并发版本：编辑打开时记下，保存时回传，后端据此防止后写覆盖 */
  lockVersion?: number
}

export const PayableApi = {
  list: async (status?: 'open' | 'paid'): Promise<Payable[]> =>
    await request.get({ url: `/channel/payable/list`, params: { status } }),
  due: async (): Promise<Payable[]> => await request.get({ url: `/channel/payable/due` }),
  create: async (data: Payable) => await request.post({ url: `/channel/payable/create`, data }),
  update: async (data: Payable) => await request.put({ url: `/channel/payable/update`, data }),
  confirmPay: async (id: number, allowAdvanceFunding = false) =>
    await request.put({ url: '/channel/payable/confirm-pay', params: { id, allowAdvanceFunding } }),
  remove: async (id: number) => await request.delete({ url: `/channel/payable/delete?id=` + id })
}
