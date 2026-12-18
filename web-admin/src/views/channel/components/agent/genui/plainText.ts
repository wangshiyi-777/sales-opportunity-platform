/**
 * OpenUI Lang 程序的纯文本化：
 *   1. 判断一段助手文本是「OpenUI Lang 程序」/「还没开始写」/「普通 Markdown」；
 *   2. 把程序里的可见文案（Text / Stat / Table / Chart / Button）抽成可直接粘到微信的纯文本。
 *
 * 铁律：抽出来的文本里绝不出现 `root =`、`@ToAssistant` 这类源码语法；
 * 金额一律走 formatWan，null（已脱敏 / 无权查看）显 `—`，绝不当 0 参与计算。
 */
import { formatWan } from '../../useChannelFormat'

const FENCE_LANG = '```openui-lang'
const COMPONENTS = new Set(['Stack', 'Card', 'Text', 'Stat', 'Series', 'Chart', 'Table', 'Button'])

/** 剥掉首尾可选的 ```openui-lang / ``` 代码围栏 */
export const stripGenuiFence = (text: string): string => {
  let out = (text ?? '').trim()
  if (!out.includes('```')) return out
  out = out.replace(/^```[a-zA-Z-]*[ \t]*\r?\n?/, '')
  out = out.replace(/\r?\n?```\s*$/, '')
  return out.trim()
}

/** 助手文本当前处于哪种状态：已是一段程序 / 正在写程序开头 / 普通 Markdown */
export const genuiState = (text: string): 'genui' | 'pending' | 'markdown' => {
  const raw = (text ?? '').trim()
  if (!raw) return 'markdown'
  const stripped = stripGenuiFence(raw)
  // 先判「还没写出来的开头」：'root =' 本身也命中下面的正则，但它是空程序，要显示骨架而不是渲染
  if (raw.length <= 16) {
    if ('root ='.startsWith(stripped) || FENCE_LANG.startsWith(raw)) return 'pending'
    if (FENCE_LANG.startsWith(stripped)) return 'pending'
  }
  if (/^\s*root\s*=/.test(stripped)) return 'genui'
  return 'markdown'
}

export const isGenuiText = (text: string): boolean => genuiState(text) === 'genui'

/**
 * 补齐模型漏写的括号：模型偶尔少写一个 `)`（线上实测：`Button("…", @ToAssistant("…")], …`），
 * 解析器整段失败，界面只能退回显示源码。这里在字符串之外按栈匹配 ( [ {，
 * 遇到对不上的右括号先补上缺的，结尾再把没闭合的补齐。括号本来就配平的程序原样返回。
 */
export const repairGenuiProgram = (code: string): string => {
  const pairs: Record<string, string> = { '(': ')', '[': ']', '{': '}' }
  const closers = new Set([')', ']', '}'])
  const stack: string[] = []
  let out = ''
  let inString = false
  for (let i = 0; i < code.length; i++) {
    const ch = code[i]
    if (inString) {
      out += ch
      if (ch === '\\') {
        out += code[++i] ?? ''
      } else if (ch === '"') {
        inString = false
      }
      continue
    }
    if (ch === '"') {
      inString = true
      out += ch
      continue
    }
    if (pairs[ch]) {
      stack.push(pairs[ch])
      out += ch
      continue
    }
    if (closers.has(ch)) {
      if (!stack.includes(ch)) continue // 多出来的右括号直接丢掉
      while (stack.length && stack[stack.length - 1] !== ch) out += stack.pop()
      stack.pop()
      out += ch
      continue
    }
    out += ch
  }
  if (inString) out += '"'
  while (stack.length) out += stack.pop()
  return out
}

