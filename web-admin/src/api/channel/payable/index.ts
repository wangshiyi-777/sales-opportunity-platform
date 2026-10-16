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
}

export const PayableApi = {
  list: async (status?: 'open' | 'paid'): Promise<Payable[]> =>
    await request.get({ url: `/channel/payable/list`, params: { status } }),
  due: async (): Promise<Payable[]> => await request.get({ url: `/channel/payable/due` }),
  create: async (data: Payable) => await request.post({ url: `/channel/payable/create`, data }),
  update: async (data: Payable) => await request.put({ url: `/channel/payable/update`, data }),
  remove: async (id: number) => await request.delete({ url: `/channel/payable/delete?id=` + id })
}
