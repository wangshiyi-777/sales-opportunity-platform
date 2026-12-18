import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { createParser } from '@openuidev/vue-lang'
import { describe, expect, it } from 'vitest'
import { GENUI_COMPONENT_NAMES, GENUI_EXAMPLES, GENUI_PROMPT, genuiLibrary } from '../library'

const promptPath = resolve(
  __dirname,
  '../../../../../../../../backend/sales-module-agent/src/main/resources/prompts/agents/channel-assistant.genui.md'
)

describe('genuiLibrary', () => {
  it('注册组件白名单恰好 8 个', () => {
    expect(Object.keys(genuiLibrary.components).sort()).toEqual([...GENUI_COMPONENT_NAMES].sort())
    expect(GENUI_COMPONENT_NAMES).toHaveLength(8)
  })

  it('根组件是 Stack', () => {
    expect(genuiLibrary.root).toBe('Stack')
  })
})

describe('GENUI_EXAMPLES', () => {
  it('至少覆盖 3 类示例', () => {
    expect(GENUI_EXAMPLES.length).toBeGreaterThanOrEqual(3)
  })

  it('全部能被真实 parser 零报错解析', () => {
    const parser = createParser(genuiLibrary.toJSONSchema(), 'Stack')
    GENUI_EXAMPLES.forEach((code, index) => {
      const result = parser.parse(code)
      const errors = result.meta.errors ?? []
      expect(
        errors.map((error) => error.message),
        'example #' + (index + 1)
      ).toEqual([])
      expect(result.root, 'example #' + (index + 1)).toBeTruthy()
    })
  })
})

describe('GENUI_PROMPT', () => {
  it('与后端 channel-assistant.genui.md 严格一致（连续生成无额外 diff）', () => {
    const onDisk = readFileSync(promptPath, 'utf8')
    expect(GENUI_PROMPT.trim()).toBe(onDisk.trim())
  })

  it('提示词包含四零禁令里最关键的几条硬规则', () => {
    expect(GENUI_PROMPT).toContain('root = Stack')
    expect(GENUI_PROMPT).toContain('yuan')
    expect(GENUI_PROMPT).toContain('null')
    expect(GENUI_PROMPT).toContain('Emoji')
  })
})
