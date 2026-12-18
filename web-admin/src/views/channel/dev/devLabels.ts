/**
 * 研发模块中文标签与状态色集中定义。
 * 页面上不允许再出现英文状态码，统一从这里取。
 */
import { formatDate, formatPast } from '@/utils/formatTime'

export type TagType = 'success' | 'info' | 'warning' | 'danger' | 'primary' | undefined

/** 仓库匹配状态 */
export const MATCH_STATUS_LABEL: Record<string, string> = {
  unanalyzed: '待分析',
  pending: '待匹配',
  matched: '已挂项目',
  shelved: '已搁置',
  ignored: '已忽略',
  internal: '内部项目'
}
export const matchStatusLabel = (v?: string | null) => (v ? MATCH_STATUS_LABEL[v] ?? v : '—')
export const matchStatusTag = (v?: string | null): TagType =>
  v === 'matched' ? 'success' : v === 'ignored' ? 'info' : v === 'pending' ? 'warning' : undefined

/** 分析状态 */
export const ANALYSIS_STATUS_LABEL: Record<string, string> = {
  none: '未分析',
  queued: '排队中',
  running: '分析中',
  done: '已分析',
  failed: '分析失败'
}
export const analysisStatusLabel = (v?: string | null) => (v ? ANALYSIS_STATUS_LABEL[v] ?? v : '—')
export const analysisStatusTag = (v?: string | null): TagType =>
  v === 'done' ? 'success' : v === 'running' ? 'primary' : v === 'failed' ? 'danger' : 'info'

/** 运行类型 */
export const RUN_TYPE_LABEL: Record<string, string> = {
  catalog_sync: '同步仓库',
  commit_sync: '同步提交',
  analysis: 'AI 分析',
  suggest: '匹配推荐',
  review: 'AI 审查',
  attach: '挂项目'
}
export const runTypeLabel = (v?: string | null) => (v ? RUN_TYPE_LABEL[v] ?? v : '—')

/** 运行状态 */
export const RUN_STATUS_LABEL: Record<string, string> = {
  running: '进行中',
  success: '成功',
  partial: '部分成功',
  failed: '失败',
  skipped: '跳过',
  deferred: '顺延'
}
export const runStatusLabel = (v?: string | null) => (v ? RUN_STATUS_LABEL[v] ?? v : '—')
export const runStatusTag = (v?: string | null): TagType =>
  v === 'success'
    ? 'success'
    : v === 'running'
      ? 'primary'
      : v === 'failed'
        ? 'danger'
        : v === 'partial'
          ? 'warning'
          : 'info'

/** 触发方式 */
export const RUN_TRIGGER_LABEL: Record<string, string> = {
  manual: '手动',
  job: '定时',
  auto: '自动'
}
export const runTriggerLabel = (v?: string | null) => (v ? RUN_TRIGGER_LABEL[v] ?? v : '—')

/** 合并请求状态（Codeup 返回值） */
export const CHANGE_REQUEST_STATE_LABEL: Record<string, string> = {
  UNDER_DEV: '开发中',
  UNDER_REVIEW: '待评审',
  TO_BE_MERGED: '待合并',
  MERGED: '已合并',
  CLOSED: '已关闭'
}
export const changeRequestStateLabel = (v?: string | null) =>
  v ? CHANGE_REQUEST_STATE_LABEL[String(v).toUpperCase()] ?? v : '—'
export const changeRequestStateTag = (v?: string | null): TagType => {
  const key = String(v ?? '').toUpperCase()
  return key === 'MERGED'
    ? 'success'
    : key === 'CLOSED'
      ? 'info'
      : key === 'TO_BE_MERGED'
        ? 'warning'
        : 'primary'
}

/** 审查任务状态 */
export const REVIEW_STATUS_LABEL: Record<string, string> = {
  pending: '待审',
  running: '审查中',
  completed: '已审',
  failed: '审查失败',
  skipped: '已跳过'
}
export const reviewStatusLabel = (v?: string | null) => (v ? REVIEW_STATUS_LABEL[v] ?? v : '未审')

/** 问题严重度 */
export const SEVERITY_LABEL: Record<string, string> = {
  blocker: '严重',
  major: '重要',
  minor: '一般',
  info: '提示'
}
export const severityLabel = (v?: string | null) => (v ? SEVERITY_LABEL[v] ?? v : '—')
export const severityTag = (v?: string | null): TagType =>
  v === 'blocker' ? 'danger' : v === 'major' ? 'warning' : v === 'minor' ? 'primary' : 'info'

