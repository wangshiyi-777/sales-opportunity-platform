/**
 * 九期 Phase 0 · 渠道业务线统一线性 SVG 图标集（路径常量与名称类型）
 *
 * 规范（对齐原型 §2.5）：24×24 viewBox、stroke-width=1.6、圆端圆角、fill=none、
 * 全部使用 currentColor 自动适配日/夜；零 Emoji。
 */
export type ChannelSvgIconName =
  | 'dash'
  | 'proj'
  | 'chan'
  | 'fin'
  | 'rev'
  | 'set'
  | 'sliders'
  | 'archive'
  | 'doc'
  | 'coin'
  | 'alert'
  | 'cal'
  | 'clock'
  | 'copy'
  | 'moon'
  | 'sun'
  | 'ref'
  | 'check'
  | 'chevD'
  | 'chevR'
  | 'chevL'
  | 'sortU'
  | 'sortD'
  | 'plus'
  | 'empty'
  | 'search'
  | 'inbox'
  | 'layers'
  | 'panel'
  | 'close'
  | 'user'
  | 'bell'

/** 原型里逐条手写的线性图标路径（24×24 网格） */
export const PATHS: Record<ChannelSvgIconName, string> = {
  dash: '<rect x="4" y="4" width="7" height="8" rx="2"/><rect x="13" y="4" width="7" height="5" rx="2"/><rect x="13" y="11" width="7" height="9" rx="2"/><rect x="4" y="14" width="7" height="6" rx="2"/>',
  proj: '<path d="M3.5 7.5A2 2 0 0 1 5.5 5.5h4l2 2h7a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2z"/>',
  chan: '<circle cx="9" cy="8.5" r="3.2"/><path d="M3.5 19c.6-3 2.8-4.8 5.5-4.8s4.9 1.8 5.5 4.8M16 5.6a3.2 3.2 0 0 1 0 5.8M17.5 14.4c1.8.5 3 2 3.3 4.2"/>',
  fin: '<rect x="3.5" y="6" width="17" height="13" rx="3"/><path d="M3.5 10.5h17"/><circle cx="16.5" cy="14.8" r="1"/>',
  rev: '<path d="M5 20v-6M12 20V6M19 20v-9"/>',
  set: '<circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 0 1-4 0v-.09a1.65 1.65 0 0 0-1-1.51 1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 0 1 0-4h.09a1.65 1.65 0 0 0 1.51-1 1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 0 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9c0 .67.4 1.28 1.02 1.55.17.07.35.1.54.1H21a2 2 0 0 1 0 4h-.09c-.66 0-1.26.4-1.51 1.02z"/>',
  sliders:
    '<path d="M4 7h9m4 0h3M4 17h3m4 0h9"/><circle cx="15" cy="7" r="2"/><circle cx="9" cy="17" r="2"/>',
  archive:
    '<rect x="4" y="4.5" width="16" height="5" rx="1.8"/><path d="M5.5 9.5V18a2 2 0 0 0 2 2h9a2 2 0 0 0 2-2V9.5M10 13h4"/>',
  doc: '<path d="M7 3.5h7l4 4V20.5H7z"/><path d="M14 3.5V8h4M9.5 13h5M9.5 16.5h5"/>',
  coin: '<circle cx="12" cy="12" r="8.5"/><path d="m9 8.5 3 4 3-4M12 12.5V17M9.5 13.8h5M9.5 15.6h5"/>',
  alert: '<circle cx="12" cy="12" r="8.5"/><path d="M12 7.5v5.5M12 16.3v.1"/>',
  cal: '<rect x="4" y="5.5" width="16" height="14" rx="3"/><path d="M4 10h16M8.5 3.5v4M15.5 3.5v4"/>',
  clock: '<circle cx="12" cy="12" r="8"/><path d="M12 7.5V12l3 2"/>',
  copy: '<rect x="8.5" y="8.5" width="11" height="11" rx="2.5"/><path d="M15.5 8.5v-2a2 2 0 0 0-2-2h-7a2 2 0 0 0-2 2v7a2 2 0 0 0 2 2h2"/>',
  moon: '<path d="M20 14.5A8 8 0 0 1 9.5 4 8 8 0 1 0 20 14.5z"/>',
  sun: '<circle cx="12" cy="12" r="4"/><path d="M12 3v2M12 19v2M3 12h2M19 12h2M5.6 5.6 7 7M17 17l1.4 1.4M18.4 5.6 17 7M7 17l-1.4 1.4"/>',
  ref: '<path d="M20 11a8 8 0 0 0-14.5-4M4 13a8 8 0 0 0 14.5 4"/><path d="M5.5 3v4h4M18.5 21v-4h-4"/>',
  check: '<path d="M5 13l4 4L19 7"/>',
  chevD: '<path d="m6 9 6 6 6-6"/>',
  chevR: '<path d="m9 6 6 6-6 6"/>',
  chevL: '<path d="m15 6-6 6 6 6"/>',
  sortU: '<path d="M12 18V6M7 11l5-5 5 5"/>',
  sortD: '<path d="M12 6v12M7 13l5 5 5-5"/>',
  plus: '<path d="M12 5v14M5 12h14"/>',
  empty:
    '<rect x="5" y="7" width="14" height="11" rx="2.5"/><path d="M5 11h4l1.5 2h3l1.5-2h4"/>',
  search: '<circle cx="10.9" cy="10.9" r="6.1"/><path d="m15.5 15.5 3.9 3.9"/>',
  inbox:
    '<path d="M3.9 13.3 6.1 6.4a1.9 1.9 0 0 1 1.8-1.3h8.2a1.9 1.9 0 0 1 1.8 1.3l2.2 6.9"/><path d="M3.9 13.3h4.6l1.2 2.2h4.6l1.2-2.2h4.6v4.4a1.9 1.9 0 0 1-1.9 1.9H5.8a1.9 1.9 0 0 1-1.9-1.9z"/>',
  layers:
    '<path d="M12 4 3.5 8.5 12 13l8.5-4.5z"/><path d="m3.5 12.5 8.5 4.5 8.5-4.5"/><path d="m3.5 16.5 8.5 4.5 8.5-4.5"/>',
  panel:
    '<rect x="3.5" y="4.5" width="17" height="15" rx="3"/><path d="M9.5 4.5v15"/>',
  close: '<path d="M18 6 6 18M6 6l12 12"/>',
  user: '<circle cx="12" cy="8.5" r="3.4"/><path d="M5 19.5c.7-3.2 3.4-5 7-5s6.3 1.8 7 5"/>',
  bell: '<path d="M6 16.5V11a6 6 0 1 1 12 0v5.5l1.5 2h-15z"/><path d="M10 20.5a2 2 0 0 0 4 0"/>'
}
