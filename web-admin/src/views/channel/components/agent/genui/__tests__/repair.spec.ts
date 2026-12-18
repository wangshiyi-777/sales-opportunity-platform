import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { describe, expect, it } from 'vitest'
import { createParser } from '@openuidev/vue-lang'
import { genuiLibrary } from '../library'
import { extractGenuiPlainText, repairGenuiProgram } from '../plainText'

/** 线上实测（2026-12-18）：模型在最后一个 Button 漏写了一个 `)`，整段解析失败、界面露出源码 */
const broken = readFileSync(resolve(__dirname, 'fixture-missing-paren.txt'), 'utf8').trim()

describe('repairGenuiProgram', () => {
  const parser = createParser(genuiLibrary.toJSONSchema(), 'Stack')

  it('原样程序解析报错（参数错位），补括号后解析干净', () => {
    const before: any = parser.parse(broken)
    expect(before.meta.errors.length).toBeGreaterThan(0)
    const after: any = parser.parse(repairGenuiProgram(broken))
    expect(after.root).toBeTruthy()
    expect(after.meta.errors).toEqual([])
    expect(after.meta.incomplete).toBe(false)
  })

  it('配平的程序原样返回，字符串里的括号不受影响', () => {
    const ok = 'root = Stack([Text("合计（含税）(估) [示例]", "title")], "column", "m")'
    expect(repairGenuiProgram(ok)).toBe(ok)
  })

  it('解析失败时的回退文本不含源码语法', () => {
    const text = extractGenuiPlainText(broken)
    expect(text).not.toMatch(/root\s*=|@ToAssistant|Stack\(/)
    expect(text).toContain('签了合同还没回完款')
  })
})