/** 问题处理状态 */
export const ISSUE_STATUS_LABEL: Record<string, string> = {
  open: '待处理',
  adopted: '已采纳',
  dismissed: '已驳回',
  fixed: '已修复',
  maybe_fixed: '可能已修复'
}
export const issueStatusLabel = (v?: string | null) => (v ? ISSUE_STATUS_LABEL[v] ?? v : '—')

/** 项目状态 */
export const PROJECT_STATUS_LABEL: Record<string, string> = {
  planned: '未开始',
  delivering: '交付中',
  accepting: '验收中',
  accepted: '已验收',
  closed: '已关闭',
  cancelled: '已取消',
  internal: '内部项目'
}
export const projectStatusLabel = (v?: string | null) => (v ? PROJECT_STATUS_LABEL[v] ?? v : '—')

/** 商机阶段 */
export const OPPORTUNITY_STAGE_LABEL: Record<string, string> = {
  new: '新线索',
  discovery: '需求调研',
  proposal: '方案',
  quotation: '报价',
  negotiation: '谈判',
  won: '赢单待转项目',
  lost: '丢单'
}
export const opportunityStageLabel = (v?: string | null) => (v ? OPPORTUNITY_STAGE_LABEL[v] ?? v : '—')

/** 角色 */
export const ROLE_LABEL: Record<string, string> = {
  前端: '前端',
  后端: '后端',
  小程序: '小程序',
  管理后台: '管理后台',
  接口服务: '接口服务',
  组件库: '组件库',
  脚手架: '脚手架'
}
export const roleLabel = (v?: string | null) => (v ? ROLE_LABEL[v] ?? v : '—')

/**
 * 时间显示：扫读列用相对时间（悬停看完整时间），审计信息用完整时间。
 */
export const relativeTime = (value?: string | null) => (value ? formatPast(value, 'MM-DD') : '—')
export const fullTime = (value?: string | null) => (value ? formatDate(value) : '—')

/** 把握度文字 */
export const confidenceLabel = (value?: number | string | null) => {
  if (value === null || value === undefined || value === '') return '—'
  const num = Number(value)
  if (Number.isNaN(num)) return '—'
  return num >= 0.8 ? '高' : num >= 0.6 ? '中' : '低'
}

