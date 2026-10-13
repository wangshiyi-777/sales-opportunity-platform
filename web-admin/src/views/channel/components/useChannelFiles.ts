/**
 * 渠道业务附件（infra_file 编号数组）工具。
 *
 * 后端 channel 各业务的 attachmentFileIds 字段存储的是 infra_file 的编号 JSON 数组（如 `[1,2]`），
 * 且仅接受「当前用户创建且有效」的文件编号。本工具负责：
 * 1. 编号数组与 JSON 字符串互转；
 * 2. 通过平台文件接口上传并解析出文件编号；
 * 3. 根据编号批量解析文件名 / 下载地址用于展示。
 */
import request from '@/config/axios'
import * as FileApi from '@/api/infra/file'

export interface ChannelFileItem {
  id: number
  name: string
  url: string
}

/** 模块级缓存，避免列表重复请求同一文件 */
const fileCache = new Map<number, ChannelFileItem>()

/** 解析附件编号：兼容 JSON 数组字符串与逗号分隔字符串 */
export const parseFileIds = (value?: string | null): number[] => {
  if (!value) return []
  const toIds = (arr: unknown[]): number[] =>
    arr.map((item) => Number(item)).filter((id) => Number.isInteger(id) && id > 0)
  try {
    const parsed = JSON.parse(value)
    if (Array.isArray(parsed)) return toIds(parsed)
  } catch {
    // 非 JSON，按逗号分隔兜底
  }
  return toIds(value.split(','))
}

/** 序列化为后端要求的 JSON 数组字符串；空数组返回空字符串 */
export const serializeFileIds = (ids: number[]): string => (ids.length ? JSON.stringify(ids) : '')

/** 根据编号解析单个文件信息（带缓存，失败降级展示编号） */
export const resolveChannelFile = async (id: number): Promise<ChannelFileItem> => {
  const cached = fileCache.get(id)
  if (cached) return cached
  try {
    const file: any = await request.get({ url: '/infra/file/get?id=' + id })
    const item: ChannelFileItem = {
      id,
      name: file?.name || `附件 ${id}`,
      url: file?.url || ''
    }
    fileCache.set(id, item)
    return item
  } catch {
    return { id, name: `附件 ${id}`, url: '' }
  }
}

/** 批量解析附件编号 */
export const resolveChannelFiles = async (ids: number[]): Promise<ChannelFileItem[]> => {
  if (!ids.length) return []
  return await Promise.all(ids.map((id) => resolveChannelFile(id)))
}

/**
 * 上传文件到平台文件存储，并解析出 infra_file 编号。
 * 后端 /infra/file/upload 仅返回文件 URL，需再按 URL 反查最新文件记录获得编号。
 */
export const uploadChannelFile = async (file: File): Promise<ChannelFileItem | null> => {
  const res: any = await FileApi.updateFile({ file })
  const url: string = res?.data || ''
  if (!url) return null
  const id = await resolveFileIdByUrl(url)
  if (!id) return null
  const item: ChannelFileItem = { id, name: file.name, url }
  fileCache.set(id, item)
  return item
}

/** 通过文件访问 URL 反查最近上传的文件编号 */
const resolveFileIdByUrl = async (url: string): Promise<number | null> => {
  const page: any = await FileApi.getFilePage({ pageNo: 1, pageSize: 20 })
  const list: ChannelFileItem[] = page?.list ?? []
  const matched = list.find((item) => item.url === url)
  return matched?.id ?? null
}
