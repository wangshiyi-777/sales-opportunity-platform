import { describe, expect, it } from 'vitest'
import { generateRoute } from '../routerHelper'

const menu = (id: number, parentId: number, path: string, component: string | null, children?: any[]) =>
  ({ id, parentId, path, component, name: path, visible: true, children }) as any

/** 收集整棵生成路由的 name，用来断言全局唯一 */
const collectNames = (routes: any[], out: string[] = []) => {
  for (const r of routes) {
    if (r.name) out.push(r.name)
    if (r.children) collectNames(r.children, out)
  }
  return out
}

describe('generateRoute 嵌套目录 redirect 与路由名唯一', () => {
  const tree = [
    menu(6735, 0, '/channel', null, [
      menu(7005, 6735, 'ledger-detail', 'Layout', [
        menu(6987, 7005, 'deal', '', [menu(6758, 6987, 'opportunity', 'channel/merged/deal/index')])
      ]),
      menu(7004, 6735, 'sys', null, [
        menu(1, 7004, 'system', null, [
          menu(108, 1, 'log', '', [
            menu(500, 108, 'operate-log', 'system/operatelog/index'),
            menu(501, 108, 'login-log', 'system/loginlog/index')
          ])
        ]),
        menu(2, 7004, 'infra', null, [
          menu(1083, 2, 'log', null, [menu(1084, 1083, 'api-access-log', 'infra/apiAccessLog/index')])
        ])
      ])
    ])
  ]

  it('非顶级目录的 redirect 带上完整父路径，不丢 /channel', () => {
    const [root] = generateRoute(tree)
    const ledger = root.children!.find((r: any) => r.path === 'ledger-detail') as any
    expect(ledger.redirect).toBe('/channel/ledger-detail/deal/opportunity')
    expect(root.redirect).toBe('/channel/ledger-detail/deal/opportunity')
  })

  it('不同目录下同名 path（两个 log）生成的路由名不重复', () => {
    const names = collectNames(generateRoute(tree))
    expect(new Set(names).size).toBe(names.length)
  })
})
