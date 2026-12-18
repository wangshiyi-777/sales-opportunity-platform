#!/usr/bin/env node
/**
 * 全站级真机浏览器视觉与交互态截屏探针 (Full-System & Interactive Popup Visual Probe v2)
 * - 零第三方依赖：Node 22 原生 fetch + WebSocket (CDP) 驱动本机 Google Chrome
 * - 覆盖范围不限模块：
 *   1) 全站壳层与各业务页（工作台 / 项目看板 / 项目一页详情 / 渠道名录与账本 / 财务中心 / 复盘 / 设置 / 移动端 /m/）
 *   2) 真实交互弹出态（自动点击打开「新建弹窗」「右侧速览抽屉」「顶栏记一笔/助手浮层」「手机端底部页签/弹层」截屏）
 *   3) 支持按需定向探针参数：
 *      node backend/script/probe-live-ui.mjs --extra "/channel/finance|finance-modal|.el-button--primary"
 *      改了任何页面、子页签、弹窗、抽屉、按钮，都可直接传 --extra 打开对应页面并点开弹窗截真机图验收！
 */
import { spawn } from 'node:child_process'
import fs from 'node:fs'
import path from 'node:path'
import os from 'node:os'

const BASE_URL = (process.env.CHANNEL_PROBE_URL || 'https://sj.letoak.top:8443').replace(/\/$/, '')
const CHROME_BIN =
  process.env.CHROME_BIN || '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'

const repoRoot = process.cwd()
const shotDir = path.join(repoRoot, '.openchamber', 'screenshots', 'latest')
const tmpDir = path.join(repoRoot, '.rvtmp')
fs.mkdirSync(shotDir, { recursive: true })
fs.mkdirSync(tmpDir, { recursive: true })

// 解析命令行参数：支持 --only-extra、--strict-mobile、--strict-all 与多个 --extra "<routePath>|<shotKey>|<optionalClickSelector>"
const args = process.argv.slice(2)
const onlyExtra = args.includes('--only-extra')
const strictAll = args.includes('--strict-all')
const strictMobile = strictAll || args.includes('--strict-mobile')
const extraSpecs = []
for (let i = 0; i < args.length; i++) {
  if (args[i] === '--extra' && args[i + 1]) {
    const [routePath, shotKey, clickSel, themeMode] = args[++i].split('|')
    if (routePath && shotKey) {
      extraSpecs.push({
        key: `custom-${shotKey.replace(/[^a-zA-Z0-9_-]/g, '_')}`,
        name: `定向验收:${shotKey}${themeMode === 'dark' ? '(夜间)' : ''}`,
        url: routePath.startsWith('http') ? routePath : `${BASE_URL}${routePath.startsWith('/') ? '' : '/'}${routePath}`,
        w: routePath.startsWith('/m') ? 390 : 1440,
        h: routePath.startsWith('/m') ? 844 : 900,
        kind: routePath.startsWith('/m') ? 'mobile' : 'generic',
        clickSelector: clickSel || '',
        injectPendingAgent: shotKey.includes('pending'),
        dark: themeMode === 'dark'
      })
    }
  }
}

if (!fs.existsSync(CHROME_BIN)) {
  console.log('⚠️ 未找到本机 Google Chrome，跳过浏览器像素探针。')
  process.exit(0)
}

function resolveAuth() {
  if (process.env.CHANNEL_PROBE_USER && process.env.CHANNEL_PROBE_PASS) {
    return { username: process.env.CHANNEL_PROBE_USER, password: process.env.CHANNEL_PROBE_PASS }
  }
  const cfgPath = path.join(os.homedir(), '.config', 'openchamber', 'probe-auth.json')
  if (fs.existsSync(cfgPath)) {
    try {
      return JSON.parse(fs.readFileSync(cfgPath, 'utf8'))
    } catch {}
  }
  return { username: 'admin', password: process.env.CHANNEL_PROBE_DEFAULT_PASS || 'admin123' }
}

/**
 * 探针登录（安全方案，F-09 开启验证码后依然可用）。
 *
 * 生产已开启滑块验证码，公网直接 POST /system/auth/login 会被拦。
 * 这里**不绕过**验证码，而是复用「部署机 SSH 本机直连后端」这条内部通道：
 *   1) 经 SSH 在服务器本机 `curl 127.0.0.1:48080/.../login`（不经 nginx、不带 X-Real-IP、对端为回环），
 *      后端仅对「回环/容器内网 + 无 X-Real-IP」的请求跳过验证码（见 AdminAuthServiceImpl.isTrustedLocalRequest）。
 *   2) 登录成功后在服务器本机再 `curl /get-permission-info` 校验令牌可用，把令牌回传给探针，
 *      探针用此令牌作为浏览器会话（注入 localStorage）。
 * 若 SSH 不可用（例如本机不配密钥），才回退到公网登录——届时若验证码开启会失败，探针转公开态，
 * 属可接受的降级（绝不通过伪造头/固定参数来绕过验证码）。
 */
