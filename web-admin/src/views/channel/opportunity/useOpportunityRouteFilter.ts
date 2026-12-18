import { nextTick } from 'vue'
import type { RouteLocationNormalizedLoaded } from 'vue-router'

/**
 * 从全局搜索 / 看板跳过来时带名称与阶段筛选；侧栏「导入 Excel」进入时自动打开导入抽屉。
 * 从 opportunity/index.vue 机械抽出，判断顺序与行为保持一致。
 */
export const applyRouteFilter = (
  route: RouteLocationNormalizedLoaded,
  queryParams: { name?: string; stage?: string; pageNo: number },
  getList: () => unknown,
  importRef: { value?: { open: () => void } },
  fetch = true
) => {
  let changed = false
  const name = route.query.name
  if (name && String(name) !== queryParams.name) {
    queryParams.name = String(name)
    queryParams.pageNo = 1
    changed = true
  }
  // 看板「商机阶段」点进来带的阶段
  const stage = route.query.stage
  if (stage && String(stage) !== queryParams.stage) {
    queryParams.stage = String(stage)
    queryParams.pageNo = 1
    changed = true
  }
  if (changed && fetch) {
    getList()
  }
  // 侧边栏「导入 Excel」是同一个页面挂在不同路由上（台账明细 › 商机 › 导入 Excel，路径以 /import 结尾），
  // 进来就把导入抽屉打开，不用再点一次
  if (route.path.endsWith('/import') && !route.query.name) {
    nextTick(() => importRef.value?.open())
  }
}
