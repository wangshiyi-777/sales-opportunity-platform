import router from '@/router'

/**
 * 打开「项目详情」整页。
 *
 * 取代旧的「商机详情」抽屉：一个对象只留一个详情，各列表页一律跳详情页，
 * 不再出现「首页点开是旧抽屉、项目页点开是新详情页」两套并存。
 *
 * @param id    商机编号
 * @param extra 直接落到某个页签 / 直接弹某个表单（旧抽屉 open(row, tab, action) 的能力）
 */
export const openProjectDetail = (
  id?: number | string | null,
  extra?: { tab?: string; action?: 'followup' | 'receipt' }
) => {
  const opportunityId = Number(id)
  if (!opportunityId) return
  router.push({
    path: '/channel/project/detail',
    query: {
      id: String(opportunityId),
      ...(extra?.tab ? { tab: extra.tab } : {}),
      ...(extra?.action ? { action: extra.action } : {})
    }
  })
}