async function tryLogin() {
  const cred = resolveAuth()

  // 方案 A：SSH 到部署机本机直连后端登录（推荐、生产默认）
  const sshToken = await tryLoginViaSsh(cred)
  if (sshToken) return sshToken

  // 方案 B：公网直连（仅当目标站未开验证码时可用）
  try {
    const res = await fetch(`${BASE_URL}/admin-api/system/auth/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'tenant-id': '1' },
      body: JSON.stringify({ username: cred.username, password: cred.password })
    })
    const json = await res.json().catch(() => null)
    if (json && json.code === 0 && json.data?.accessToken) {
      return json.data
    }
  } catch {}
  return null
}

function resolveSsh() {
  const host = process.env.CHANNEL_DEPLOY_HOST || '110.40.203.68'
  const key =
    process.env.CHANNEL_DEPLOY_KEY || path.join(os.homedir(), '.ssh', 'id_ed25519_channel_prod')
  // 后端仅在服务器 127.0.0.1:48080 监听（docker 端口映射到回环），只经 SSH 本机访问
  const backend = process.env.CHANNEL_PROBE_BACKEND || 'http://127.0.0.1:48080'
  return { host, key, backend }
}

async function tryLoginViaSsh(cred) {
  const { host, key, backend } = resolveSsh()
  if (!fs.existsSync(key)) return null
  // 只在本机可用于 SSH 到的部署机时执行；否则直接跳过
  const loginBody = JSON.stringify({
    username: cred.username,
    password: cred.password,
    captchaVerification: ''
  })
  // 在服务器本机直连后端；-s 静默，--max-time 10。注意不携带任何 X-Real-IP，确保命中后端内部旁路
  const remoteCmd =
    `curl -s --max-time 10 -X POST '${backend}/admin-api/system/auth/login' ` +
    `-H 'Content-Type: application/json' -H 'tenant-id: 1' ` +
    `--data-binary @- ` +
    `-o /tmp/probe-login-$$.json && cat /tmp/probe-login-$$.json; rm -f /tmp/probe-login-$$.json`
  return await new Promise((resolve) => {
    let proc
    try {
      proc = spawn(
        'ssh',
        [
          '-o', 'BatchMode=yes',
          '-o', 'StrictHostKeyChecking=accept-new',
          '-o', 'ConnectTimeout=10',
          '-i', key,
          `ubuntu@${host}`,
          remoteCmd
        ],
        { stdio: ['pipe', 'pipe', 'pipe'] }
      )
    } catch {
      resolve(null)
      return
    }
    let out = ''
    let settled = false
    const done = (v) => {
      if (settled) return
      settled = true
      try { proc.kill('SIGKILL') } catch {}
      resolve(v)
    }
    const timer = setTimeout(() => done(null), 20000)
    proc.stdout.on('data', (d) => { out += d.toString() })
    proc.on('error', () => { clearTimeout(timer); done(null) })
    proc.on('exit', () => {
      clearTimeout(timer)
      try {
        const json = JSON.parse(out.trim())
        if (json && json.code === 0 && json.data?.accessToken) {
          done(json.data)
        } else {
          done(null)
        }
      } catch {
        done(null)
      }
    })
    try { proc.stdin.write(loginBody) } catch {}
    try { proc.stdin.end() } catch {}
  })
}

async function fetchFirstProjectId(accessToken) {
  if (!accessToken) return null
  try {
    const res = await fetch(`${BASE_URL}/admin-api/channel/project/board-page?pageNo=1&pageSize=1`, {
      headers: { Authorization: `Bearer ${accessToken}`, 'tenant-id': '1' }
    })
    const json = await res.json().catch(() => null)
    const first = json?.data?.list?.[0]
    if (first?.opportunityId || first?.id) return first.opportunityId || first.id
  } catch {}
  try {
    const res = await fetch(`${BASE_URL}/admin-api/channel/opportunity/page?pageNo=1&pageSize=1`, {
      headers: { Authorization: `Bearer ${accessToken}`, 'tenant-id': '1' }
    })
    const json = await res.json().catch(() => null)
    const first = json?.data?.list?.[0]
    if (first?.id) return first.id
  } catch {}
  return null
}

function startChrome(userDataDir) {
  return new Promise((resolve, reject) => {
    const proc = spawn(
      CHROME_BIN,
      [
        '--headless=new',
        '--disable-gpu',
        '--no-first-run',
        '--no-default-browser-check',
        '--remote-debugging-port=0',
        `--user-data-dir=${userDataDir}`,
        'about:blank'
      ],
      { stdio: ['ignore', 'pipe', 'pipe'] }
    )
    let stderr = ''
    const timer = setTimeout(() => {
      proc.kill('SIGKILL')
      reject(new Error('Chrome 启动超时: ' + stderr))
    }, 12000)
    proc.stderr.on('data', (chunk) => {
      stderr += chunk.toString()
      const m = stderr.match(/DevTools listening on (ws:\/\/[^\s]+)/)
      if (m) {
        clearTimeout(timer)
        resolve({ proc, wsEndpoint: m[1] })
      }
    })
    proc.on('exit', (code) => {
      clearTimeout(timer)
      reject(new Error(`Chrome 提前退出 code=${code}: ${stderr}`))
    })
  })
}

class CdpSession {
  constructor(wsUrl) {
    this.wsUrl = wsUrl
    this.id = 0
    this.pending = new Map()
    this.events = []
  }
  connect() {
    return new Promise((resolve, reject) => {
      this.ws = new WebSocket(this.wsUrl)
      this.ws.addEventListener('open', () => resolve())
      this.ws.addEventListener('error', (e) => reject(e))
      this.ws.addEventListener('message', (ev) => {
        const msg = JSON.parse(typeof ev.data === 'string' ? ev.data : ev.data.toString())
        if (msg.id && this.pending.has(msg.id)) {
          const { resolve, reject } = this.pending.get(msg.id)
          this.pending.delete(msg.id)
          if (msg.error) reject(new Error(msg.error.message))
          else resolve(msg.result)
        } else if (msg.method) {
          this.events.push(msg)
        }
      })
    })
  }
  send(method, params = {}, sessionId = undefined) {
    const id = ++this.id
    return new Promise((resolve, reject) => {
      this.pending.set(id, { resolve, reject })
      this.ws.send(JSON.stringify(sessionId ? { id, method, params, sessionId } : { id, method, params }))
    })
  }
  close() {
    try {
      this.ws?.close()
    } catch {}
  }
}

const sleep = (ms) => new Promise((r) => setTimeout(r, ms))

async function waitForPageReady(cdp, sessionId, kind) {
  // --only-extra 单页直跑时首个导航要冷加载整个 SPA（主 bundle 1.5MB+登录态恢复+业务接口），
  // 16s 在慢网络下会超时抢拍到启动闪屏；放宽到 30s，宁可慢也要等到正文真的进来
  const deadline = Date.now() + 30000
  while (Date.now() < deadline) {
    try {
      const res = await cdp.send(
        'Runtime.evaluate',
        {
          returnByValue: true,
          expression: `(() => {
            if (document.readyState !== 'complete') return false;
            const appLoading = document.querySelector('.app-loading');
            if (appLoading && getComputedStyle(appLoading).display !== 'none') return false;
            const activeSkeleton = Array.from(document.querySelectorAll('.el-skeleton, .el-loading-mask')).some(
              (el) => el.getBoundingClientRect().height > 10 && getComputedStyle(el).display !== 'none'
            );
            if (activeSkeleton) return false;
            const kind = ${JSON.stringify(kind)};
            if (kind === 'workbench') return Boolean(document.querySelector('.dash'));
            if (kind === 'board') return Boolean(document.querySelector('.board-head, .el-table'));
            if (kind === 'mobile') return (document.body?.innerText || '').length > 60;
            // generic：光有 DOM 容器不够（闪屏期 #app 也有节点），正文文字量上来才算真的进来了
            if (kind === 'generic') return (document.body?.innerText || '').length > 220 && !document.querySelector('.app-loading');
            return Boolean(document.querySelector('.v-layout, .el-table, .el-card, section, main')) && (document.body?.innerText || '').length > 30;
          })()`
        },
        sessionId
      )
      if (res?.result?.value === true) {
        await sleep(750)
        return true
      }
    } catch {}
    await sleep(350)
  }
  return false
}

async function triggerClick(cdp, sessionId, selectorOrFnExpr) {
  if (!selectorOrFnExpr) return false
  const isFn = selectorOrFnExpr.trim().startsWith('(')
  const expr = isFn
    ? selectorOrFnExpr
    : `(() => {
        const el = document.querySelector(${JSON.stringify(selectorOrFnExpr)});
        if (!el) return false;
        el.click();
        return true;
      })()`
  const r = await cdp.send('Runtime.evaluate', { returnByValue: true, expression: expr }, sessionId).catch(() => null)
  if (r?.result?.value) {
    await sleep(850)
    return true
  }
  return false
}

async function measureAndCapture(cdp, sessionId, pg, shotDir, failures, xrayLines) {
  const pageErrors = cdp.events
    .filter((e) => e.method === 'Runtime.exceptionThrown')
    .map((e) => e.params?.exceptionDetails?.text || 'JS Exception')
  if (pageErrors.length > 0) {
    failures.push(`[${pg.name}] 捕获到未处理 JS 异常: ${pageErrors.slice(0, 2).join('; ')}`)
  }

  const evalRes = await cdp.send(    'Runtime.evaluate',
    {
      returnByValue: true,
      expression: `(() => {
        const expectedEdition = ${JSON.stringify(pg.edition || 'liquid')};
        const pageKind = ${JSON.stringify(pg.kind || 'generic')};
        const rawEdition = document.documentElement.getAttribute('data-ui-edition') || 'liquid';
        // 九期：新版标识为 liquid；历史 apple 归一化为新版，classic 仍是老版
        const edition = rawEdition === 'classic' ? 'classic' : 'liquid';
        const isNewEdition = edition === 'liquid';
        const isDark =
          document.documentElement.classList.contains('dark') ||
          document.documentElement.getAttribute('data-theme') === 'dark' ||
          document.documentElement.getAttribute('data-ap-theme') === 'dark';
        const apTheme =
          document.documentElement.getAttribute('data-ap-theme') ||
          (document.documentElement.classList.contains('dark') ? 'dark' : 'light');
        const bodyBg = document.body ? getComputedStyle(document.body).backgroundColor : '';
        const stageEl = document.querySelector('.ap-stage, .v-layout-content, .dash, #view, main');
        const stageBg = stageEl ? getComputedStyle(stageEl).backgroundColor : bodyBg;
        const bodyFont = document.body ? getComputedStyle(document.body).fontFamily : '';

        const parseRgba = (c) => {
          const m = String(c || '').match(/rgba?\\(\\s*(\\d+)\\s*,\\s*(\\d+)\\s*,\\s*(\\d+)(?:\\s*,\\s*([\\d.]+))?\\s*\\)/i);
          if (!m) return null;
          return {
            r: Number(m[1]),
            g: Number(m[2]),
            b: Number(m[3]),
            a: m[4] === undefined ? 1 : parseFloat(m[4])
          };
        };

        const bodyText = document.body?.innerText || '';
        const bodyTextLen = bodyText.trim().length;
        const htmlDisplay = getComputedStyle(document.documentElement).display;
        const htmlHeight = Math.round(document.documentElement.getBoundingClientRect().height);
        const bodyDisplay = document.body ? getComputedStyle(document.body).display : '';
        const isNotFound = bodyText.includes('抱歉，您访问的页面不存在');
        const leakedArrow = bodyText.includes('-->') || bodyText.includes('<!--');
        const leakedObj = bodyText.includes('[object Object]');
        const scrollW = document.documentElement.scrollWidth;
        const innerW = window.innerWidth;
        const overflowX = scrollW - innerW;

        // 侧边栏菜单项诊断（检查是否有重复入口或杂项）
        const sidebarItems = Array.from(document.querySelectorAll('.el-menu-item, .el-sub-menu__title'))
          .filter((el) => el.getBoundingClientRect().height > 0)
          .map((el) => (el.innerText || '').replace(/\\s+/g, ' ').trim())
          .filter(Boolean)
          .slice(0, 14);

        // 工作台顶层区块
        const dashChildren = Array.from(document.querySelectorAll('.dash > *'))
          .filter((el) => {
            const r = el.getBoundingClientRect();
            return r.height > 4 && r.width > 4 && getComputedStyle(el).display !== 'none';
          })
          .map((el) => {
            const r = el.getBoundingClientRect();
            return {
              tag: el.tagName.toLowerCase() + (el.className ? '.' + String(el.className).trim().split(/\\s+/).slice(0, 2).join('.') : ''),
              y: Math.round(r.top),
              w: Math.round(r.width),
              h: Math.round(r.height),
              sample: (el.innerText || '').replace(/\\s+/g, ' ').slice(0, 44)
            };
          });

        // 表格列文字挤压截断检测（表头与单元格被切字或被固定列遮挡）
        const clippedHeaders = Array.from(document.querySelectorAll('.el-table__header th .cell'))
          .filter((el) => (el.innerText || '').trim().length > 0 && el.getBoundingClientRect().width > 0 && el.scrollWidth > el.clientWidth + 4)
          .map((el) => ({ text: (el.innerText || '').trim(), clientW: el.clientWidth, scrollW: el.scrollWidth }));

        // 打开中的弹窗 / 抽屉几何尺寸与分组盒统计
        const activeOverlays = Array.from(document.querySelectorAll('.el-dialog, .el-drawer, .quick-peek, [role="dialog"]'))
          .filter((el) => {
            const r = el.getBoundingClientRect();
            return r.width > 80 && r.height > 80 && getComputedStyle(el).display !== 'none' && getComputedStyle(el).visibility !== 'hidden';
          })
          .map((el) => {
            const r = el.getBoundingClientRect();
            const btns = Array.from(el.querySelectorAll('button')).filter((b) => b.getBoundingClientRect().height > 0).length;
            const inputs = Array.from(el.querySelectorAll('input, textarea, .el-select')).filter((i) => i.getBoundingClientRect().height > 0).length;
            // 八期：分组盒同时认旧式 .ap-form-group / 新基座 <ChInsetGroup>(.ch-inset) / 助手卡片(.agent-card)
            const groups =
              el.querySelectorAll('.ap-form-group').length +
              el.querySelectorAll('.ch-inset').length +
              el.querySelectorAll('.agent-card .agent-card__head, .agent-card .agent-debt__head, .agent-card .agent-card__title').length;
            return \`\${el.className.toString().split(/\\s+/)[0] || 'dialog'} [x=\${Math.round(r.left)}, y=\${Math.round(r.top)}, \${Math.round(r.width)}x\${Math.round(r.height)}, 字段=\${inputs}, 按钮=\${btns}, 分组盒=\${groups}]\`;
          });

        // 页面可见主按钮统计（检查满屏主色按钮过多或高度参差不齐）
        const primaryBtns = Array.from(document.querySelectorAll('.el-button--primary'))
          .filter((b) => {
            const r = b.getBoundingClientRect();
            return r.width > 10 && r.height > 10;
          })
          .map((b) => \`"\${(b.innerText || '').replace(/\\s+/g, '')}"(\${Math.round(b.getBoundingClientRect().height)}px)\`);

        // 1) Apple 链接/文字按钮不得套成带底色/带边框的气泡
        const linkBubbles =
          isNewEdition && pageKind !== 'mobile'
            ? Array.from(document.querySelectorAll('.el-button.is-link, .el-button.is-text'))
                .filter((b) => {
                  if (b.classList.contains('is-plain') || b.closest('.el-picker-panel, .el-date-picker')) return false;
                  const r = b.getBoundingClientRect();
                  const cs = getComputedStyle(b);
                  return r.width > 4 && r.height > 4 && cs.display !== 'none' && cs.visibility !== 'hidden';
                })
                .map((b) => {
                  const cs = getComputedStyle(b);
                  const bg = parseRgba(cs.backgroundColor);
                  const bd = parseRgba(cs.borderTopColor);
                  const hasBg = Boolean(bg && bg.a > 0.05);
                  const hasBorder = parseFloat(cs.borderTopWidth || '0') >= 0.9 && Boolean(bd && bd.a > 0.05);
                  if (!hasBg && !hasBorder) return null;
                  return {
                    text: (b.innerText || '').replace(/\\s+/g, ' ').trim().slice(0, 20),
                    bg: cs.backgroundColor,
                    border: \`\${cs.borderTopWidth} \${cs.borderTopColor}\`
                  };
                })
                .filter(Boolean)
                .slice(0, 5)
            : [];

        // 2) Classic 老版侧栏底色检查（严禁变成白底）
        let classicSidebarBg = null;
        let classicSidebarWhite = false;
        if (expectedEdition === 'classic') {
          const sbCandidates = Array.from(document.querySelectorAll('.v-menu, .layout-border__left, aside')).filter((el) => {
            const r = el.getBoundingClientRect();
            return r.width > 80 && r.height > 200 && getComputedStyle(el).display !== 'none';
          });
          for (const sb of sbCandidates) {
            const bgStr = getComputedStyle(sb).backgroundColor;
            const p = parseRgba(bgStr);
            if (p && p.a > 0.2) {
              classicSidebarBg = bgStr;
              if (p.r > 235 && p.g > 235 && p.b > 235) classicSidebarWhite = true;
              break;
            }
          }
        }

        // 3) /m/ 移动端交互按钮与选项卡不得残留旧墨绿
        const mobileGreenControls =
          pageKind === 'mobile'
            ? Array.from(document.querySelectorAll('button, .btn, .tc-call, .lens button'))
                .filter((el) => {
                  if (el.matches('.ap-badge--emerald, .is-good, .ok') || el.closest('.ap-badge--emerald, .is-good, .ok')) {
                    return false;
                  }
                  const r = el.getBoundingClientRect();
                  const cs = getComputedStyle(el);
                  return r.width > 8 && r.height > 8 && cs.display !== 'none' && cs.visibility !== 'hidden';
                })
                .map((el) => {
                  const cs = getComputedStyle(el);
                  const bg = parseRgba(cs.backgroundColor);
                  const fg = parseRgba(cs.color);
                  const greenBg = Boolean(bg && bg.a > 0.1 && bg.g > bg.r + 25 && bg.g > bg.b + 10);
                  const greenFg = Boolean(fg && fg.a > 0.1 && fg.g > fg.r + 25 && fg.g > fg.b + 10);
                  if (!greenBg && !greenFg) return null;
                  return {
                    text: (el.innerText || '').replace(/\\s+/g, ' ').trim().slice(0, 20),
                    bg: cs.backgroundColor,
                    color: cs.color
                  };
                })
                .filter(Boolean)
                .slice(0, 5)
            : [];

        // 4) 表格不得出现未翻译英文阶段原值
        const rawEnglishStages =
          pageKind !== 'mobile'
            ? Array.from(document.querySelectorAll('.el-table__body td .cell'))
                .filter((el) => {
                  const r = el.getBoundingClientRect();
                  return r.width > 4 && r.height > 4 && /^(lead|requirement|proposal|negotiation|won|lost|delivering|closed)$/i.test((el.innerText || '').trim());
                })
                .map((el) => (el.innerText || '').trim())
                .slice(0, 5)
            : [];

        // 5) 八期硬门禁：固定列不得透明穿透叠字
        const transparentFixedCols =
          isNewEdition && pageKind !== 'mobile'
            ? Array.from(
                document.querySelectorAll(
                  '.el-table__header .el-table-fixed-column--right, .el-table__header .el-table-fixed-column--left, .el-table__body td.el-table-fixed-column--right, .el-table__body td.el-table-fixed-column--left'
                )
              )
                .filter((el) => {
                  const r = el.getBoundingClientRect();
                  const cs = getComputedStyle(el);
                  return r.width > 8 && r.height > 8 && cs.display !== 'none' && cs.visibility !== 'hidden';
                })
                .map((el) => {
                  const cs = getComputedStyle(el);
                  const bg = parseRgba(cs.backgroundColor);
                  if (bg && bg.a >= 0.95) return null;
                  return {
                    text: (el.innerText || '').replace(/\\s+/g, ' ').trim().slice(0, 18),
                    bg: cs.backgroundColor
                  };
                })
                .filter(Boolean)
                .slice(0, 5)
            : [];

        // 5b) 八期硬门禁：把第一行真正置为 hover-row（Element 悬停态也是加这个类），
        //     再核对固定列是否仍为实体背景 —— 悬停穿透是开票台账叠字的真实成因
        const hoverFixedCols = [];
        if (isNewEdition && pageKind !== 'mobile') {
          const tr = document.querySelector('.el-table__body tr');
          if (tr) {
            tr.classList.add('hover-row');
            Array.from(
              tr.querySelectorAll('td.el-table-fixed-column--left, td.el-table-fixed-column--right')
            ).forEach((el) => {
              const r = el.getBoundingClientRect();
              if (r.width <= 8 || r.height <= 8) return;
              const bg = parseRgba(getComputedStyle(el).backgroundColor);
              if (bg && bg.a >= 0.95) return;
              hoverFixedCols.push({
                text: (el.innerText || '').replace(/\\s+/g, ' ').trim().slice(0, 18),
                bg: getComputedStyle(el).backgroundColor
              });
            });
            tr.classList.remove('hover-row');
          }
        }

        // 5c) 八期硬门禁：除已白名单化的「作废/红冲」单键外，表格里不得再有固定列
        //     —— 老站那块 fixed="right" 沾性单元格会压住相邻「打开日期」造成文字叠字，
        //     新版把会叠字的样子直接换成卡片行台账，这里就不允许它再回来
        const fixedColOverlap = [];
        if (isNewEdition && pageKind !== 'mobile') {
          Array.from(document.querySelectorAll('.el-table__body td.el-table-fixed-column--right')).forEach((td) => {
            const label = (td.innerText || '').replace(/\\s+/g, '');
            if (label === '作废/红冲' || label === '作废' || label === '红冲') return;
            // 2026-12-17：新版固定列已统一铺实底（element-bridge.scss / apple-edition.scss，含斑马行与悬停），
            // 实底且叠在滚动内容之上的固定列不会叠字；只拦仍不透明度不足的固定列（与 5/5b 同口径）
            const fixedBg = parseRgba(getComputedStyle(td).backgroundColor);
            if (fixedBg && fixedBg.a >= 0.95 && Number(getComputedStyle(td).zIndex) >= 3) return;
            fixedColOverlap.push({
              text: (td.innerText || '').replace(/\\s+/g, ' ').trim().slice(0, 18),
              invader: 'fixed-right-column'
            });
          });
        }

        // 6) 八期硬门禁：普通 .el-radio 组不得被误套灰色凹槽背景
        const pollutedPlainRadios =
          isNewEdition && pageKind !== 'mobile'
            ? Array.from(document.querySelectorAll('.el-radio-group'))
                .filter((el) => {
                  if (!el.querySelector('.el-radio') || el.querySelector('.el-radio-button')) return false;
                  const r = el.getBoundingClientRect();
                  const cs = getComputedStyle(el);
                  return r.width > 8 && r.height > 8 && cs.display !== 'none' && cs.visibility !== 'hidden';
                })
                .map((el) => {
                  const cs = getComputedStyle(el);
                  const bg = parseRgba(cs.backgroundColor);
                  if (!bg || bg.a <= 0.05) return null;
                  return {
                    text: (el.innerText || '').replace(/\\s+/g, ' ').trim().slice(0, 24),
                    bg: cs.backgroundColor
                  };
                })
                .filter(Boolean)
                .slice(0, 5)
            : [];

        // 7) 八期移动端 X 光采集（首页高度、嵌套白卡、机读前缀、非首页 #lensBar 穿帮、底栏入口）
        let mobileScrollH = 0;
        let mobileNestedCards = 0;
        let mobileMachinePrefix = [];
        let mobileCrossTabLens = false;
        let mobileBottomTabs = [];
        if (pageKind === 'mobile') {
          const viewEl = document.querySelector('#view');
          mobileScrollH = Math.round((viewEl && viewEl.scrollHeight) || document.documentElement.scrollHeight || 0);
          if (viewEl) {
            const isBorderedCard = (el) => {
              const cs = getComputedStyle(el);
              const r = el.getBoundingClientRect();
              const bw = parseFloat(cs.borderTopWidth || '0');
              const br = parseFloat(cs.borderTopLeftRadius || '0');
              return bw >= 0.4 && br >= 8 && r.height >= 40 && r.width >= 100 && cs.display !== 'none';
            };
            const cards = Array.from(viewEl.querySelectorAll('div, section, article')).filter(isBorderedCard);
            mobileNestedCards = cards.filter((el) => {
              let p = el.parentElement;
              while (p && p !== viewEl && p !== document.body) {
                if (isBorderedCard(p)) return true;
                p = p.parentElement;
              }
              return false;
            }).length;
            const matches = ((viewEl.innerText || '').match(/(?:（Excel 导入）|\\(Excel 导入\\)|XLS-INV-[\\w-]*)/g)) || [];
            mobileMachinePrefix = Array.from(new Set(matches)).slice(0, 5);
          }
          const lb = document.querySelector('#lensBar');
          const lbR = lb ? lb.getBoundingClientRect() : null;
          mobileCrossTabLens = Boolean(lb && !lb.hidden && lbR && lbR.height > 4 && getComputedStyle(lb).display !== 'none');
          mobileBottomTabs = Array.from(document.querySelectorAll('#tabbar button'))
            .filter((b) => b.getBoundingClientRect().height > 4 && getComputedStyle(b).display !== 'none')
            .map((b) => (b.innerText || '').replace(/\\s+/g, '').trim())
            .filter(Boolean);
        }

        // 待办行撑高与右栏错位检测
        const tallTodos = Array.from(document.querySelectorAll('.todo__row'))
          .filter((el) => !el.querySelector('.todo__chase'))
          .map((el) => ({ h: Math.round(el.getBoundingClientRect().height), text: (el.innerText || '').replace(/\\s+/g, ' ').slice(0, 40) }))
          .filter((x) => x.h > 105);

        const misalignedMoney = Array.from(document.querySelectorAll('.money-row__right'))
          .map((el) => {
            const b = el.querySelector('b');
            const btn = el.querySelector('button, .el-button');
            if (!b || !btn) return null;
            const rb = b.getBoundingClientRect();
            const rbtn = btn.getBoundingClientRect();
            if (rb.height === 0 || rbtn.height === 0) return null;
            const diffY = Math.abs((rb.top + rb.height / 2) - (rbtn.top + rbtn.height / 2));
            return diffY > 12 ? { diffY: Math.round(diffY), text: (el.innerText || '').replace(/\\s+/g, ' ') } : null;
          })
          .filter(Boolean);

        // 非原生克制白的突兀大色块检测（饱和深绿/粉底色卡等）
        const loudColorBlocks = Array.from(document.querySelectorAll('section, .el-card, div'))
          .filter((el) => {
            const r = el.getBoundingClientRect();
            if (r.width < 160 || r.height < 60 || el.closest('.v-menu, .layout-border__left, aside')) return false;
            const bg = getComputedStyle(el).backgroundColor;
            const m = bg.match(/rgba?\\((\\d+),\\s*(\\d+),\\s*(\\d+)/);
            if (!m) return false;
            const [_, rr, gg, bb] = m.map(Number);
            // 排除白/浅灰/夜间曜石黑灰/透明/主色蓝按钮
            const isNeutral = Math.max(rr, gg, bb) - Math.min(rr, gg, bb) < 24;
            const isTransparent = bg.includes('0)');
            return !isNeutral && !isTransparent && (gg > rr + 25 || rr > gg + 25);
          })
          .slice(0, 4)
          .map((el) => {
            const r = el.getBoundingClientRect();
            return \`\${el.tagName.toLowerCase()}.\${String(el.className || '').split(/\\s+/)[0]} bg=\${getComputedStyle(el).backgroundColor} [\${Math.round(r.width)}x\${Math.round(r.height)}]\`;
          });
        // 8) 九期硬门禁 A：liquid 下曜石焦点卡必须始终是深邃曜石底（防白底白字复发）
        const relLum = (c) => {
          if (!c) return null;
          const f = (v) => {
            const x = v / 255;
            return x <= 0.03928 ? x / 12.92 : Math.pow((x + 0.055) / 1.055, 2.4);
          };
          return 0.2126 * f(c.r) + 0.7152 * f(c.g) + 0.0722 * f(c.b);
        };
        const lightObsidianCards =
          isNewEdition && pageKind !== 'mobile'
            ? Array.from(document.querySelectorAll('.obs-card, .cd-obsidian'))
                .filter((el) => {
                  const r = el.getBoundingClientRect();
                  return r.width > 40 && r.height > 40 && getComputedStyle(el).display !== 'none';
                })
                .map((el) => {
                  const cs = getComputedStyle(el);
                  const bg = parseRgba(cs.backgroundColor);
                  // 背景必须实底且足够暗：alpha ≥ 0.85 且亮度 < 0.06
                  if (!bg || bg.a < 0.85) return { text: (el.innerText || '').slice(0, 16), bg: cs.backgroundColor, lum: null };
                  const lum = relLum(bg);
                  return lum >= 0.06 ? { text: (el.innerText || '').slice(0, 16), bg: cs.backgroundColor, lum: Number(lum.toFixed(4)) } : null;
                })
                .filter(Boolean)
                .slice(0, 5)
            : [];

        // 9) 九期硬门禁 B：classic 下 .liquid-seg 按钮不得出现原生浏览器灰底/灰框
        const nativeSegButtons =
          expectedEdition === 'classic'
            ? Array.from(document.querySelectorAll('.liquid-seg button'))
                .filter((el) => {
                  const r = el.getBoundingClientRect();
                  return r.width > 8 && r.height > 8 && getComputedStyle(el).display !== 'none';
                })
                .map((el) => {
                  const cs = getComputedStyle(el);
                  const bg = parseRgba(cs.backgroundColor);
                  const bd = parseRgba(cs.borderTopColor);
                  const hasBorder = parseFloat(cs.borderTopWidth || '0') >= 0.9 && Boolean(bd && bd.a > 0.05);
                  // 原生 button 的 appearance 没被清掉 → 灰色实底或自带边框
                  const appearance = cs.appearance || cs.webkitAppearance || '';
                  const nativeLook = appearance === 'auto' || appearance === 'button' || appearance === 'menulist';
                  const grayBg = Boolean(bg && bg.a > 0.05 && Math.abs(bg.r - bg.g) < 12 && Math.abs(bg.g - bg.b) < 12 && bg.r > 200 && bg.r < 250);
                  if (!nativeLook && !grayBg && !hasBorder) return null;
                  return {
                    text: (el.innerText || '').replace(/\\s+/g, ' ').trim().slice(0, 16),
                    bg: cs.backgroundColor,
                    border: \`\${cs.borderTopWidth} \${cs.borderTopColor}\`,
                    appearance: appearance || 'n/a'
                  };
                })
                .filter(Boolean)
                .slice(0, 5)
            : [];

        // 10) 九期硬门禁 C：dark 模式下页面主背景必须是暗色（禁止「字变白、底还是日间亮底」）
        let brightDarkBackdrop = null;
        if (isDark) {
          const root = document.documentElement;
          const candidates = [root, document.body, document.querySelector('#app'), document.querySelector('.lg-shell'), document.querySelector('#gl-canvas')];
          for (const el of candidates) {
            if (!el) continue;
            const cs = getComputedStyle(el);
            const bg = parseRgba(cs.backgroundColor);
            const lum = relLum(bg);
            if (lum != null && lum >= 0.5) {
              brightDarkBackdrop = {
                el: el.tagName.toLowerCase() + (el.id ? '#' + el.id : '') + (el.className ? '.' + String(el.className).trim().split(/\\s+/)[0] : ''),
                bg: cs.backgroundColor,
                lum: Number(lum.toFixed(4))
              };
              break;
            }
          }
        }

        return {

          edition,
          isDark,
          apTheme,
          bodyBg,
          stageBg,
          bodyFont,
          htmlDisplay,
          htmlHeight,
          bodyDisplay,
          bodyTextLen,
          isNotFound,
          leakedArrow,
          leakedObj,
          scrollW,
          overflowX,
          sidebarItems,
          dashChildren,
          clippedHeaders,
          activeOverlays,
          primaryBtns: primaryBtns.slice(0, 8),
          linkBubbles,
          classicSidebarBg,
          classicSidebarWhite,
          mobileGreenControls,
          rawEnglishStages,
          transparentFixedCols,
          hoverFixedCols,
          fixedColOverlap,
          pollutedPlainRadios,
          mobileScrollH,
          mobileNestedCards,
          mobileMachinePrefix,
          mobileCrossTabLens,
          mobileBottomTabs,
          tallTodos,
          misalignedMoney,
          loudColorBlocks,
          lightObsidianCards,
          nativeSegButtons,
          brightDarkBackdrop
        };
      })()`
    },
    sessionId
  )

  const m = evalRes?.result?.value
  if (!m) {
    // 八期：X 光正文为空不再是「静默通过」——页面级测量失败必须显式拦下，
    // 否则 reviewer 拿到的报告看起来全绿其实一个字都没采集
    const why = JSON.stringify(evalRes).slice(0, 600)
    failures.push(`[${pg.name}] X 光采集失败（页面测量脚本异常）: ${String(why).slice(0, 200)}`)
  }
  if (m) {
    if (m.htmlDisplay === 'none' || m.bodyDisplay === 'none' || m.htmlHeight < 40 || m.bodyTextLen < 16) {
      failures.push(`[${pg.name}] 页面白屏或根节点被隐藏 (html.display=${m.htmlDisplay}, h=${m.htmlHeight}, textLen=${m.bodyTextLen})！`)
    }
    if (m.isNotFound) failures.push(`[${pg.name}] 路由命中 404 不存在兜底页！`)
    if (m.leakedArrow) failures.push(`[${pg.name}] 页面出现残缺 HTML 注释符号 (--> 或 <!--)！`)
    if (m.leakedObj) failures.push(`[${pg.name}] 页面出现 [object Object] 渲染错误！`)
    if (m.overflowX > 16) failures.push(`[${pg.name}] 视口 ${pg.w}px 下出现整页横向溢出 (scrollWidth=${m.scrollW}px)！`)
    if (pg.kind === 'workbench' && m.dashChildren.length > 5) {
      failures.push(`[${pg.name}] 工作台顶层堆叠达 ${m.dashChildren.length} 块（上限 5 块）！`)
    }
    if (m.tallTodos.length > 0) {
      failures.push(`[${pg.name}] 发现 ${m.tallTodos.length} 条待办行被异常撑高(>105px): ${JSON.stringify(m.tallTodos[0])}`)
    }
    if (m.misalignedMoney.length > 0) {
      failures.push(`[${pg.name}] 待催回款金额与按钮发生上下错位: ${JSON.stringify(m.misalignedMoney[0])}`)
    }
    if (m.linkBubbles.length > 0) {
      failures.push(`[${pg.name}] 新版出现 ${m.linkBubbles.length} 个链接/文字按钮蓝框气泡: ${JSON.stringify(m.linkBubbles[0])}`)
    }
    if (pg.edition === 'classic' && m.classicSidebarWhite) {
      failures.push(`[${pg.name}] 经典老版侧栏被污染为白色 (${m.classicSidebarBg})！`)
    }
    if (pg.edition === 'classic' && !pg.dark && m.isDark) {
      failures.push(`[${pg.name}] 经典老版日间态被误强制切入 dark 暗黑模式！`)
    }
    if (m.mobileGreenControls.length > 0) {
      failures.push(`[${pg.name}] 移动端仍残留 ${m.mobileGreenControls.length} 个旧墨绿控件: ${JSON.stringify(m.mobileGreenControls[0])}`)
    }
    if (m.rawEnglishStages.length > 0) {
      failures.push(`[${pg.name}] 表格出现未汉化英文阶段原值: ${JSON.stringify(m.rawEnglishStages[0])}`)
    }
    if (m.clippedHeaders.length > 0) {
      failures.push(`[${pg.name}] 表格出现表头截断列: ${JSON.stringify(m.clippedHeaders[0])}`)
    }
    if (m.transparentFixedCols.length > 0) {
      failures.push(`[${pg.name}] 固定列背景透明导致叠字: ${JSON.stringify(m.transparentFixedCols[0])}`)
    }
    if ((m.fixedColOverlap || []).length > 0) {
      failures.push(`[${pg.name}] 新版仍残留会叠字的固定列操作单元格: ${JSON.stringify(m.fixedColOverlap[0])}`)
    }
    // 八期 B-07 门禁：带表单的新版弹窗/抽屉不得 0 分组盒（严禁只用全局 .el-dialog CSS 敷衍）
    if (pg.kind === 'popup' && (pg.edition || 'liquid') !== 'classic') {
      ;(m.activeOverlays || []).forEach((line) => {
        const inputs = Number((line.match(/字段=(\\d+)/) || [])[1] || 0)
        const groups = Number((line.match(/分组盒=(\\d+)/) || [])[1] || 0)
        // 助手抽屉的豁免只对「纯输入欢迎态」（字段<=1，就是那个输入框）成立；
        // 一旦抽屉里出现待确认表单（字段>1），同样必须分组盒 > 0，否则就是没真落地模板。
        const isAgentWelcomeOnly = /agent-drawer/.test(line) && inputs <= 1
        if (inputs > 0 && groups === 0 && !isAgentWelcomeOnly) {
          failures.push(`[${pg.name}] 弹窗有 ${inputs} 个输入字段却 0 分组盒（未真实落地 ChInsetGroup）: ${line}`)
        }
      })
    }
    if ((m.hoverFixedCols || []).length > 0) {
      failures.push(`[${pg.name}] 悬停行固定列背景透明导致叠字: ${JSON.stringify(m.hoverFixedCols[0])}`)
    }
    if (m.pollutedPlainRadios.length > 0) {
      failures.push(`[${pg.name}] 普通单选组被误套灰色凹槽底色: ${JSON.stringify(m.pollutedPlainRadios[0])}`)
    }
    // 九期门禁 A：liquid 曜石卡必须始终是深邃曜石底
    if ((m.lightObsidianCards || []).length > 0) {
      failures.push(`[${pg.name}] 曜石焦点卡背景不是深邃曜石实底（白底白字复发）: ${JSON.stringify(m.lightObsidianCards[0])}`)
    }
    // 九期门禁 B：classic 下 .liquid-seg 按钮不得出现原生浏览器灰底/灰框
    if ((m.nativeSegButtons || []).length > 0) {
      failures.push(`[${pg.name}] 经典老版 .liquid-seg 出现原生浏览器灰底/灰框按钮: ${JSON.stringify(m.nativeSegButtons[0])}`)
    }
    // 九期门禁 C：dark 模式下主背景必须是暗色
    if (m.brightDarkBackdrop) {
      failures.push(`[${pg.name}] 夜间模式主背景仍为日间高亮底（白底白字复发）: ${JSON.stringify(m.brightDarkBackdrop)}`)
    }
    if (strictMobile && pg.kind === 'mobile') {
      const isMobileHome = pg.key === '09-mobile-home' || pg.key === '09b-mobile-home-night'
      if (isMobileHome) {
        if (m.mobileScrollH > 2200) {
          failures.push(`[${pg.name}] 移动端首页高度达 ${m.mobileScrollH}px（八期上限 2200px）！`)
        }
        if (m.mobileNestedCards > 0) {
          failures.push(`[${pg.name}] 移动端首页发现 ${m.mobileNestedCards} 处嵌套描边白卡！`)
        }
        if (m.mobileMachinePrefix.length > 0) {
          failures.push(`[${pg.name}] 移动端首页裸露机读前缀: ${m.mobileMachinePrefix.join(', ')}`)
        }
        if (m.mobileBottomTabs.length > 0) {
          const hasProjOrOpps = m.mobileBottomTabs.some((t) => t === '项目' || t === '商机')
          const hasCore =
            m.mobileBottomTabs.includes('今日') &&
            hasProjOrOpps &&
            m.mobileBottomTabs.includes('随手记') &&
            m.mobileBottomTabs.includes('核账')
          if (!hasCore) {
            failures.push(
              `[${pg.name}] 移动端底栏核心入口缺失，当前为 [${m.mobileBottomTabs.join('/')}]（应含 今日/项目/随手记/核账）！`
            )
          }
        }
      } else if (m.mobileCrossTabLens) {
        failures.push(`[${pg.name}] 非首页移动端页签仍显示 #lensBar（全部/跑单/交付/核账），存在跨页穿帮！`)
      }
    }

    xrayLines.push(`## [${pg.key}.png] ${pg.name} (${pg.w}x${pg.h})`)
    xrayLines.push(
      `- X光取证: edition=${m.edition}, dark=${m.isDark}, apTheme=${m.apTheme}, htmlDisplay=${m.htmlDisplay}, textLen=${m.bodyTextLen}, bodyBg=${m.bodyBg}, stageBg=${m.stageBg}, classicSidebarBg=${m.classicSidebarBg || 'n/a'}, linkBubbles=${m.linkBubbles.length}, mobileGreenControls=${m.mobileGreenControls.length}, rawEnglishStages=${m.rawEnglishStages.length}, clippedHeaders=${m.clippedHeaders.length}, transparentFixedCols=${m.transparentFixedCols.length}, hoverFixedCols=${(m.hoverFixedCols || []).length}, pollutedPlainRadios=${m.pollutedPlainRadios.length}`
    )
    if (pg.kind === 'mobile') {
      const isHomeShot = pg.key === '09-mobile-home' || pg.key === '09b-mobile-home-night'
      xrayLines.push(
        `- [八期移动端X光] scrollH=${m.mobileScrollH}px | 嵌套白卡=${m.mobileNestedCards} | 机读前缀=${m.mobileMachinePrefix.length ? m.mobileMachinePrefix.join(',') : '无'} | ${isHomeShot ? '首页lensBar可见' : '非首页lensBar'}=${m.mobileCrossTabLens} | 底栏=[${m.mobileBottomTabs.join('/')}]`
      )
    }
    xrayLines.push(`- 字体: ${m.bodyFont}`)
    xrayLines.push(`- 横向溢出: ${m.overflowX}px | 表头截断列: ${m.clippedHeaders.length ? JSON.stringify(m.clippedHeaders) : '无'} | 突兀底色块: ${m.loudColorBlocks.length ? m.loudColorBlocks.join('; ') : '无'}`)
    if (pg.key === '01-workbench' && m.sidebarItems.length) {
      xrayLines.push(`- 左侧全局导航可见项: ${m.sidebarItems.join(' | ')}`)
    }
    if (m.primaryBtns.length) {
      xrayLines.push(`- 当前屏主色按钮(${m.primaryBtns.length}): ${m.primaryBtns.join(', ')}`)
    }
    if (m.activeOverlays.length) {
      xrayLines.push(`- 当前打开弹窗/抽屉: ${m.activeOverlays.join(' ; ')}`)
    }
    if (m.dashChildren.length) {
      for (const c of m.dashChildren) {
        xrayLines.push(`  * ${c.tag} [y=${c.y}, ${c.w}x${c.h}] "${c.sample}"`)
      }
    }
    xrayLines.push('')
  }

  const shot = await cdp.send('Page.captureScreenshot', { format: 'png' }, sessionId)
  if (shot?.data) {
    fs.writeFileSync(path.join(shotDir, `${pg.key}.png`), Buffer.from(shot.data, 'base64'))
  }
}

async function main() {
  const userDataDir = fs.mkdtempSync(path.join(os.tmpdir(), 'ch-probe-'))
  const tokenData = await tryLogin()
  // 登录失败时以前会静默转「未登录态」截一堆登录页/404 仍然 exit 0，结果全部无效——现在直接失败退出
  if (!tokenData?.accessToken && process.env.CHANNEL_PROBE_ALLOW_ANON !== '1') {
    console.error(
      '❌ [探针登录失败] 账号密码不对或 SSH 内部通道不可用；请检查 ~/.config/openchamber/probe-auth.json（或设 CHANNEL_PROBE_ALLOW_ANON=1 只拍公开页）'
    )
    process.exit(2)
  }
  const firstProjectId = await fetchFirstProjectId(tokenData?.accessToken)
  const { proc, wsEndpoint } = await startChrome(userDataDir)
  const cdp = new CdpSession(wsEndpoint)
  const failures = []
  const xrayLines = [
    `# 全站真机视觉与弹窗交互 X 光报告 (${new Date().toISOString()})`,
    `- 探测站点: ${BASE_URL}`,
    `- 登录状态: ${tokenData ? '已登录真实业务会话' : '未登录公开态'}`,
    `- 截图目录: .openchamber/screenshots/latest/`,
    ''
  ]

  try {
    await cdp.connect()
    const { targetId } = await cdp.send('Target.createTarget', { url: 'about:blank' })
    const { sessionId } = await cdp.send('Target.attachToTarget', { targetId, flatten: true })

    await cdp.send('Page.enable', {}, sessionId)
    await cdp.send('Runtime.enable', {}, sessionId)
    await cdp.send('Network.enable', {}, sessionId)

    if (tokenData) {
      await cdp.send('Page.navigate', { url: `${BASE_URL}/favicon.ico` }, sessionId)
      await sleep(450)
      const injectExpr = `(() => {
        const exp = 2147483647000;
        const wrap = (val) => JSON.stringify({ c: Date.now(), e: exp, v: JSON.stringify(val) });
        localStorage.setItem('ACCESS_TOKEN', wrap(${JSON.stringify(tokenData.accessToken)}));
        localStorage.setItem('REFRESH_TOKEN', wrap(${JSON.stringify(tokenData.refreshToken || '')}));
        localStorage.setItem('tenantId', wrap(1));
        localStorage.setItem('CHANNEL_UI_EDITION', 'liquid');
        localStorage.setItem('channel_mobile_token', ${JSON.stringify(tokenData.accessToken)});
        localStorage.setItem('channel_mobile_refresh', ${JSON.stringify(tokenData.refreshToken || '')});
        return true;
      })()`
      await cdp.send('Runtime.evaluate', { expression: injectExpr }, sessionId)
    }

    const defaultSuite = tokenData
      ? [
          { key: '01-workbench', name: '工作台与全局壳层(日间)', url: `${BASE_URL}/channel/workbench`, w: 1440, h: 900, kind: 'workbench', dark: false },
          { key: '01b-workbench-night', name: '工作台与全局壳层(夜间)', reuseCurrentPage: true, w: 1440, h: 900, kind: 'workbench', dark: true },
          {
            key: '02-header-popup',
            name: '顶栏记一笔/助手弹出抽屉(日间)',
            reuseCurrentPage: true,
            w: 1440,
            h: 900,
            kind: 'popup',
            dark: false,
            clickExpr: `(() => {
              const pick = (el) =>
                el && /记一笔|收件箱/.test((el.textContent || '').trim()) && (el.matches('button, [role="button"], a') || getComputedStyle(el).cursor === 'pointer');
              const cands = Array.from(document.querySelectorAll('.ap-top *, .ap-top'));
              const btn = cands.find(pick) || Array.from(document.querySelectorAll('header *')).find(pick) || Array.from(document.querySelectorAll('div, button, span')).find(pick);
              if (btn) { (btn.closest('button, [role="button"], a') || btn).click(); return true; }
              return false;
            })()`
          },
          { key: '03-project-board', name: '项目主看板表格与筛选栏(日间)', url: `${BASE_URL}/channel/project`, w: 1440, h: 900, kind: 'board', dark: false },
          {
            key: '04-project-create-modal',
            name: '新建项目弹出窗表单(日间)',
            reuseCurrentPage: true,
            w: 1440,
            h: 900,
            kind: 'popup',
            dark: false,
            clickExpr: `(() => {
              const btn = Array.from(document.querySelectorAll('button')).find((b) => /新建项目|新建商机/.test(b.innerText || ''));
              if (btn) { btn.click(); return true; }
              return false;
            })()`
          },
          { key: '04b-project-create-modal-night', name: '新建项目弹出窗表单(夜间)', reuseCurrentPage: true, w: 1440, h: 900, kind: 'popup', dark: true },
          ...(firstProjectId
            ? [
                {
                  key: '05-project-detail',
                  name: `项目一页详情与子页签 (id=${firstProjectId})`,
                  url: `${BASE_URL}/channel/project/detail?id=${firstProjectId}`,
                  w: 1440,
                  h: 900,
                  kind: 'detail',
                  dark: false
                }
              ]
            : []),
          { key: '06-channel-ledger', name: '渠道名录与往来账本', url: `${BASE_URL}/channel/ledger`, w: 1440, h: 900, kind: 'generic', dark: false },
          { key: '07-finance-center', name: '财务中心台账与操作区', url: `${BASE_URL}/channel/finance`, w: 1440, h: 900, kind: 'generic', dark: false },
          { key: '07b-finance-invoice', name: '财务开票台账(固定列实底检测)', url: `${BASE_URL}/channel/finance?tab=invoice`, w: 1440, h: 900, kind: 'generic', dark: false },
          { key: '08-review-board', name: '复盘分析与数据看板', url: `${BASE_URL}/channel/review-board`, w: 1440, h: 900, kind: 'generic', dark: false },
          { key: '09-mobile-home', name: '移动端 /m/ 首页(日间)', url: `${BASE_URL}/m/`, w: 390, h: 844, kind: 'mobile', dark: false },
          { key: '09b-mobile-home-night', name: '移动端 /m/ 首页(夜间)', reuseCurrentPage: true, w: 390, h: 844, kind: 'mobile', dark: true },
          {
            key: '10-mobile-popup-tab',
            name: '移动端 /m/ 随手记/交互页签',
            reuseCurrentPage: true,
            w: 390,
            h: 844,
            kind: 'mobile',
            dark: false,
            clickExpr: `(() => {
              const tab = Array.from(document.querySelectorAll('nav *, button, a, div, span')).find(
                (el) => /^(随手记|记一笔)$/.test((el.innerText || '').trim()) && el.getBoundingClientRect().height > 8
              );
              if (tab) { tab.click(); return true; }
              return false;
            })()`
          },
          { key: '11-classic-day', name: '经典老版工作台与深蓝侧栏(日间)', url: `${BASE_URL}/channel/workbench`, w: 1440, h: 900, kind: 'workbench', dark: false, edition: 'classic' },
          { key: '11b-classic-night', name: '经典老版工作台与深蓝侧栏(夜间)', reuseCurrentPage: true, w: 1440, h: 900, kind: 'workbench', dark: true, edition: 'classic' }
        ]
      : [
          { key: '01-login', name: 'PC登录页', url: `${BASE_URL}/login`, w: 1440, h: 900, kind: 'public', dark: false },
          { key: '09-mobile-home', name: '移动端 /m/', url: `${BASE_URL}/m/`, w: 390, h: 844, kind: 'mobile', dark: false }
        ]

    const pages = onlyExtra && extraSpecs.length > 0 ? extraSpecs : [...defaultSuite, ...extraSpecs]

    let currentEdition = 'liquid'
    for (const pg of pages) {
      cdp.events.length = 0
      const targetEdition = pg.edition || 'liquid'
      await cdp.send(
        'Emulation.setDeviceMetricsOverride',
        { width: pg.w, height: pg.h, deviceScaleFactor: 1.5, mobile: pg.kind === 'mobile' },
        sessionId
      )
      await cdp.send(
        'Emulation.setEmulatedMedia',
        { features: [{ name: 'prefers-color-scheme', value: pg.dark ? 'dark' : 'light' }] },
        sessionId
      )
      const editionChanged = targetEdition !== currentEdition
      if (editionChanged) {
        await cdp.send(
          'Runtime.evaluate',
          {
            expression: `(() => {
              localStorage.setItem('CHANNEL_UI_EDITION', ${JSON.stringify(targetEdition)});
              document.documentElement.setAttribute('data-ui-edition', ${JSON.stringify(targetEdition)});
            })()`
          },
          sessionId
        ).catch(() => null)
        currentEdition = targetEdition
      }
      if ((!pg.reuseCurrentPage || editionChanged) && pg.url) {
        await cdp.send('Page.navigate', { url: pg.url }, sessionId)
        await waitForPageReady(cdp, sessionId, pg.kind)
      }
      // 同步切换 DOM 级日/夜类名与属性（兼容 Element Plus html.dark、Apple data-ap-theme 与移动端 /m/ data-theme）
      await cdp.send(
        'Runtime.evaluate',
        {
          expression: `(() => {
            const isDark = ${Boolean(pg.dark)};
            const ed = ${JSON.stringify(targetEdition)};
            localStorage.setItem('CHANNEL_UI_EDITION', ed);
            document.documentElement.setAttribute('data-ui-edition', ed);
            document.documentElement.classList.toggle('dark', isDark);
            document.documentElement.setAttribute('data-theme', isDark ? 'dark' : 'light');
            document.documentElement.setAttribute('data-ap-theme', isDark ? 'dark' : 'light');
            if (document.body) document.body.classList.toggle('dark', isDark);
            // 九期：日/夜真相同时落到两套持久化键 —— PC 端 qd_lg_ui_v6 的 mode、移动端 qd_lg_mob_v1 的 mode，
            // 否则页面内 JS（外观引擎 / /m/ 引擎）会把外部切暗当成「没人改过」而把状态掰回日间。
            try {
              const k1 = 'qd_lg_ui_v6';
              const s1 = JSON.parse(localStorage.getItem(k1) || '{}') || {};
              s1.mode = isDark ? 'dark' : 'light';
              localStorage.setItem(k1, JSON.stringify(s1));
              const k2 = 'qd_lg_mob_v1';
              const s2 = JSON.parse(localStorage.getItem(k2) || '{}') || {};
              s2.mode = isDark ? 'dark' : 'light';
              localStorage.setItem(k2, JSON.stringify(s2));
            } catch (e) {}
          })()`
        },
        sessionId
      ).catch(() => null)
      await sleep(250)
      if (pg.clickExpr || pg.clickSelector) {
        await triggerClick(cdp, sessionId, pg.clickExpr || pg.clickSelector)
      }
      // 八期 B-02：助手「待确认卡片」是纯前端组件，AI 通道故障时真对话调不出来。
      // 用 App.vue 暴露的只读组件根 + ChannelAgentPanel.previewPending 注入一份确定的
      // pending 状态，让 AgentPendingForm 的 ChInsetGroup 模板真的渲染并被 X 光取证。
      if (pg.injectPendingAgent) {
        const expr = fs.readFileSync(path.join(repoRoot, '.rvtmp', 'agent-pending-click.js'), 'utf8')
        const r = await cdp.send('Runtime.evaluate', { returnByValue: true, expression: expr }, sessionId).catch(() => null)
        if (!r?.result?.value) failures.push(`[${pg.name}] 助手待确认卡片注入失败（拿不到 ChannelAgentPanel.previewPending）`)
        await sleep(1200)
      }
      await measureAndCapture(cdp, sessionId, pg, shotDir, failures, xrayLines)
    }

    // 壳层入口实测：逐个点左侧一级导航，任何一项点进 404 兜底页就判失败。
    // 起因：菜单重组后侧栏写死的旧路径（如 /channel/accounts）与真实路由脱节，
    // 页面本身探针全绿，但用户一点「渠道」就是 404 —— 这类死入口必须被门禁抓住。
    const navReport = await auditShellNav(cdp, sessionId, failures, xrayLines).catch(() => null)
    if (navReport) console.log('   · 壳层入口实测：' + navReport)
  } finally {
    cdp.close()
    proc.kill('SIGKILL')
    fs.rmSync(userDataDir, { recursive: true, force: true })
  }

  const xrayPath = path.join(tmpDir, 'ui-xray-summary.txt')
  // 八期：报告按页合并写回——同一张图只保留最新一节，其余历史页取证原样保留。
  // 起因：定向探针（--only-extra）会把整份报告覆盖成只剩当次几张图，
  // 复审时「声称补录的取证行」在文件里根本不存在。报告必须是累计的单份最终文件。
  const existing = fs.existsSync(xrayPath) ? fs.readFileSync(xrayPath, 'utf8') : ''
  // 旧版报告曾被写坏（逐字符换行），这里识别并直接丢弃，只保留本次新报告
  const existingUsable = existing && !/\n\s*\n\s*\n/.test(existing) && existing.split('\n').every((line) => line.length < 400)
  const sectionKey = (block) => {
    const m = block.match(/^## \[([^\]]+)\]/m)
    return m ? m[1] : null
  }
  const splitSections = (text) => {
    const head = []
    const sections = []
    let current = null
    for (const line of text.split('\n')) {
      if (line.startsWith('## [')) {
        current = [line]
        sections.push(current)
      } else if (current) {
        current.push(line)
      } else {
        head.push(line)
      }
    }
    return { head: head.join('\n').replace(/\s+$/, ''), sections: sections.map((s) => s.join('\n').replace(/\s+$/, '')) }
  }
  const fresh = splitSections(xrayLines.join('\n'))
  const merged = new Map()
  if (existingUsable) {
    const prev = splitSections(existing)
    for (const block of prev.sections) {
      const key = sectionKey(block)
      if (key) merged.set(key, block)
    }
  }
  for (const block of fresh.sections) {
    const key = sectionKey(block)
    if (key) merged.set(key, block)
  }
  const mergedText = [fresh.head, '', [...merged.values()].join('\n\n'), ''].join('\n')
  fs.writeFileSync(xrayPath, mergedText, 'utf8')

  if (failures.length > 0) {
    console.error('❌ [真机浏览器像素门禁拦截] 发现致命渲染破损，请立即修复后重测：')
    for (const f of failures) console.error('   - ' + f)
    process.exit(1)
  }

  console.log(`✅ [全站真机视觉探针完成] 已更新页面与弹窗截图至 .openchamber/screenshots/latest/，视觉 X 光报告已写入 .rvtmp/ui-xray-summary.txt`)
}


/**
 * 壳层入口实测：把左侧一级入口逐个点一遍，检查是否落到 404 兜底页。
 * - 新版（.ap-side）与老版（.el-menu）两种壳层都会点；
 * - 每一项之前都先回到起点页，避免子路由状态互相影响；
 * - 任一项 404 记入 failures（致命），结果同时写进 X 光报告。
 * @returns {Promise<string|null>} 一行摘要；没有壳层时返回 null
 */
/**
 * 打开工作台并指定壳层版本。
 * 必须在导航「之后」再写一次 data-ui-edition：SPA 启动时会按 localStorage 重置一次属性，
 * 只写在导航前会被覆盖，导致老版那一轮实际量到的是新版侧栏。
 */
async function openWorkbench(cdp, sessionId, edition = 'liquid') {
  await cdp
    .send(
      'Runtime.evaluate',
      { expression: `localStorage.setItem('CHANNEL_UI_EDITION', ${JSON.stringify(edition)})` },
      sessionId
    )
    .catch(() => null)
  await cdp.send('Page.navigate', { url: `${BASE_URL}/channel/workbench` }, sessionId).catch(() => null)
  await waitForPageReady(cdp, sessionId, 'workbench').catch(() => null)
  await cdp
    .send(
      'Runtime.evaluate',
      {
        expression: `(() => {
          localStorage.setItem('CHANNEL_UI_EDITION', ${JSON.stringify(edition)});
          document.documentElement.setAttribute('data-ui-edition', ${JSON.stringify(edition)});
          return document.documentElement.getAttribute('data-ui-edition');
        })()`
      },
      sessionId
    )
    .catch(() => null)
  await sleep(600)
}

const openWorkbenchWithLiquid = (cdp, sessionId) => openWorkbench(cdp, sessionId, 'liquid')

async function auditShellNav(cdp, sessionId, failures, xrayLines) {
  const evalJson = (expression) =>
    cdp
      .send('Runtime.evaluate', { returnByValue: true, expression }, sessionId)
      .then((r) => r?.result?.value)
      .catch(() => null)

  // 新版与经典老版两套壳层都要点：老版菜单树是另一份数据，新版修好不代表老版没死入口。
  // 先测老版（侧栏最深蓝、菜单最全），再切回新版 —— 与用户实际打开网站的第一屏一致。
  const reports = []
  for (const edition of ['classic', 'liquid']) {
    await cdp
      .send(
        'Runtime.evaluate',
        {
          expression: `(() => {
            localStorage.setItem('CHANNEL_UI_EDITION', ${JSON.stringify(edition)});
            document.documentElement.setAttribute('data-ui-edition', ${JSON.stringify(edition)});
          })()`
        },
        sessionId
      )
      .catch(() => null)
    const report = await auditShellNavOnce(cdp, sessionId, edition, failures, xrayLines)
    if (report) reports.push(`${edition === 'classic' ? '老版' : '新版'} ${report}`)
  }
  return reports.length ? reports.join(' | ') : null
}

/** 单一壳层的一次入口实测 */
async function auditShellNavOnce(cdp, sessionId, edition, failures, xrayLines) {
  const evalJson = (expression) =>
    cdp
      .send('Runtime.evaluate', { returnByValue: true, expression }, sessionId)
      .then((r) => r?.result?.value)
      .catch(() => null)

  // 先落到一个有壳层的页面（按本轮要测的版本）
  await openWorkbench(cdp, sessionId, edition)
  await waitForPageReady(cdp, sessionId, 'workbench').catch(() => null)
  await sleep(500)

  const info = await evalJson(`(() => {
    // 只认新版壳层的 6 个一级入口；老版菜单的父子项名字会重复，容易点重复项，单独再测一遍
    const liquid = [...document.querySelectorAll('.lg-side__nav .lg-side__item')];
    const apple = [...document.querySelectorAll('.ap-side__nav .ap-side__item')];
    const shell = liquid.length ? liquid : apple;
    if (shell.length) {
      return {
        kind: 'apple',
        labels: shell.map(
          (el) =>
            (el.querySelector('.lg-side__label, .ap-side__label')?.textContent || '').trim()
        )
      };
    }
    const legacy = [...document.querySelectorAll('.el-sub-menu__title, .el-menu-item')]
      .filter((el) => el.getBoundingClientRect().height > 8)
      .slice(0, 9)
      .map((el) => (el.textContent || '').trim());
    return legacy.length ? { kind: 'legacy', labels: legacy } : null;
  })()`)
  if (!info || !info.labels?.length) return null

  const selector =
    info.kind === 'apple'
      ? '.lg-side__nav .lg-side__item, .ap-side__nav .ap-side__item'
      : '.el-sub-menu__title, .el-menu-item'
  const startUrl = `${BASE_URL}/channel/workbench`
  const good = []
  const bad = []

  for (let i = 0; i < info.labels.length; i++) {
    // 每项之前回到起点页：导航后再写一次壳层版本，避免 SPA 启动覆盖
    await openWorkbench(cdp, sessionId, edition)
    await sleep(300)
    const clicked = await evalJson(`(() => {
      const items = [...document.querySelectorAll(${JSON.stringify(selector)})].filter(
        (el) => el.getBoundingClientRect().height > 8
      );
      const el = items[${i}];
      if (!el) return false;
      el.click();
      return true;
    })()`)
    if (!clicked) continue
    await sleep(1800)
    const state = await evalJson(`(() => ({
      path: location.pathname,
      notFound: document.body.innerText.includes('抱歉，您访问的页面不存在')
    }))()`)
    if (!state) continue
    if (state.notFound) {
      bad.push(`${info.labels[i]} → ${state.path}`)
      failures.push(`[壳层入口 404] 点侧栏「${info.labels[i]}」落到 ${state.path} 的 404 兜底页！`)
    } else {
      good.push(`${info.labels[i]} → ${state.path}`)
    }
  }

  // 复位，后面的截图不受影响（固定回新版工作台）
  await openWorkbenchWithLiquid(cdp, sessionId)

  xrayLines.push('')
  xrayLines.push(`## [壳层入口实测] ${info.kind === 'apple' ? '新版侧栏' : '经典老版菜单'} · ${bad.length ? `${bad.length} 项 404` : '全部可点'}`)
  xrayLines.push(`- 通过 ${good.length} 项：${good.join('；') || '无'}`)
  if (bad.length) xrayLines.push(`- 404 ${bad.length} 项：${bad.join('；')}`)

  return `${good.length} 项可点${bad.length ? `，${bad.length} 项 404：${bad.join('；')}` : '，零 404'}`
}

main().catch((err) => {
  console.error('❌ [浏览器探针执行异常]', err.message)
  process.exit(1)
})
