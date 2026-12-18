/**
 * 正文里的金额补千分位。
 *
 * 后端生成的复盘正文、风险原因、看板「卡在哪」等是一整段话，
 * 里面会直接写出 `150100.00 元` 这种没有千分位的数字。
 * 前端不能改后端拼好的句子，只能在展示时把这些数字规整成 `150,100.00 元`，
 * 与表格里的精确金额口径保持一致。
 *
 * 只处理「四位数以上的整数部分」：日期（2026-05-07）、时间（09:00）、
 * 编号（9101）、百分比都不会被误伤。
 */
const NUM_RE = /\d{4,}(?:\.\d+)?/g

export const tidyAmounts = (text?: string | null): string => {
  if (!text) return ''
  return text.replace(NUM_RE, (match, offset: number, whole: string) => {
    const prev = whole.charAt(offset - 1)
    const next = whole.charAt(offset + match.length)
    // 前后紧贴数字/小数点/负号/日期分隔符的一律不动（避免拆坏日期、小数、编号）
    if (/[\d.,/:\-A-Za-z_]/.test(prev) || /[\d/:\-A-Za-z_]/.test(next)) return match
    // 只动后面紧跟「元」的数字（允许一个空格）：编号如 OPP20261217、手机号、条数一律不碰
    if (!/^\s?元/.test(whole.slice(offset + match.length, offset + match.length + 2))) return match
    const [intPart, dec = ''] = match.split('.')
    // 四位整数不补逗号（金额没意义，编号更不该动）；带小数则补
    if (intPart.length < 5 && !dec) return match
    const grouped = intPart.replace(/\B(?=(\d{3})+(?!\d))/g, ',')
    if (!dec) return grouped
    // 金额一律两位小数：2203.9 元 要显示成 2,203.90 元
    return `${grouped}.${dec.padEnd(2, '0').slice(0, 2)}`
  })
}
