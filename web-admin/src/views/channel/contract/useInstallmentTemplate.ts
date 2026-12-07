/**
 * 录本方合同时的「一键按付款比例排多期应收」。
 *
 * 口径（与财务、法务都在用的分期习惯对齐）：
 *  - 3-4-3：首款 / 初验 / 终验，软件交付最常用；
 *  - 5-5：首尾款，短周期小合同；
 *  - 3-6-1：含 10% 质保金，验收后还留一截；
 *  - 100%：一次性付清。
 *
 * 金额怎么分才「严丝合缝」：按分（整数）算，先按比例向下取整，尾差全部压到最后一期——
 * 这样无论合同额是 100.01 还是 33.33，各期加起来都正好等于合同额，不会因为浮点出现 0.01 的差。
 */
export interface InstallmentTemplate {
  key: string
  label: string
  /** 一句话说清适用场景，鼠标悬停可见 */
  hint: string
  /** 百分比，整数相加为 100 */
  ratios: number[]
  /** 各期名称，与 ratios 一一对应 */
  names: string[]
  /** 触发依据：signing 签约即收 / acceptance 验收后收 / date 按日期 */
  triggers: InstallmentTrigger[]
}

export type InstallmentTrigger = 'signing' | 'acceptance' | 'date'

export interface InstallmentRow {
  installmentNo: number
  name: string
  /** 两位小数字符串，直接作为输入框值 */
  amount: string
  ratio: number
  triggerType: InstallmentTrigger
  /** 契约上的「哪件事做完才该收」，保存时进 triggerDescription */
  triggerDescription: string
}

export const INSTALLMENT_TEMPLATES: InstallmentTemplate[] = [
  {
    key: '343',
    label: '3-4-3 首款/初验/终验',
    hint: '软件交付最常见：签了收 30%，初验 40%，终验 30%',
    ratios: [30, 40, 30],
    names: ['首付款', '初验款', '终验款'],
    triggers: ['signing', 'acceptance', 'acceptance']
  },
  {
    key: '55',
    label: '5-5 首尾款',
    hint: '短周期、小额合同：签约一半，验收一半',
    ratios: [50, 50],
    names: ['首付款', '尾款'],
    triggers: ['signing', 'acceptance']
  },
  {
    key: '361',
    label: '3-6-1 含质保金',
    hint: '留 10% 质保金：签约 30%，验收 60%，质保期满 10%',
    ratios: [30, 60, 10],
    names: ['首付款', '验收款', '质保金'],
    triggers: ['signing', 'acceptance', 'date']
  },
  {
    key: '100',
    label: '100% 一次性',
    hint: '一次性付清，只排一期',
    ratios: [100],
    names: ['合同款'],
    triggers: ['signing']
  }
]

const TRIGGER_TEXT: Record<InstallmentTrigger, string> = {
  signing: '签约后按账期支付',
  acceptance: '对应验收通过后按账期支付',
  date: '约定期满后支付'
}

/** 元 → 分（整数），容忍字符串 */
const toCents = (value: string | number) => {
  const text = String(value ?? '').trim()
  if (!text || Number.isNaN(Number(text))) return 0
  return Math.round(Number(text) * 100)
}

const fromCents = (cents: number) => (cents / 100).toFixed(2)

/**
 * 按模板把合同额拆成各期。
 *
 * @param amount 合同有效额（字符串，元）
 * @param template 选中的模板
 * @returns 逐期金额（两位小数），最后一期吃掉尾差
 */
export const splitAmount = (amount: string | number, template: InstallmentTemplate): InstallmentRow[] => {
  const total = toCents(amount)
  const rows: InstallmentRow[] = []
  let allocated = 0
  template.ratios.forEach((ratio, index) => {
    const last = index === template.ratios.length - 1
    // 最后一期用减法兜底：此前各期向下取整之和从总额里扣掉，剩余全给它
    const cents = last ? total - allocated : Math.floor((total * ratio) / 100)
    allocated += cents
    const trigger = template.triggers[index] ?? 'date'
    rows.push({
      installmentNo: index + 1,
      name: template.names[index] ?? `第 ${index + 1} 期`,
      ratio,
      amount: fromCents(Math.max(0, cents)),
      triggerType: trigger,
      triggerDescription: `${template.names[index] ?? '第 ' + (index + 1) + ' 期'}：${TRIGGER_TEXT[trigger]}`
    })
  })
  return rows
}

/** 校验：各期之和必须等于合同额（分维度精确相等） */
export const sumRows = (rows: InstallmentRow[]) =>
  fromCents(rows.reduce((acc, row) => acc + Math.round(Number(row.amount || 0) * 100), 0))

export const rowsMatchAmount = (rows: InstallmentRow[], amount: string | number) =>
  sumRows(rows) === fromCents(toCents(amount))

/** 用户手改金额后重算比例，仅用于展示 */
export const ratioOf = (rows: InstallmentRow[]) => {
  const total = rows.reduce((acc, row) => acc + Number(row.amount || 0), 0)
  if (total <= 0) return rows.map(() => 0)
  return rows.map((row) => Math.round((Number(row.amount || 0) / total) * 1000) / 10)
}
