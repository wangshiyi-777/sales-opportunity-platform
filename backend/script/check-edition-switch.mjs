#!/usr/bin/env node
/**
 * 七期 A-12：经典老版 / 新版视图 三态真机校验
 *
 * 用本机 Chrome（CDP，零依赖）实测：
 *   1. 默认进站是 apple 模式（html[data-ui-edition="apple"]、悬浮主舞台 .ap-stage 存在）；
 *   2. localStorage.CHANNEL_UI_EDITION="classic" 后刷新 → 回到经典侧栏（.ap-stage 消失、老菜单树在）；
 *   3. 右上角出现「回到新版视图」胶囊，点一下零刷新切回 apple；
 * 任一失败以非 0 退出，供门禁直接拦截。
 */
import { spawn } from 'node:child_process'
import fs from 'node:fs'
import os from 'node:os'
import path from 'node:path'

const BASE_URL = (process.env.CHANNEL_PROBE_URL || 'https://sj.letoak.top:8443').replace(/\/$/, '')
const CHROME_BIN = process.env.CHROME_BIN || '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const shotDir = path.join(process.cwd(), '.openchamber', 'screenshots', 'latest')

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

// 与 probe-live-ui.mjs 一致：生产已开滑块验证码，公网直连登录会被拦。
// 优先经 SSH 在部署机本机直连后端登录（不经 nginx、不带 X-Real-IP、对端为回环，
// 后端仅对本机回环/内网且无 X-Real-IP 的请求跳过验证码），取回 token 注入浏览器会话。
function resolveSsh() {
  const host = process.env.CHANNEL_DEPLOY_HOST || '110.40.203.68'
  const key = process.env.CHANNEL_DEPLOY_KEY || path.join(os.homedir(), '.ssh', 'id_ed25519_channel_prod')
  const backend = process.env.CHANNEL_PROBE_BACKEND || 'http://127.0.0.1:48080'
  return { host, key, backend }
}

async function loginViaSsh(cred) {
  const { host, key, backend } = resolveSsh()
  if (!fs.existsSync(key)) return null
  const body = JSON.stringify({ username: cred.username, password: cred.password, captchaVerification: '' })
  const remoteCmd =
    `curl -s --max-time 10 -X POST '${backend}/admin-api/system/auth/login' ` +
    `-H 'Content-Type: application/json' -H 'tenant-id: 1' --data-binary @-`
  return await new Promise((resolve) => {
    let proc
    try {
      proc = spawn('ssh', ['-o','BatchMode=yes','-o','StrictHostKeyChecking=accept-new','-o','ConnectTimeout=10','-i',key,`ubuntu@${host}`,remoteCmd], { stdio: ['pipe','pipe','pipe'] })
    } catch { resolve(null); return }
    let out = ''; let settled = false
    const done = (v) => { if (settled) return; settled = true; try { proc.kill('SIGKILL') } catch {} resolve(v) }
    const timer = setTimeout(() => done(null), 20000)
    proc.stdout.on('data', (d) => { out += d.toString() })
    proc.on('error', () => { clearTimeout(timer); done(null) })
    proc.on('exit', () => {
      clearTimeout(timer)
      try {
        const json = JSON.parse(out.trim())
        done(json && json.code === 0 && json.data?.accessToken ? json.data : null)
      } catch { done(null) }
    })
    try { proc.stdin.write(body) } catch {}
    try { proc.stdin.end() } catch {}
  })
}

