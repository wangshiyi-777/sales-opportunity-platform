import request from '@/config/axios'

export const ChannelExportApi = {
  /** 导出欠款/项目清单 Excel，channelPartyId 为空导出全部 */
  exportDebt: async (channelPartyId?: number) => {
    return await request.download({ url: `/channel/export/debt-excel`, params: { channelPartyId } })
  }
}
