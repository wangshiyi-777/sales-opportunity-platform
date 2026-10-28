import request from '@/config/axios'

export interface ChannelSearchItem {
  /** opportunity / party / contract / project */
  type: string
  typeLabel: string
  id: number
  title: string
  subtitle?: string | null
  /** 点进去落到哪个列表页（前端会带上 name 筛选） */
  route: string
}

export const ChannelSearchApi = {
  search: async (keyword: string): Promise<ChannelSearchItem[]> =>
    await request.get({ url: '/channel/search', params: { keyword } })
}
