/**
 * 片段级纯函数：追加正文、追加说明。
 *
 * 抽成独立模块（不 import 任何接口 / axios）是为了让单测能直接跑，
 * 也保证 pushNote 的口径只有一处。
 */
import { genuiState } from './genui/plainText'
import type { ChatItem } from './agentChatTypes'

/** 把文本追加到末尾的文本片段（没有就新建），保证同一段回答连续渲染 */
export const appendText = (item: ChatItem, text: string) => {
  const last = item.segments[item.segments.length - 1]
  if (last && last.kind === 'text') {
    last.text += text
  } else {
    item.segments.push({ kind: 'text', text })
  }
}

/**
 * 追加一句不计入回答正文的说明（报错、已停止、确认卡加载失败等）。
 *
 * 铁律：最后一段若已经是 OpenUI Lang 程序（genui）或正在生成程序开头（pending），
 * 必须另起一个新文本片段 —— 否则中文说明会被拼进程序源码，整段界面直接解析失败。
 */
export const pushNote = (item: ChatItem, note: string) => {
  const prefix = item.text ? '\n' : ''
  item.text += prefix + note
  const last = item.segments[item.segments.length - 1]
  const lastIsProgram = !!last && last.kind === 'text' && genuiState(last.text) !== 'markdown'
  if (last && last.kind === 'text' && !lastIsProgram) {
    last.text += prefix + note
    return
  }
  item.segments.push({ kind: 'text', text: note })
}
