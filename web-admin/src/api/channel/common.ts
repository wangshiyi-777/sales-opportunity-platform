/** 渠道业务通用请求体：状态操作 */
export interface ChannelStatusRequest {
  id: number
  lockVersion: number
  status: string
  reason?: string
  confirmationEvidence?: string
  confirmedContactId?: number
  signedDate?: string
  attachmentFileIds?: string
  feedbackDueTime?: string
}

/** 渠道业务通用请求体：编号 + 并发版本 */
export interface ChannelIdVersionRequest {
  id: number
  lockVersion: number
}
