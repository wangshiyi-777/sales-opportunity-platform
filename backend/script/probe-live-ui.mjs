#!/usr/bin/env node
/**
 * 零额度真机浏览器像素几何探针 + 自动高清截屏 + DOM 布局 X 光摘要生成器
 * - 零第三方 npm 依赖：直接使用 Node 22 原生 fetch + WebSocket 驱动本机 Google Chrome (CDP)
 * - 作用：
 *   1) 0 Token 硬门禁拦截：页面 JS 报错、裸露 `-->` 乱码、1440px 横向挤压溢出、待办行竖排撑高(>105px)、
 *      右栏金额与按钮掉行错位、首页顶层模块堆叠超标(>5块)
 *   2) 自动保存最新真机截图至 .openchamber/screenshots/latest/（供 @visual-eye 看图质检）
 *   3) 输出极简 80 行《真机像素布局 X 光片》至 .rvtmp/ui-xray-summary.txt（供稀缺额度的 @chief-critic zai-glm-5-3 单轮花 ~3000 词元把关）
 */
import { spawn } from 'node:child_process'
import fs from 'node:fs'
import path from 'node:path'
import os from 'node:os'

const BASE_URL = (process.env.CHANNEL_PROBE_URL || 'http://110.40.203.68:13712').replace(/\/$/, '')
const CHROME_BIN =
  process.env.CHROME_BIN || '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'

const repoRoot = process.cwd()
const shotDir = path.join(repoRoot, '.openchamber', 'screenshots', 'latest')
const tmpDir = path.join(repoRoot, '.rvtmp')
fs.mkdirSync(shotDir, { recursive: true })
fs.mkdirSync(tmpDir, { recursive: true })

if (!fs.existsSync(CHROME_BIN)) {
  console.log('⚠️ 未找到本机 Google Chrome，跳过浏览器像素探针。')
  process.exit(0)
}

// 读取可选的探针登录凭证（优先环境变量，其次 ~/.config/openchamber/probe-auth.json，最后尝试默认测试号 1 次）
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

