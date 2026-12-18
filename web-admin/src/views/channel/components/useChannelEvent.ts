/**
 * 业务事件（channel_event）的中文展示：动作、对象类型、字段变化。
 *
 * 商机详情的时间线和「设置与其他 → 系统日志」共用这一份，
 * 免得英文码（stale_opportunity / cancel / task…）漏到界面上（样稿 04 的规则）。
 */
import { getDictLabel } from '@/utils/dict'
import { formatMoneyExact } from './useChannelFormat'
import { RISK_META } from './riskActions'

export type ChannelTagType = 'primary' | 'success' | 'info' | 'warning' | 'danger'

/** 事件动作 → 中文名 + 颜色 + 图标 */
export const ACTION_META: Record<
  string,
  { label: string; color: ChannelTagType; tagType: ChannelTagType; icon: string }
> = {
  create: { label: '创建', color: 'primary', tagType: 'primary', icon: 'ep:plus' },
  save_draft: { label: '保存草稿', color: 'info', tagType: 'info', icon: 'ep:edit-pen' },
  change_stage: { label: '阶段变更', color: 'primary', tagType: 'primary', icon: 'ep:switch' },
  change_status: { label: '状态变更', color: 'warning', tagType: 'warning', icon: 'ep:refresh' },
  sign: { label: '合同签署', color: 'success', tagType: 'success', icon: 'ep:stamp' },
  confirm: { label: '确认', color: 'success', tagType: 'success', icon: 'ep:circle-check' },
  allocate: { label: '核销', color: 'success', tagType: 'success', icon: 'ep:money' },
  reverse: { label: '冲销', color: 'danger', tagType: 'danger', icon: 'ep:refresh-left' },
  link_party: { label: '关联参与方', color: 'info', tagType: 'info', icon: 'ep:connection' },
  link_relation: { label: '关联合同', color: 'info', tagType: 'info', icon: 'ep:link' },
  share: { label: '共享', color: 'info', tagType: 'info', icon: 'ep:share' },
  void: { label: '作废', color: 'danger', tagType: 'danger', icon: 'ep:circle-close' },
  delete: { label: '删除', color: 'danger', tagType: 'danger', icon: 'ep:delete' },
  update: { label: '修改', color: 'info', tagType: 'info', icon: 'ep:edit' },
  relate: { label: '关联合同', color: 'info', tagType: 'info', icon: 'ep:link' },
  unlink_party: { label: '解除主体', color: 'info', tagType: 'info', icon: 'ep:remove' },
  supersede: { label: '版本被替代', color: 'info', tagType: 'info', icon: 'ep:files' },
  trigger_receivable: {
    label: '触发应收',
    color: 'warning',
    tagType: 'warning',
    icon: 'ep:alarm-clock'
  },
  reset_receivable: {
    label: '撤回应收',
    color: 'warning',
    tagType: 'warning',
    icon: 'ep:refresh-left'
  },
  invalidate_acceptance: {
    label: '验收失效',
    color: 'danger',
    tagType: 'danger',
    icon: 'ep:warning'
  },
  approve: { label: '审批', color: 'success', tagType: 'success', icon: 'ep:select' },
  send: { label: '发送', color: 'primary', tagType: 'primary', icon: 'ep:promotion' },
  cancel: { label: '取消', color: 'info', tagType: 'info', icon: 'ep:close' },
  reopen: { label: '重新打开', color: 'warning', tagType: 'warning', icon: 'ep:refresh' },
  issue: { label: '开票', color: 'success', tagType: 'success', icon: 'ep:tickets' },
  accept_with_blockers: { label: '带问题验收', color: 'warning', tagType: 'warning', icon: 'ep:document' },
  adopt: { label: '采纳', color: 'success', tagType: 'success', icon: 'ep:document' },
  annual: { label: '按年合同', color: 'info', tagType: 'info', icon: 'ep:document' },
  attach_project: { label: '挂到项目', color: 'info', tagType: 'info', icon: 'ep:document' },
  calibrate_man_days: { label: '校准人天', color: 'info', tagType: 'info', icon: 'ep:document' },
  collection_log: { label: '催款记录', color: 'info', tagType: 'info', icon: 'ep:document' },
  complete: { label: '完成', color: 'success', tagType: 'success', icon: 'ep:document' },
  confirm_pay: { label: '确认付款', color: 'success', tagType: 'success', icon: 'ep:document' },
  confirm_receipt: { label: '确认到账', color: 'success', tagType: 'success', icon: 'ep:document' },
  create_internal: { label: '登记内部项目', color: 'primary', tagType: 'primary', icon: 'ep:document' },
  debt_exempt: { label: '不计欠款', color: 'info', tagType: 'info', icon: 'ep:document' },
  delivery_item_create: { label: '登记交付事项', color: 'primary', tagType: 'primary', icon: 'ep:document' },
  delivery_item_from_inbox: { label: '收件转交付事项', color: 'primary', tagType: 'primary', icon: 'ep:document' },
  delivery_item_gate: { label: '范围拍板', color: 'warning', tagType: 'warning', icon: 'ep:document' },
  detach_project: { label: '取消挂接', color: 'info', tagType: 'info', icon: 'ep:document' },
  import: { label: '导入', color: 'primary', tagType: 'primary', icon: 'ep:document' },
  import_revert: { label: '撤销导入', color: 'danger', tagType: 'danger', icon: 'ep:document' },
  import_update: { label: '导入更新', color: 'primary', tagType: 'primary', icon: 'ep:document' },
  issue_invoice: { label: '开票', color: 'success', tagType: 'success', icon: 'ep:document' },
  member_share_freeze: { label: '冻结成员产出', color: 'info', tagType: 'info', icon: 'ep:document' },
  not_arrived: { label: '标记未到账', color: 'warning', tagType: 'warning', icon: 'ep:document' },
  onsite_feedback: { label: '现场反馈', color: 'info', tagType: 'info', icon: 'ep:document' },
  opportunity_converted_to_project: { label: '商机转项目', color: 'primary', tagType: 'primary', icon: 'ep:document' },
  proof: { label: '凭证', color: 'info', tagType: 'info', icon: 'ep:document' },
  recognize_confirm: { label: '识别确认', color: 'success', tagType: 'success', icon: 'ep:document' },
  recompute_status: { label: '重算状态', color: 'info', tagType: 'info', icon: 'ep:document' },
  red_offset: { label: '红冲', color: 'danger', tagType: 'danger', icon: 'ep:document' },
  reorder: { label: '调整顺序', color: 'info', tagType: 'info', icon: 'ep:document' },
  schedule: { label: '排期', color: 'info', tagType: 'info', icon: 'ep:document' },
  scope_sync: { label: '同步范围', color: 'info', tagType: 'info', icon: 'ep:document' },
  setup: { label: '立项', color: 'primary', tagType: 'primary', icon: 'ep:document' },
  signed: { label: '签署', color: 'success', tagType: 'success', icon: 'ep:document' },
  start: { label: '开始', color: 'info', tagType: 'info', icon: 'ep:document' },
  update_prices: { label: '改价格', color: 'warning', tagType: 'warning', icon: 'ep:document' },
  update_settlement: { label: '改结算价', color: 'warning', tagType: 'warning', icon: 'ep:document' },
  update_invoice_no: { label: '改发票号', color: 'info', tagType: 'info', icon: 'ep:document' },
  view_raw_file: { label: '查看原始文件', color: 'info', tagType: 'info', icon: 'ep:document' },
  win_card: { label: '拿单卡', color: 'primary', tagType: 'primary', icon: 'ep:document' },
}