/** 文件大小 */
export const formatBytes = (bytes?: number | null) => {
  if (!bytes || bytes <= 0) return '—'
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`
}

/** 研发日志：动作（1.3 动作表） */
export const ACTION_LABEL: Record<string, string> = {
  catalog_sync: '同步仓库目录',
  pull_code: '拉取代码',
  commit_sync: '同步提交',
  analysis: 'AI 分析',
  deep_analysis: '深度分析',
  scope_check: '对照合同范围',
  suggest: '匹配推荐',
  attach: '挂到项目',
  detach: '解除挂载',
  shelve: '搁置',
  ignore: '忽略',
  restore: '恢复',
  set_internal: '设为内部项目',
  batch_confirm: '批量确认',
  review: 'AI 审查',
  handle_issue: '处理审查问题',
  view_raw: '查看未打码原文',
  update_setting: '修改研发设置',
  test_connection: '测试连接',
  clean: '清理'
}
export const actionLabel = (v?: string | null) => (v ? ACTION_LABEL[v] ?? v : '—')

/** 研发日志：对象类型 */
export const TARGET_TYPE_LABEL: Record<string, string> = {
  repository: '仓库',
  change_request: '合并请求',
  project: '项目',
  opportunity: '商机',
  file: '文件',
  issue: '问题',
  setting: '研发设置'
}
export const targetTypeLabel = (v?: string | null) => (v ? TARGET_TYPE_LABEL[v] ?? v : '')

/** 研发日志：类别 */
export const CATEGORY_LABEL: Record<string, string> = {
  operation: '人工操作',
  task: '系统任务'
}
export const categoryLabel = (v?: string | null) => (v ? CATEGORY_LABEL[v] ?? v : '—')

/** AI 调用（channel_ai_run.agent_code）的中文名 */
export const AGENT_LABEL: Record<string, string> = {
  repo_analysis: '仓库分析',
  deep_analysis: '深度分析',
  repo_match_judge: '推荐判定',
  code_review: '代码审查',
  scope_check: '范围对照'
}
export const agentLabel = (v?: string | null) => (v ? AGENT_LABEL[v] ?? v : '—')

/** 本地代码副本状态 */
export const MIRROR_STATUS_LABEL: Record<string, string> = {
  none: '未克隆',
  cloning: '克隆中',
  ready: '已就绪',
  failed: '克隆失败',
  too_large: '过大，只走接口',
  evicted: '已删除，用时再拉',
  archived: '已归档'
}
export const mirrorStatusLabel = (v?: string | null) => (v ? MIRROR_STATUS_LABEL[v] ?? v : '未克隆')
export const mirrorStatusTag = (v?: string | null): TagType =>
  v === 'ready' ? 'success' : v === 'cloning' ? 'primary' : v === 'failed' ? 'danger' : 'info'

/**
 * 研发失败原因给一句话人话（与后端 DevErrorHint 口径保持一致的关键几类）。
 * 原始异常不上界面：只在明细里折叠显示，这里只返回可读原因。
 */
export const devErrorReason = (error?: string | null): string => {
  // 兜底（仅当后端没给 errorReason / error_hint 时用，例如旧数据）：规则顺序与后端 DevErrorHint 保持一致，
  // 因为真实原因以后端返回的 errorReason 为准，这里只做等价兜底，不新增后端没有的分类。
  const value = String(error ?? '')
  if (!value) return '未知原因'
  const upper = value.toUpperCase()
  // 进程/资源触顶（线上 git 起不来最常见的原因：posix_spawn failed, error 11）
  if (upper.includes('POSIX_SPAWN') || value.includes('Resource temporarily unavailable')
    || upper.includes('TOO MANY OPEN FILES') || value.includes('EAGAIN')) {
    return '服务器进程/资源紧张，git 起不来'
  }
  // 代码副本目录确实不在了：只认后端 git() 主动抛的那句
  if (value.includes('代码副本目录不存在（可能已被清理）')) {
    return '代码副本不在了（可能被清理）'
  }
  // 目录在、start() 抛后端固定文案「服务器找不到 git 程序」——这才是真没装 git
  if (value.includes('服务器找不到 git 程序')) {
    return '服务器没装 git，无法拉取代码副本'
  }
  // 明确 command not found 也算没装 git
  if (value.includes('git: command not found') || upper.includes('GIT: COMMAND NOT FOUND')
    || value.includes('找不到 git') || value.includes('git 命令不存在')) {
    return '服务器没装 git，无法拉取代码副本'
  }
  if ((upper.includes('401') && (upper.includes('CODEUP') || upper.includes('TOKEN') || value.includes('令牌')))
    || (value.includes('令牌') && value.includes('过期'))) return '令牌失效或过期'
  if (upper.includes('403')) return '令牌对这个仓库没有读权限'
  if (upper.includes('404')) return '仓库已删除或改名'
  if ((upper.includes('HTTPCLIENT') && (upper.includes('CLOSED') || value.includes('已关闭')))
    || value.includes('Connection pool shut down')) return '后台网络连接已关闭'
  if (upper.includes('SQLEXCEPTION') || upper.includes('SQLSYNTAX') || upper.includes('JDBC')
    || upper.includes('BADSQLGRAMMAR') || value.includes('Deadlock') || value.includes('Lock wait')) return '数据库读写失败或等待超时'
  if (value.includes('超时') || value.includes('Timeout') || value.includes('timed out')
    || value.includes('Connection') || value.includes('连接')) return 'Codeup 响应慢或网络不通'
  if (value.includes('合法 JSON') || value.includes('解析')) return '模型输出格式不对（已重试）'
  if (value.includes('余额不足') || value.includes('402') || value.includes('Insufficient')) return '模型余额不足'
  if (value.includes('熔断') || value.includes('已暂停')) return '已熔断，本次未调用'
  if (value.includes('密钥失效') || value.includes('Invalid API key')) return '模型密钥失效'
  if (value.includes('限流') || value.includes('429')) return '模型限流'
  if (value.includes('额度')) return '今日 AI 额度已用完'
  if (value.includes('模型') && (value.includes('失败') || value.includes('不可用')) || value.includes('模型服务')) return '模型服务不可用或密钥失效'
  if (value.includes('认证') || value.includes('authentication') || value.includes('could not read')) return '令牌不能用来克隆'
  if (value.includes('磁盘') || value.includes('No space')) return '服务器磁盘空间不足'
  if (value.includes('已达上限') || value.includes('尝试次数')) return '自动分析已失败 2 次，不再自动重试'
  if (value.includes('过大')) return '仓库过大，只走接口方式'
  return '未知错误'
}
