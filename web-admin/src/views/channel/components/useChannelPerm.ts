import { checkPermi, checkRole } from '@/utils/permission'

/**
 * 三期：七大原子能力包（前端）。
 *
 * 依据 docs/product/三期精细化权限矩阵与移动端工作台升级方案.md §1.2。
 *
 * **铁律**：不要再用 `isFinance ? A : isPm ? B : C` 这种互斥判断。
 * 一人多职时，所有能力取并集，每个能力分别决定各自那部分 UI 是否出现。
 */
export const useChannelPerm = () => ({
  /** 内部底账：底价、约定价、电信欠款、平账审批、内部日薪 */
  capSecret: computed(() => checkPermi(['channel:finance:secret'])),
  /** 售前与渠道：客户预算、对外报价、商机跟进、拿单作战卡、渠道名与联系人 */
  capPresales: computed(() => checkPermi(['channel:finance:presales'])),
  /** 最终客户联系方式：仅最终客户的对接人姓名/电话（不含渠道商） */
  capCustomerContact: computed(() => checkPermi(['channel:customer-contact:view'])),
  /** 本方合同与回款 */
  capContractView: computed(() => checkPermi(['channel:finance:contract'])),
  /** 财务经办：指令池、开票、核销、应付、合同归档 */
  capFinanceOps: computed(() => checkPermi(['channel:invoice:create', 'channel:receipt:confirm'])),
  /** 交付管理：立项、排里程碑、派单、变更评估 */
  capDeliveryManage: computed(() => checkPermi(['channel:project:update', 'channel:acceptance:create'])),
  /** 交付执行：本人事项流转、现场验收、现场反馈 */
  capDeliveryExec: computed(() =>
    checkPermi(['channel:delivery-item:update-status', 'channel:delivery-item:update'])
  ),
  /** 研发代码：仓库、提交、AI 审查 */
  capDevCode: computed(() => checkPermi(['channel:project-dev:query'])),

  // ===== 兼容一期/二期的旧命名（逐步替换，不在新增代码里使用） =====
  canSecret: computed(() => checkPermi(['channel:finance:secret'])),
  canPresales: computed(() => checkPermi(['channel:finance:presales'])),
  canContract: computed(() => checkPermi(['channel:finance:contract'])),
  canCostAccounting: computed(() => checkPermi(['channel:finance:cost-accounting'])),
  isFinance: computed(() => checkRole(['channel_finance'])),
  isProjectManager: computed(() => checkRole(['channel_pm'])),
  isDeveloper: computed(() => checkRole(['channel_dev'])),
  isSales: computed(() => checkRole(['channel_sales'])),
  isSalesManager: computed(() => checkRole(['channel_sales_mgr'])),
  isImplementer: computed(() => checkRole(['channel_impl']))
})

/** 视角分组：一人多职时用来在顶栏做「视角胶囊」 */
export type ChannelLens = 'all' | 'sales' | 'delivery' | 'finance'

export interface LensOption {
  key: ChannelLens
  label: string
}

/**
 * 计算当前登录人可用的视角。
 *
 * 只有 ≥2 个职能组时才返回多个（单职能员工不渲染胶囊，避免噪音）。
 */
export const useChannelLenses = () => {
  const perm = useChannelPerm()
  const activeLens = ref<ChannelLens>('all')

  const options = computed<LensOption[]>(() => {
    const list: LensOption[] = []
    if (perm.capPresales.value) list.push({ key: 'sales', label: '跑单' })
    if (perm.capDeliveryManage.value || perm.capDeliveryExec.value || perm.capDevCode.value) {
      list.push({ key: 'delivery', label: '交付' })
    }
    if (perm.capFinanceOps.value || perm.capSecret.value) list.push({ key: 'finance', label: '核账' })
    // 只有一职能时不显示「全部」以外的切换；多职能时补一个「全部」
    if (list.length >= 2) {
      return [{ key: 'all', label: '全部' }, ...list]
    }
    return []
  })

  const showLensBar = computed(() => options.value.length >= 2)

  /** 当前视角下是否显示某职能区块 */
  const inLens = (key: ChannelLens) => activeLens.value === 'all' || activeLens.value === key

  return { options, showLensBar, activeLens, inLens }
}