export const actionMeta = (action?: string | { action?: string | null } | null) => {
  const key = typeof action === 'string' ? action : (action?.action ?? '')
  return (
    ACTION_META[key] ?? {
      label: key || '事件',
      color: 'info' as ChannelTagType,
      tagType: 'info' as ChannelTagType,
      icon: 'ep:info-filled'
    }
  )
}

/** 事件对象类型 → 中文名 */
export const TARGET_LABEL: Record<string, string> = {
  opportunity: '商机',
  contract: '合同',
  project: '项目',
  change: '变更',
  acceptance: '验收',
  receivable_plan: '应收计划',
  receipt: '到账',
  receipt_allocation: '核销',
  requirement: '需求',
  solution_version: '方案',
  quote_version: '报价',
  follow_up: '跟进',
  contract_adjustment: '合同调整',
  task: '待办',
  party: '参与方',
  notification_draft: '外部消息',
  invoice: '开票',
  // 下面几类后端事件也在用，补中文名，避免系统日志里露出英文码
  price_evidence: '价格凭证',
  share_link: '分享链接',
  retained_profit: '留存利润',
  collection_fee: '通道费',
  receivable_collection: '催收记录',
  receivable_deduction: '平账扣减',
  finance_instruction: '财务指令',
  inbox_item: '收件',
  end_customer_payment: '最终客户付款',
  dev_repository: '代码仓库',
  import_clue: '导入线索',
  payable: '应付',
  cost: '成本'
}
export const targetLabel = (targetType?: string | null) =>
  targetType ? (TARGET_LABEL[targetType] ?? targetType) : ''

