import { defineAsyncComponent } from 'vue'

/**
 * 合并页（一个路由下面用一层页签装若干个原独立页面）的组件加载器。
 *
 * <p>必须用 {@code import.meta.glob} 静态收集：`import(`../${path}.vue`)` 这种带变量的
 * 动态路径 Vite 打不进产物，运行时会加载失败、内容区一片空白。
 *
 * <p>只传目录名（如 `debt`），内部按 `views/channel/<目录>/index.vue` 取；
 * 嵌套目录写全（如 `merged/aisetting`）。
 * 取不到就直接抛错——否则 `defineAsyncComponent(undefined)` 会在 setup 阶段抛异常，
 * 把整个页面（连页签栏一起）搞成空白，排查起来非常费劲。
 */
const PAGES = import.meta.glob('../**/index.vue')

export const loadChannelPage = (dir: string) => {
  const loader = PAGES[`../${dir}/index.vue`]
  if (!loader) {
    throw new Error(`合并页找不到组件：channel/${dir}/index.vue`)
  }
  return defineAsyncComponent(loader as () => Promise<{ default: any }>)
}