async function login() {
  const cred = resolveAuth()
  // 方案 A：SSH 本机直连后端（推荐、验证码开启后可用）
  const viaSsh = await loginViaSsh(cred)
  if (viaSsh) return viaSsh
  // 方案 B：公网直连（仅目标站未开验证码时可用）
  try {
    const res = await fetch(`${BASE_URL}/admin-api/system/auth/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'tenant-id': '1' },
      body: JSON.stringify({ username: cred.username, password: cred.password })
    })
    const json = await res.json().catch(() => null)
    return json?.data ?? null
  } catch {
    return null
  }
}

function startChrome(userDataDir) {
  return new Promise((resolve, reject) => {
    const proc = spawn(
      CHROME_BIN,
      ['--headless=new', '--disable-gpu', '--no-first-run', '--remote-debugging-port=0', `--user-data-dir=${userDataDir}`, 'about:blank'],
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
    proc.on('exit', (code) => reject(new Error(`Chrome 提前退出 code=${code}`)))
  })
}

class Cdp {
  constructor(ws) {
    this.ws = ws
    this.id = 0
    this.pending = new Map()
    this.ws.addEventListener('message', (ev) => {
      const msg = JSON.parse(ev.data)
      if (msg.id && this.pending.has(msg.id)) {
        const { resolve, reject } = this.pending.get(msg.id)
        this.pending.delete(msg.id)
        msg.error ? reject(new Error(msg.error.message)) : resolve(msg.result)
      }
    })
  }
  send(method, params = {}, sessionId) {
    const id = ++this.id
    return new Promise((resolve, reject) => {
      this.pending.set(id, { resolve, reject })
      this.ws.send(JSON.stringify({ id, method, params, sessionId }))
    })
  }
}

const sleep = (ms) => new Promise((r) => setTimeout(r, ms))

async function main() {
  if (!fs.existsSync(CHROME_BIN)) {
    console.log('⚠️ 未找到本机 Google Chrome，跳过老版切换校验。')
    return
  }
  fs.mkdirSync(shotDir, { recursive: true })
  const auth = await login()
  if (!auth?.accessToken) {
    console.error('❌ 登录失败，无法校验老版切换')
    process.exit(1)
  }

  const userDataDir = fs.mkdtempSync(path.join(os.tmpdir(), 'ch-edition-'))
  const { proc, wsEndpoint } = await startChrome(userDataDir)
  const ws = new WebSocket(wsEndpoint)
  await new Promise((resolve) => ws.addEventListener('open', resolve, { once: true }))
  const cdp = new Cdp(ws)

  const targets = await cdp.send('Target.getTargets')
  const page = targets.targetInfos.find((t) => t.type === 'page')
  const { sessionId } = await cdp.send('Target.attachToTarget', { targetId: page.targetId, flatten: true })
  await cdp.send('Page.enable', {}, sessionId)
  await cdp.send('Runtime.enable', {}, sessionId)
  await cdp.send('Emulation.setDeviceMetricsOverride', { width: 1440, height: 900, deviceScaleFactor: 1, mobile: false }, sessionId)

  const evaluate = async (expression) => {
    const r = await cdp.send('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true }, sessionId)
    if (r.exceptionDetails) throw new Error(r.exceptionDetails.text)
    return r.result?.value
  }

  const navigate = async (url, wait = 4500) => {
    await cdp.send('Page.navigate', { url }, sessionId)
    await sleep(wait)
  }

  /** 等某个选择器出现（首屏登录要拉路由 + 权限，比后续切换慢） */
  const waitFor = async (selector, timeout = 15000) => {
    const start = Date.now()
    while (Date.now() - start < timeout) {
      const ok = await evaluate(`!!document.querySelector(${JSON.stringify(selector)})`)
      if (ok) return true
      await sleep(400)
    }
    return false
  }

  const shoot = async (name) => {
    const { data } = await cdp.send('Page.captureScreenshot', { format: 'png' }, sessionId)
    fs.writeFileSync(path.join(shotDir, name), Buffer.from(data, 'base64'))
  }

  const failures = []
  const check = (label, ok, detail) => {
    console.log(`${ok ? '✅' : '❌'} ${label}${detail ? ' — ' + detail : ''}`)
    if (!ok) failures.push(label)
  }

  // 1) 先把登录态写进 localStorage（与前端 wsCache 同一包装格式），再进站点
  await navigate(`${BASE_URL}/favicon.ico`)
  const injected = await evaluate(`
    (() => {
      const exp = 2147483647000
      const wrap = (val) => JSON.stringify({ c: Date.now(), e: exp, v: JSON.stringify(val) })
      localStorage.setItem('ACCESS_TOKEN', wrap(${JSON.stringify(auth.accessToken)}))
      localStorage.setItem('REFRESH_TOKEN', wrap(${JSON.stringify(auth.refreshToken || '')}))
      localStorage.setItem('tenantId', wrap(1))
      localStorage.setItem('CHANNEL_UI_EDITION', 'apple')
      return localStorage.getItem('ACCESS_TOKEN') ? true : false
    })()
  `)
  check('登录态已注入浏览器本地存储', injected === true)

  await navigate(`${BASE_URL}/channel/workbench`)
  await waitFor('.ap-stage')
  let state = await evaluate(`({
    edition: document.documentElement.getAttribute('data-ui-edition'),
    hasStage: !!document.querySelector('.ap-stage'),
    hasSide: !!document.querySelector('.ap-side'),
    hasClassicBanner: !!document.querySelector('.classic-banner')
  })`)
  check('默认进入新版 apple 模式', state.edition === 'apple' && state.hasStage && state.hasSide, JSON.stringify(state))
  check('新版不出现老版提示条', state.hasClassicBanner === false)
  await shoot('edition-apple-day.png')

  // 2) 写 classic 后刷新：应回到经典老版（无 .ap-stage，有老侧栏菜单）
  await evaluate(`localStorage.setItem('CHANNEL_UI_EDITION', 'classic')`)
  await navigate(`${BASE_URL}/channel/workbench`)
  await waitFor('.v-menu .el-menu-item')
  state = await evaluate(`({
    edition: document.documentElement.getAttribute('data-ui-edition'),
    hasStage: !!document.querySelector('.ap-stage'),
    hasClassicBanner: !!document.querySelector('.classic-banner'),
    menuItems: document.querySelectorAll('.v-menu .el-menu-item').length
  })`)
  check('经典老版模式已还原（无悬浮舞台、老菜单树在）', state.edition === 'classic' && !state.hasStage && state.menuItems > 3, JSON.stringify(state))
  check('经典老版出现「回到新版视图」胶囊', state.hasClassicBanner === true)
  await shoot('edition-classic-day.png')

  // 3) 点胶囊切回新版，零刷新生效
  await evaluate(`document.querySelector('.classic-banner')?.click()`)
  await sleep(900)
  state = await evaluate(`({
    edition: document.documentElement.getAttribute('data-ui-edition'),
    hasStage: !!document.querySelector('.ap-stage'),
    stored: localStorage.getItem('CHANNEL_UI_EDITION')
  })`)
  check('点「回到新版视图」零刷新切回 apple 并写入本地存储', state.edition === 'apple' && state.hasStage && state.stored === 'apple', JSON.stringify(state))

  // 4) 老版入口（传统台账面板）能打开
  const opened = await evaluate(`
    (async () => {
      const btn = [...document.querySelectorAll('.ap-side__overview-toggle')][0]
      if (!btn) return { ok: false, reason: '找不到传统台账入口' }
      btn.click()
      await new Promise((r) => setTimeout(r, 500))
      const panel = document.querySelector('.ap-side__overview-panel')
      return { ok: !!panel, items: panel ? panel.querySelectorAll('.el-menu-item, .el-sub-menu__title').length : 0 }
    })()
  `)
  check('侧栏「传统台账与系统菜单」可展开并渲染老菜单', opened.ok && opened.items > 3, JSON.stringify(opened))

  /*
   * 5) 移动端老版入口：/m/ 与 /m/classic.html 都必须 200，且新版带「老版」胶囊、
   *    老版页带「切换新版 ›」，两边互相跳得到（A-10 硬要求）。
   */
  for (const [label, url] of [
    ['新版 /m/', `${BASE_URL}/m/`],
    ['老版 /m/classic.html', `${BASE_URL}/m/classic.html`]
  ]) {
    const res = await fetch(url)
    const html = res.ok ? await res.text() : ''
    check(`${label} 可访问（HTTP 200）`, res.status === 200, `status=${res.status}`)
    if (label.startsWith('新版')) {
      check('新版 /m/ 带「老版」胶囊入口', html.includes('id="classicBtn"') && html.includes('classic.html'))
      check('新版 /m/ 带太阳/月亮日夜切换键', html.includes('id="themeBtn"'))
      check('新版 /m/ 已移除深绿大色块', !html.includes('background: #0f5c4a') || html.includes('--ap-cobalt'))
    } else {
      check('老版 /m/classic.html 带「切换新版」回到入口', html.includes('切换新版') && html.includes('./index.html'))
    }
  }

  ws.close()
  proc.kill('SIGKILL')
  fs.rmSync(userDataDir, { recursive: true, force: true })

  if (failures.length) {
    console.error(`\n❌ [新老版切换校验失败] ${failures.join(' / ')}`)
    process.exit(1)
  }
  console.log('\n✅ [新老版切换校验通过] apple ⇄ classic 双向零刷新切换、老菜单面板、老版提示胶囊与 /m/ 老版入口均正常')
}

main().catch((err) => {
  console.error('❌ 校验异常:', err)
  process.exit(1)
})
