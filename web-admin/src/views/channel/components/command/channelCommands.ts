import { Message } from '@/layout/components/Message'
import { PaletteAction } from './useCommandPalette'

/**
 * 渠道命令台的命令表。
 *
 * <p>一条命令只做一件事，名字动词开头；可见性一律交给 `visible`：
 * - 想新建项目 → `channel:opportunity:create`；
 * - 想打开欠款 / 催款 → `channel:debt:query` 或合同查看能力；
 * - 想记一笔 → `channel:assistant:query`。
 *
 * <p>没有权限的命令不出现，而不是灰着让人点一下 403。命令台依赖的开关一律通过 `deps`
 * 注入，避免这里直接摸着业务组件的 ref。
 */
export interface PaletteDeps {
  /** 当前是否还能新建（有权限时恒为 true） */
  can: (perm: string) => boolean
  /** 跳到项目看板并带筛选：tab 阶段页签、flag 再筛条件、focus 是否把搜索框聚焦起来 */
  goBoard: (options: { tab?: string; flag?: string; focusSearch?: boolean }) => void
  /** 跳到任意渠道路由（可带 ?tab=） */
  goRoute: (to: string) => void
  /** 新建项目（打开建单抽屉） */
  createProject: () => void
  /** 打开「记一笔」抽屉（助手 / 收件） */
  openCapture: () => void
  /** 打开本机系统设置里的主题开关 */
  toggleTheme: () => void
  /** 复制一段文本到剪贴板，失败时返回 false */
  copy: (text: string) => Promise<boolean>
  /** 拿「本周催款清单」原文（按本周到期/逾期明细拼） */
  buildWeeklyChaseText: () => Promise<string | null>
}

const isMac = /Mac|iPhone|iPad/.test(navigator.platform || navigator.userAgent)
const MOD = isMac ? '⌘' : 'Ctrl'

export const buildChannelCommands = (deps: PaletteDeps): PaletteAction[] => [
  // ---------- 最近用过（由组件按 localStorage 提升，这里只保证 key 稳定） ----------
  {
    key: 'create-project',
    label: '新建项目',
    hint: '新建一条商机，从线索一路走到收款',
    icon: 'ep:plus',
    group: '新建',
    shortcut: 'N',
    keywords: 'xinjian xiangmu shangji create opportunity',
    visible: () => deps.can('channel:opportunity:create'),
    run: () => deps.createProject()
  },
  {
    key: 'capture',
    label: '记一笔（粘贴微信 / 拖文件）',
    hint: '把聊天记录或现场情况丢进去，自动拆成待确认卡片',
    icon: 'ep:chat-dot-round',
    group: '新建',
    keywords: 'jiyibi jilu inbox',
    visible: () => deps.can('channel:assistant:query') || deps.can('channel:inbox:create'),
    run: () => deps.openCapture()
  },

  // ---------- 跳到某一批单子 ----------
  {
    key: 'go-pending-contract',
    label: '跳到「已定待补合同」',
    hint: '上游定了、本方合同还没签的单子，最该先处理',
    icon: 'ep:document-checked',
    group: '跳转',
    keywords: 'yiding daibu hetong pending contract',
    run: () => deps.goBoard({ tab: 'pending_contract' })
  },
  {
    key: 'go-overdue',
    label: '跳到「逾期未收」',
    hint: '约定要收却过了期的钱，按逾期额从大到小',
    icon: 'ep:warning',
    group: '跳转',
    keywords: 'yuqi weishou overdue chase',
    visible: () => deps.can('channel:finance:contract'),
    // 看板没有「只看逾期」的参数，落到待收款页签后把搜索框聚焦，用户接着就能按客户名筛
    run: () => deps.goBoard({ tab: 'collecting', focusSearch: true })
  },
  {
    key: 'go-follow-today',
    label: '跳到「今日待跟进」',
    hint: '计划跟进日落在今天或更早的单子',
    icon: 'ep:alarm-clock',
    group: '跳转',
    keywords: 'jinri genjin today follow',
    visible: () => deps.can('channel:finance:presales'),
    run: () => deps.goBoard({ flag: 'follow-today' })
  },
  {
    key: 'go-stuck',
    label: '跳到「卡住 30 天以上」',
    hint: '超过一个月没往前走的单子，顺一遍原因',
    icon: 'ep:clock',
    group: '跳转',
    keywords: 'kazhu stuck 30',
    visible: () => deps.can('channel:finance:presales') || deps.can('channel:finance:contract'),
    run: () => deps.goBoard({ flag: 'stuck' })
  },
  {
    key: 'go-debt',
    label: '打开「渠道欠款」',
    hint: '按渠道看还欠多少、欠了多久，一键复制对账单',
    icon: 'ep:money',
    group: '跳转',
    keywords: 'qudao qiankuan debt',
    visible: () => deps.can('channel:debt:query') || deps.can('channel:finance:secret'),
    run: () => deps.goRoute('/channel/ledger-detail/debt')
  },
  {
    key: 'go-receivable-ledger',
    label: '打开「回款台账」',
    hint: '每一期应收现在是什么状态、谁去催',
    icon: 'ep:tickets',
    group: '跳转',
    keywords: 'huikuan taizhang receivable ledger',
    visible: () => deps.can('channel:receivable-plan:query'),
    run: () => deps.goRoute('/channel/finance?tab=receivable-ledger')
  },
  {
    key: 'go-review',
    label: '打开「复盘看板」',
    hint: '签约、回款、赢单率按渠道和月份拆开看',
    icon: 'ep:data-analysis',
    group: '跳转',
    keywords: 'fupan review',
    run: () => deps.goRoute('/channel/review-board')
  },
  {
    key: 'go-workbench',
    label: '回到「工作台」',
    hint: '最近要处理的事、本周关键数字',
    icon: 'ep:home-filled',
    group: '跳转',
    keywords: 'gongzuotai workbench home',
    run: () => deps.goRoute('/channel/workbench')
  },

  // ---------- 批量动作 ----------
  {
    key: 'copy-weekly-chase',
    label: '复制本周催款清单',
    hint: '把本周到期和已逾期的期次拼成一段话，直接发群里',
    icon: 'ep:copy-document',
    group: '批量',
    keywords: 'fuzhi cuikuan qingdan chase weekly',
    visible: () => deps.can('channel:finance:contract'),
    run: async () => {
      const text = await deps.buildWeeklyChaseText()
      if (!text) {
        Message.info('本周没有需要催的期次')
        return
      }
      const ok = await deps.copy(text)
      Message[ok ? 'success' : 'warning'](ok ? '已复制本周催款清单' : '浏览器不给复制权限，已把文字放进预览')
    }
  },

  // ---------- 外观 ----------
  {
    key: 'toggle-theme',
    label: '切换亮色 / 暗色',
    hint: '晚上看账用暗色，白天用亮色',
    icon: 'ep:moon-night',
    group: '外观',
    keywords: 'zhuti shense qianse theme dark light',
    run: () => deps.toggleTheme()
  },

  // ---------- 快捷键速查 ----------
  {
    key: 'shortcut-help',
    label: '看键盘快捷键',
    hint: `${MOD}K 打开命令台 · / 聚焦搜索 · N 新建 · J / K 上下切单`,
    icon: 'ep:help-filled',
    group: '外观',
    keywords: 'kuaijiejian help shortcuts ?',
    run: () =>
      Message.info(
        `${MOD}K 打开命令台 · / 聚焦搜索 · N 新建项目 · 看板里 J / ↓ 下一单、K / ↑ 上一单 · Esc 关闭`
      )
  }
]
