import { describe, expect, it } from 'vitest'
import {
  extractGenuiPlainText,
  genuiState,
  isGenuiText,
  segmentsPlainText,
  stripGenuiFence
} from '../plainText'
import { pushNote } from '../../agentSegments'
import type { ChatItem } from '../../agentChatTypes'

const PROGRAM =
  'root = Stack([Text("电信欠款汇总", "title"), Stat("还欠", 1286000, null, "danger", "yuan"), Table([{"title":"渠道","unit":"text"},{"title":"金额","unit":"yuan"}], [["华东", null],["华南", 56000]]), Button("看华东明细", @ToAssistant("华东逾期明细"))], "column", "m")'

const item = (text: string, segments: ChatItem['segments']): ChatItem => ({
  id: 1,
  role: 'assistant',
  text,
  segments,
  cards: [],
  status: 'done',
  lastSequence: 0
})

describe('stripGenuiFence', () => {
  it('剥掉 openui-lang 围栏与裸围栏', () => {
    expect(
      stripGenuiFence('\u0060\u0060\u0060openui-lang\nroot = Stack([])\n\u0060\u0060\u0060')
    ).toBe('root = Stack([])')
    expect(stripGenuiFence('\u0060\u0060\u0060\nroot = Stack([])')).toBe('root = Stack([])')
    expect(stripGenuiFence('root = Stack([])')).toBe('root = Stack([])')
  })
})

describe('genuiState / isGenuiText', () => {
  it('带围栏与不带围栏都识别为 genui', () => {
    expect(genuiState('root = Stack([])')).toBe('genui')
    expect(genuiState('\u0060\u0060\u0060openui-lang\nroot = Stack([])')).toBe('genui')
    expect(isGenuiText('root = Stack([])')).toBe(true)
  })

  it('还没写出来的开头识别为 pending', () => {
    expect(genuiState('ro')).toBe('pending')
    expect(genuiState('root')).toBe('pending')
    expect(genuiState('root =')).toBe('pending')
    expect(genuiState('\u0060\u0060\u0060open')).toBe('pending')
  })

  it('普通 Markdown 与空串识别为 markdown', () => {
    expect(genuiState('这是普通回答')).toBe('markdown')
    expect(genuiState('')).toBe('markdown')
    expect(isGenuiText('这是普通回答')).toBe(false)
  })
})

describe('extractGenuiPlainText', () => {
  it('抽出可见文案，且不出现源码语法', () => {
    const text = extractGenuiPlainText(PROGRAM)
    expect(text).toContain('电信欠款汇总')
    expect(text).toContain('还欠：128.6')
    expect(text).toContain('看华东明细')
    expect(text).not.toContain('root =')
    expect(text).not.toContain('@ToAssistant')
    expect(text).not.toContain('Stack(')
  })

  it('金额走 formatWan（万元），null 显示 — 绝不当 0', () => {
    const text = extractGenuiPlainText(PROGRAM)
    expect(text).toContain('128.6')
    expect(text).not.toContain('1286000')
    // 表格里的 null 金额必须是破折号，不能是 0 或 0 万
    expect(text).toContain('—')
    expect(text).not.toContain('0\u00A0万')
  })

  it('非程序文本原样返回', () => {
    expect(extractGenuiPlainText('普通的一句话')).toBe('普通的一句话')
  })
})

describe('segmentsPlainText', () => {
  it('忽略工具片段，程序片段转纯文本', () => {
    const text = segmentsPlainText([
      { kind: 'tool' },
      { kind: 'text', text: PROGRAM },
      { kind: 'text', text: '补充一句' }
    ])
    expect(text).toContain('电信欠款汇总')
    expect(text).toContain('补充一句')
    expect(text).not.toContain('root =')
  })
})

describe('pushNote', () => {
  it('最后一段是 genui 程序时另起一段，绝不污染源码', () => {
    const target = item(PROGRAM, [{ kind: 'text', text: PROGRAM }])
    pushNote(target, '（已停止）')
    expect(target.segments).toHaveLength(2)
    expect(target.segments[1]).toEqual({ kind: 'text', text: '（已停止）' })
    // 原程序片段一个字都不能被改
    expect(target.segments[0]).toEqual({ kind: 'text', text: PROGRAM })
    expect(isGenuiText((target.segments[0] as { text: string }).text)).toBe(true)
  })

  it('最后一段是 pending 开头时同样另起一段', () => {
    const target = item('root', [{ kind: 'text', text: 'root' }])
    pushNote(target, '（加载确认卡片失败：x）')
    expect(target.segments).toHaveLength(2)
    expect(target.segments[0]).toEqual({ kind: 'text', text: 'root' })
  })

  it('最后一段是普通 Markdown 时直接追加', () => {
    const target = item('回答', [{ kind: 'text', text: '回答' }])
    pushNote(target, '（已停止）')
    expect(target.segments).toHaveLength(1)
    expect(target.segments[0]).toEqual({ kind: 'text', text: '回答\n（已停止）' })
  })

  it('没有文本片段时新建一段', () => {
    const target = item('', [])
    pushNote(target, '处理失败')
    expect(target.segments).toEqual([{ kind: 'text', text: '处理失败' }])
  })
})
