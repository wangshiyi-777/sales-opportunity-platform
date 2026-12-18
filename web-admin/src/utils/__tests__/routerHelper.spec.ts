import { describe, expect, it } from 'vitest'
import { getRedirect } from '../routerHelper'
import { LEGACY_LEAF_ROUTES } from '@/router/legacyLeafRoutes'

type Child = {
  path: string
  visible?: boolean
  children?: Child[]
}

/**
 * getRedirect 是菜单重定向的核心纯函数（F-23 空白根因修复点）：
 * 首个子节点若本身是叶子必须 return path，不能返回 undefined。
 */
describe('getRedirect（菜单重定向）', () => {
  it('无子节点时回退到父路径', () => {
    expect(getRedirect('/channel', [])).toBe('/channel')
    // @ts-expect-error 边界：显式传 undefined
    expect(getRedirect('/channel', undefined)).toBe('/channel')
  })

  it('首个子节点是叶子时返回拼接后的路径（不返回 undefined）', () => {
    const children: Child[] = [{ path: 'ledger' }]
    expect(getRedirect('/channel', children as any)).toBe('/channel/ledger')
  })

  it('跳过 visible === false 的隐藏子节点', () => {
    const children: Child[] = [
      { path: 'hidden', visible: false },
      { path: 'visible' }
    ]
    expect(getRedirect('/channel', children as any)).toBe('/channel/visible')
  })

  it('跳过外链子节点', () => {
    const children: Child[] = [{ path: 'https://example.com' }, { path: 'inner' }]
    expect(getRedirect('/channel', children as any)).toBe('/channel/inner')
  })

  it('首个子节点还有下级时递归找到真正的叶子', () => {
    const children: Child[] = [
      {
        path: 'money',
        children: [{ path: 'payable' }]
      }
    ]
    expect(getRedirect('/channel', children as any)).toBe('/channel/money/payable')
  })

  it('全部隐藏时退回第一个子节点', () => {
    const children: Child[] = [{ path: 'a', visible: false }]
    expect(getRedirect('/base', children as any)).toBe('/base/a')
  })

  it('父路径带尾斜杠时正确清理', () => {
    const children: Child[] = [{ path: 'leaf' }]
    expect(getRedirect('/base/', children as any)).toBe('/base/leaf')
  })
})

/**
 * 兼容路由表：旧平铺菜单路径 → 新合并页位置。
 * 这里只校验「映射结构合法、不指向自身死循环、路径唯一」，防止手工维护时打错。
 */
describe('LEGACY_LEAF_ROUTES（兼容旧菜单映射）', () => {
  const entries = Object.entries(LEGACY_LEAF_ROUTES)

  it('映射表非空', () => {
    expect(entries.length).toBeGreaterThan(0)
  })

  it('每个键都是 /channel 开头的绝对路径', () => {
    for (const [from] of entries) {
      expect(from.startsWith('/channel')).toBe(true)
    }
  })

  it('目标都指向 /channel 新位置且不与自身相同', () => {
    for (const [from, to] of entries) {
      expect(to.startsWith('/channel')).toBe(true)
      expect(to).not.toBe(from)
    }
  })

  it('目标可携带 ?tab= 页签但仍以 /channel 路径开头', () => {
    for (const [, to] of entries) {
      const pathOnly = to.split('?')[0]
      expect(pathOnly.startsWith('/channel')).toBe(true)
    }
  })
})