async function tryLogin() {
  const cred = resolveAuth()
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
  const deadline = Date.now() + 16000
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
            if (kind === 'ledger') return Boolean(document.querySelector('.el-table, .el-tabs, section'));
            if (kind === 'mobile') return (document.body?.innerText || '').length > 60;
            return (document.body?.innerText || '').length > 20;
          })()`
        },
        sessionId
      )
      if (res?.result?.value === true) {
        await sleep(900)
        return true
      }
    } catch {}
    await sleep(400)
  }
  return false
}

async function main() {
  const userDataDir = fs.mkdtempSync(path.join(os.tmpdir(), 'ch-probe-'))
  const tokenData = await tryLogin()
  const { proc, wsEndpoint } = await startChrome(userDataDir)
  const cdp = new CdpSession(wsEndpoint)
  const failures = []
  const xrayLines = [
    `# 真机浏览器像素布局 X 光报告 (${new Date().toISOString()})`,
    `- 探测站点: ${BASE_URL}`,
    `- 登录状态: ${tokenData ? '已拿到真实会话 Token（渲染登录态真实业务画面）' : '未配置或密码已改（仅渲染公开入口/H5外壳；可在 ~/.config/openchamber/probe-auth.json 配置 {"username":"admin","password":"xxx"} 开启全页面登录态探测）'}`,
    ''
  ]

  try {
    await cdp.connect()
    const { targetId } = await cdp.send('Target.createTarget', { url: 'about:blank' })
    const { sessionId } = await cdp.send('Target.attachToTarget', { targetId, flatten: true })

    await cdp.send('Page.enable', {}, sessionId)
    await cdp.send('Runtime.enable', {}, sessionId)
    await cdp.send('Network.enable', {}, sessionId)

    // 预注入登录 Token 到 localStorage（适配 web-storage-cache 与 /m/）
    if (tokenData) {
      await cdp.send('Page.navigate', { url: `${BASE_URL}/favicon.ico` }, sessionId)
      await sleep(500)
      const injectExpr = `(() => {
        const exp = 2147483647000;
        const wrap = (val) => JSON.stringify({ c: Date.now(), e: exp, v: JSON.stringify(val) });
        localStorage.setItem('ACCESS_TOKEN', wrap(${JSON.stringify(tokenData.accessToken)}));
        localStorage.setItem('REFRESH_TOKEN', wrap(${JSON.stringify(tokenData.refreshToken || '')}));
        localStorage.setItem('tenantId', wrap(1));
        localStorage.setItem('channel_mobile_token', ${JSON.stringify(tokenData.accessToken)});
        localStorage.setItem('channel_mobile_refresh', ${JSON.stringify(tokenData.refreshToken || '')});
        return true;
      })()`
      await cdp.send('Runtime.evaluate', { expression: injectExpr }, sessionId)
    }

    const pages = tokenData
      ? [
          { key: '1-workbench', name: '工作台首页', url: `${BASE_URL}/channel/workbench`, w: 1440, h: 900, kind: 'workbench' },
          { key: '2-board', name: '项目主看板', url: `${BASE_URL}/channel/project`, w: 1440, h: 900, kind: 'board' },
          { key: '3-ledger', name: '渠道与回款账本', url: `${BASE_URL}/channel/ledger`, w: 1440, h: 900, kind: 'ledger' },
          { key: '4-mobile', name: '移动端 /m/', url: `${BASE_URL}/m/`, w: 390, h: 844, kind: 'mobile' }
        ]
      : [
          { key: '1-login', name: 'PC登录入口', url: `${BASE_URL}/login`, w: 1440, h: 900, kind: 'public' },
          { key: '4-mobile', name: '移动端 /m/', url: `${BASE_URL}/m/`, w: 390, h: 844, kind: 'mobile' }
        ]

    for (const pg of pages) {
      cdp.events.length = 0
      await cdp.send(
        'Emulation.setDeviceMetricsOverride',
        { width: pg.w, height: pg.h, deviceScaleFactor: 1.5, mobile: pg.kind === 'mobile' },
        sessionId
      )
      await cdp.send('Page.navigate', { url: pg.url }, sessionId)
      await waitForPageReady(cdp, sessionId, pg.kind)

      // 收集页面运行时异常
      const pageErrors = cdp.events
        .filter((e) => e.method === 'Runtime.exceptionThrown')
        .map((e) => e.params?.exceptionDetails?.text || 'JS Exception')
      if (pageErrors.length > 0) {
        failures.push(`[${pg.name}] 捕获到浏览器未处理 JS 异常: ${pageErrors.slice(0, 2).join('; ')}`)
      }

      // 执行页面内像素几何测量
      const evalRes = await cdp.send(
        'Runtime.evaluate',
        {
          returnByValue: true,
          expression: `(() => {
            const bodyText = document.body?.innerText || '';
            const leakedArrow = bodyText.includes('-->') || bodyText.includes('<!--');
            const leakedObj = bodyText.includes('[object Object]');
            const scrollW = document.documentElement.scrollWidth;
            const innerW = window.innerWidth;
            const overflowX = scrollW - innerW;

            // 顶层工作台模块统计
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
                  sample: (el.innerText || '').replace(/\\s+/g, ' ').slice(0, 48)
                };
              });

            // 待办行异常拉高检测（排除已展开话术预览的行）
            const tallTodos = Array.from(document.querySelectorAll('.todo__row'))
              .filter((el) => !el.querySelector('.todo__chase'))
              .map((el) => ({ h: Math.round(el.getBoundingClientRect().height), text: (el.innerText || '').replace(/\\s+/g, ' ').slice(0, 50) }))
              .filter((x) => x.h > 105);

            // 右栏待催回款金额与按钮错位检测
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

            // 通用可见主区块概览（前 8 个可见 section/table/header）
            const blocks = Array.from(document.querySelectorAll('header, section, .el-table, .board-head, .board-filters, .detail-head, .money-strip'))
              .filter((el) => {
                const r = el.getBoundingClientRect();
                return r.height > 8 && r.width > 40;
              })
              .slice(0, 10)
              .map((el) => {
                const r = el.getBoundingClientRect();
                return \`\${el.tagName.toLowerCase()}.\${String(el.className || '').trim().split(/\\s+/)[0] || 'box'} [y=\${Math.round(r.top)}, \${Math.round(r.width)}x\${Math.round(r.height)}] "\${(el.innerText || '').replace(/\\s+/g, ' ').slice(0, 42)}"\`;
              });

            return { leakedArrow, leakedObj, scrollW, innerW, overflowX, dashChildren, tallTodos, misalignedMoney, blocks };
          })()`
        },
        sessionId
      )

      const m = evalRes?.result?.value
      if (m) {
        if (m.leakedArrow) failures.push(`[${pg.name}] 页面可见文字出现残缺 HTML 注释符号 (--> 或 <!--)！`)
        if (m.leakedObj) failures.push(`[${pg.name}] 页面可见文字出现 [object Object] 渲染错误！`)
        if (m.overflowX > 16) failures.push(`[${pg.name}] 视口 ${pg.w}px 下出现整页横向挤压溢出 (scrollWidth=${m.scrollW}px)！`)
        if (pg.kind === 'workbench' && m.dashChildren.length > 5) {
          failures.push(`[${pg.name}] 工作台顶层堆叠区块达 ${m.dashChildren.length} 块（上限 5 块），违反极简三段式原则！`)
        }
        if (m.tallTodos.length > 0) {
          failures.push(`[${pg.name}] 发现 ${m.tallTodos.length} 条待办行被异常撑高(>105px): ${JSON.stringify(m.tallTodos[0])}`)
        }
        if (m.misalignedMoney.length > 0) {
          failures.push(`[${pg.name}] 待催回款金额与按钮发生上下掉行错位: ${JSON.stringify(m.misalignedMoney[0])}`)
        }

        xrayLines.push(`## ${pg.name} (${pg.w}x${pg.h})`)
        xrayLines.push(`- 横向溢出: ${m.overflowX}px | 残缺符号: ${m.leakedArrow} | 异常高待办行: ${m.tallTodos.length}`)
        if (m.dashChildren.length) {
          xrayLines.push(`- 工作台顶层区块 (${m.dashChildren.length} 块):`)
          for (const c of m.dashChildren) {
            xrayLines.push(`  * ${c.tag} [y=${c.y}, ${c.w}x${c.h}] "${c.sample}"`)
          }
        } else {
          for (const b of m.blocks) xrayLines.push(`  * ${b}`)
        }
        xrayLines.push('')
      }

      // 截图存档
      const shot = await cdp.send('Page.captureScreenshot', { format: 'png' }, sessionId)
      if (shot?.data) {
        fs.writeFileSync(path.join(shotDir, `${pg.key}.png`), Buffer.from(shot.data, 'base64'))
      }
    }
  } finally {
    cdp.close()
    proc.kill('SIGKILL')
    fs.rmSync(userDataDir, { recursive: true, force: true })
  }

  const xrayPath = path.join(tmpDir, 'ui-xray-summary.txt')
  fs.writeFileSync(xrayPath, xrayLines.join('\n'), 'utf8')

  if (failures.length > 0) {
    console.error('❌ [真机浏览器像素门禁拦截] 发现以下真实渲染缺陷，请立即修复后重测：')
    for (const f of failures) console.error('   - ' + f)
    process.exit(1)
  }

  console.log(`✅ [真机浏览器像素门禁通过] 截图已更新至 .openchamber/screenshots/latest/，布局 X 光摘要已写入 .rvtmp/ui-xray-summary.txt`)
}

main().catch((err) => {
  console.error('❌ [浏览器探针执行异常]', err.message)
  process.exit(1)
})
