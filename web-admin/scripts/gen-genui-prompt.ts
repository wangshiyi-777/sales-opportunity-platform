/**
 * 生成后端渠道助手的 GenUI 提示词：
 *   src/views/channel/components/agent/genui/library.ts 的 GENUI_PROMPT
 *   → backend/sales-module-agent/src/main/resources/prompts/agents/channel-assistant.genui.md
 *
 * 只写这一个文件，不改 channel-assistant.system.md，也不动任何 Java 代码。
 * 组件白名单只有一处定义（library.ts），所以连续跑两次不会有额外 diff。
 */
import { writeFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { GENUI_PROMPT } from '../src/views/channel/components/agent/genui/library'

const target = resolve(
  process.cwd(),
  '../backend/sales-module-agent/src/main/resources/prompts/agents/channel-assistant.genui.md'
)

const content = GENUI_PROMPT.trimEnd() + '\n'
writeFileSync(target, content, 'utf8')
console.log('genui prompt written:', target, content.length, 'chars')
