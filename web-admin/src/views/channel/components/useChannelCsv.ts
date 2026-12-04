/**
 * 渠道页面通用的 CSV 下载：财务对账要把数据落到 Excel 里逐笔核，
 * 这里统一处理转义与 BOM（Excel 双击打开中文不乱码），避免每个页面各写一份。
 */
export const downloadCsv = (filename: string, header: string[], rows: (string | number | null | undefined)[][]) => {
  const escape = (value: string | number | null | undefined) => {
    const text = value === null || value === undefined ? '' : String(value)
    return /[",\n\r]/.test(text) ? `"${text.replace(/"/g, '""')}"` : text
  }
  const lines = [header.map(escape).join(','), ...rows.map((row) => row.map(escape).join(','))]
  const blob = new Blob(['\uFEFF' + lines.join('\r\n')], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `${filename}-${new Date().toISOString().slice(0, 10)}.csv`
  link.click()
  URL.revokeObjectURL(url)
}
