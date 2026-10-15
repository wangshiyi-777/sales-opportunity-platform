/** 对账单样式：页面预览与打印共用（打印时整段写进新窗口） */
export const STATEMENT_CSS = `
.st { color: #1f2329; font-size: 13px; line-height: 1.6; background: #fff; padding: 28px 32px; max-width: 900px; margin: 0 auto;
  font-family: -apple-system, 'PingFang SC', 'Microsoft YaHei', sans-serif; }
.st h1 { margin: 0 0 4px; font-size: 22px; text-align: center; letter-spacing: 4px; }
.st .st-meta { display: flex; flex-wrap: wrap; justify-content: space-between; gap: 4px 16px; margin: 12px 0 16px; font-size: 13px; }
.st h2 { margin: 18px 0 6px; font-size: 14px; border-left: 3px solid #1f2329; padding-left: 8px; }
.st table { width: 100%; border-collapse: collapse; font-size: 12px; }
.st th, .st td { border: 1px solid #c9cdd4; padding: 5px 6px; }
.st th { background: #f2f3f5; font-weight: 600; }
.st td.n, .st th.n { text-align: right; font-variant-numeric: tabular-nums; white-space: nowrap; }
.st tfoot td { font-weight: 600; background: #fafafa; }
.st .st-total { margin-top: 14px; padding: 10px 12px; border: 2px solid #1f2329; display: flex; flex-wrap: wrap; gap: 4px 24px; font-size: 14px; }
.st .st-total b { font-size: 18px; }
.st .st-muted { color: #646a73; font-size: 12px; }
.st .st-notes { margin: 8px 0 0; padding-left: 18px; font-size: 12px; color: #646a73; }
.st .st-sign { display: grid; grid-template-columns: 1fr 1fr; gap: 24px; margin-top: 28px; font-size: 13px; }
.st .st-sign div { border-top: 1px solid #c9cdd4; padding-top: 8px; min-height: 70px; }
@media print { body { margin: 0; } .st { padding: 0; max-width: none; } @page { size: A4; margin: 14mm; } }
`

let injected = false
/** 页面上预览时注入一次样式 */
export const ensureStatementStyle = () => {
  if (injected || typeof document === 'undefined') return
  const style = document.createElement('style')
  style.setAttribute('data-statement', '')
  style.textContent = STATEMENT_CSS
  document.head.appendChild(style)
  injected = true
}

/** 新窗口打印（可在打印对话框里另存为 PDF） */
export const printStatement = (html: string, title: string) => {
  const win = window.open('', '_blank')
  if (!win) return false
  win.document.write(
    `<!doctype html><html><head><meta charset="utf-8"><title>${title}</title><style>${STATEMENT_CSS}</style></head><body>${html}</body></html>`
  )
  win.document.close()
  win.focus()
  setTimeout(() => win.print(), 300)
  return true
}

/** 金额：元，两位小数，千分位 */
export const yuan = (value?: number | string | null) => {
  if (value === null || value === undefined || value === '') return '—'
  const n = Number(value)
  return Number.isNaN(n)
    ? '—'
    : n.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}