/** 在括号内按顶层逗号 / 换行切分（忽略字符串与嵌套括号） */
const splitTopLevel = (inner: string, byNewline = false): string[] => {
  const out: string[] = []
  let depth = 0
  let inString = false
  let quote = ''
  let cur = ''
  const push = () => {
    if (cur.trim()) out.push(cur.trim())
    cur = ''
  }
  for (let i = 0; i < inner.length; i++) {
    const ch = inner[i]
    if (inString) {
      cur += ch
      if (ch === '\\') {
        cur += inner[++i] ?? ''
        continue
      }
      if (ch === quote) inString = false
      continue
    }
    if (ch === '"' || ch === "'") {
      inString = true
      quote = ch
      cur += ch
      continue
    }
    if (ch === '(' || ch === '[' || ch === '{') depth++
    else if (ch === ')' || ch === ']' || ch === '}') depth--
    if (depth === 0 && (ch === ',' || (byNewline && ch === '\n'))) {
      push()
      continue
    }
    cur += ch
  }
  push()
  return out
}

const unquote = (raw: string): string => {
  const s = (raw ?? '').trim()
  if (s.length >= 2 && ((s[0] === '"' && s.endsWith('"')) || (s[0] === "'" && s.endsWith("'")))) {
    return s
      .slice(1, -1)
      .replace(/\\n/g, '\n')
      .replace(/\\"/g, '"')
      .replace(/\\'/g, "'")
      .replace(/\\\\/g, '\\')
  }
  return s
}

const arrayItems = (raw: string): string[] => {
  const s = (raw ?? '').trim()
  return s.startsWith('[') && s.endsWith(']') ? splitTopLevel(s.slice(1, -1)) : []
}

const matchKey = (raw: string, key: string): string => {
  const re = new RegExp(`["']?${key}["']?\\s*:\\s*("(?:[^"\\\\]|\\\\.)*"|'(?:[^'\\\\]|\\\\.)*')`)
  const m = re.exec(raw ?? '')
  return m ? m[1] : ''
}

/** `Name(` 开头才当作组件调用，取出括号内的实参串 */
const parseCall = (src: string): { name: string; args: string[] } | null => {
  const s = (src ?? '').trim()
  const m = /^([A-Z][\w$]*)\s*\(/.exec(s)
  if (!m || !COMPONENTS.has(m[1])) return null
  const open = m[0].length - 1
  let depth = 0
  let inString = false
  let quote = ''
  for (let i = open; i < s.length; i++) {
    const ch = s[i]
    if (inString) {
      if (ch === '\\') {
        i++
        continue
      }
      if (ch === quote) inString = false
      continue
    }
    if (ch === '"' || ch === "'") {
      inString = true
      quote = ch
      continue
    }
    if (ch === '(') depth++
    else if (ch === ')') {
      depth--
      if (depth === 0) return { name: m[1], args: splitTopLevel(s.slice(open + 1, i)) }
    }
  }
  return { name: m[1], args: splitTopLevel(s.slice(open + 1)) }
}

const splitStatements = (src: string): string[] => splitTopLevel(src, true)

/** 语句名 → 右侧表达式，用于解析 `a = Card(...)` 这类变量引用 */
const buildEnv = (src: string): Map<string, string> => {
  const env = new Map<string, string>()
  for (const line of splitStatements(src)) {
    const m = /^\s*([A-Za-z_$][\w$]*)\s*=([\s\S]*)$/.exec(line)
    if (m) env.set(m[1], m[2].trim())
  }
  return env
}

const resolveLiteral = (raw: string, env: Map<string, string>, depth = 0): string => {
  const s = (raw ?? '').trim()
  if (!s || s === 'null' || s === 'undefined') return ''
  if (s.startsWith('"') || s.startsWith("'")) return unquote(s)
  if (depth < 12 && /^[A-Za-z_$][\w$]*$/.test(s) && env.has(s)) {
    return resolveLiteral(env.get(s)!, env, depth + 1)
  }
  return s
}

const formatValue = (raw: string, env: Map<string, string>, unit?: string): string => {
  const lit = resolveLiteral(raw, env)
  if (!lit) return '—'
  const num = Number(lit)
  if (unit === 'yuan') return Number.isFinite(num) ? formatWan(num, '—') : '—'
  return lit
}

const describeValue = (raw: string, env: Map<string, string>, depth = 0): string[] => {
  const s = (raw ?? '').trim()
  if (!s || depth > 14) return []
  if (s.startsWith('[') && s.endsWith(']')) {
    return splitTopLevel(s.slice(1, -1)).flatMap((item) => describeValue(item, env, depth + 1))
  }
  const call = parseCall(s)
  if (call) return describeCall(call, env, depth + 1)
  if (/^[A-Za-z_$][\w$]*$/.test(s) && env.has(s)) return describeValue(env.get(s)!, env, depth + 1)
  return []
}

const describeCall = (
  call: { name: string; args: string[] },
  env: Map<string, string>,
  depth: number
): string[] => {
  const args = call.args
  const txt = (index: number) => resolveLiteral(args[index] ?? '', env)
  switch (call.name) {
    case 'Text':
      return [txt(0)]
    case 'Stat': {
      const label = txt(0)
      const value = formatValue(args[1] ?? '', env, txt(4))
      const hint = txt(2)
      return [hint ? `${label}：${value}（${hint}）` : `${label}：${value}`]
    }
    case 'Button':
      return [`[${txt(0)}]`]
    case 'Series': {
      const values = arrayItems(args[1] ?? '').map((v) => formatValue(v, env))
      return [`${txt(0)}：${values.join('、')}`]
    }
    case 'Card': {
      const title = txt(1)
      return [...(title ? [title] : []), ...describeValue(args[0] ?? '', env, depth)]
    }
    case 'Stack':
      return describeValue(args[0] ?? '', env, depth)
    case 'Table': {
      const columns = arrayItems(args[0] ?? '').map((item) => ({
        title: unquote(matchKey(item, 'title')),
        unit: unquote(matchKey(item, 'unit'))
      }))
      const lines: string[] = []
      const header = columns.map((c) => c.title).filter(Boolean)
      if (header.length) lines.push(header.join(' | '))
      for (const row of arrayItems(args[1] ?? '')) {
        const cells = arrayItems(row).map((cell, index) =>
          formatValue(cell, env, columns[index]?.unit)
        )
        if (cells.length) lines.push(cells.join(' | '))
      }
      return lines
    }
    case 'Chart': {
      const unit = txt(5)
      const title = txt(1)
      const series = describeValue(args[3] ?? '', env, depth)
      const labels = arrayItems(args[2] ?? '').map((l) => resolveLiteral(l, env))
      const values = arrayItems(args[4] ?? '').map((v) => formatValue(v, env, unit))
      const lines: string[] = []
      if (title) lines.push(title)
      if (series.length) lines.push(...series)
      else if (values.length) {
        lines.push(values.map((v, i) => (labels[i] ? `${labels[i]} ${v}` : v)).join('、'))
      }
      return lines
    }
    default:
      return []
  }
}

/** 把一段 OpenUI Lang 程序抽成纯文本（非程序则剥围栏后原样返回） */
export const extractGenuiPlainText = (text: string): string => {
  // 先补漏写的括号：括号错位时按顶层逗号切分会把整段当成一个值，抽出来的就是源码本身
  const stripped = repairGenuiProgram(stripGenuiFence(text))
  const env = buildEnv(stripped)
  const lines = describeValue(env.get('root') ?? stripped, env).filter((line) => line.trim())
  return lines.length ? lines.join('\n').trim() : stripped
}

/** 逐段把文本片段转成纯文本，供「复制 / 记入问答留痕」共用 */
export const segmentsPlainText = (segments: { kind: string; text?: string }[]): string => {
  return (segments ?? [])
    .filter((segment) => segment.kind === 'text' && segment.text)
    .map((segment) => {
      const raw = segment.text ?? ''
      return isGenuiText(raw) ? extractGenuiPlainText(raw) : raw
    })
    .filter((text) => text.trim())
    .join('\n\n')
}