/** 对象类型 → 状态字典（把 status 值翻成中文） */
export const STATUS_DICT: Record<string, string> = {
  contract: 'channel_contract_status',
  project: 'channel_project_status',
  receipt: 'channel_receipt_status',
  receivable_plan: 'channel_receivable_plan_status',
  change: 'channel_change_status',
  acceptance: 'channel_acceptance_status',
  requirement: 'channel_requirement_status',
  solution_version: 'channel_solution_version_status',
  quote_version: 'channel_quote_version_status',
  contract_adjustment: 'channel_contract_adjustment_status',
  task: 'channel_task_status',
  receipt_allocation: 'channel_receipt_allocation_status'
}

/** 变更字段 → 中文名。没在这里登记过的字段一律不显示（避免 token / expiresTime 这种原始字段名漏到界面上） */
export const STATE_LABEL: Record<string, string> = {
  stage: '阶段',
  status: '状态',
  role: '角色',
  amount: '金额',
  partyId: '主体',
  contractId: '合同',
  kind: '类型',
  type: '类型',
  name: '名称',
  signedDate: '签约日期',
  signDueDate: '应签日期',
  effectiveDate: '生效日期',
  endDate: '到期日',
  annual: '按年',
  accessLevel: '访问级别',
  thresholdDays: '阈值天数',
  repeatIntervalDays: '重复间隔',
  enabled: '启用',
  nextFollowUpTime: '下次跟进时间',
  // 事件快照里实际会出现的其余字段：不补中文名，它们会因「只显示登记过的字段」被整行吞掉
  reason: '原因',
  version: '版本',
  count: '数量'
}

export const parseState = (json?: string | null): Record<string, any> => {
  if (!json) return {}
  try {
    const value = JSON.parse(json)
    return value && typeof value === 'object' ? value : {}
  } catch {
    return {}
  }
}

/** 字段值翻中文；主体/合同名要调用方提供（要查名称缓存） */
export const friendlyValue = (
  key: string,
  value: any,
  targetType: string | undefined,
  resolve: { partyName: (id: any) => string; contractName: (id: any) => string }
): string => {
  if (value === null || value === undefined || value === '') return '—'
  if (key === 'stage') return getDictLabel('channel_opportunity_stage', value) || String(value)
  if (key === 'status')
    return getDictLabel(STATUS_DICT[targetType ?? ''] ?? '', value) || String(value)
  if (key === 'role') return getDictLabel('channel_opportunity_party_role', value) || String(value)
  if (key === 'amount') return formatMoneyExact(value)
  if (key === 'partyId') return resolve.partyName(value)
  if (key === 'contractId') return resolve.contractName(value)
  // 提醒类型：别把 stale_opportunity 这种英文码漏到界面上
  if (key === 'type') return RISK_META[String(value)]?.label ?? String(value)
  // 布尔值别出 true / false
  if (typeof value === 'boolean') return value ? '是' : '否'
  return String(value)
}

/** 事件前后快照 → 「字段 从 → 到」列表 */
export const statePairs = (
  event: { beforeState?: string | null; afterState?: string | null; targetType?: string },
  resolve: { partyName: (id: any) => string; contractName: (id: any) => string }
) => {
  const before = parseState(event.beforeState)
  const after = parseState(event.afterState)
  const keys = Array.from(new Set([...Object.keys(before), ...Object.keys(after)]))
  return keys
    // 只显示登记过中文名的字段：token / expiresTime / share_link 这类原始字段名不给人看
    .filter((key) => STATE_LABEL[key] !== undefined)
    .map((key) => ({
      label: STATE_LABEL[key],
      from: friendlyValue(key, before[key], event.targetType, resolve),
      to: friendlyValue(key, after[key], event.targetType, resolve)
    }))
    .filter((pair) => !(pair.from === '—' && pair.to === '—'))
}
