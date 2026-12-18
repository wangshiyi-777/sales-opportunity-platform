import { ref } from 'vue'
import { OpportunityApi, Opportunity } from '@/api/channel/opportunity'
import { MilestoneTemplateApi, MilestoneTemplate } from '@/api/channel/milestonetemplate'

/** 上次选过的里程碑模板本地键（同一台机器记住上次的选择） */
export const LAST_TEMPLATE_KEY = 'channel_last_milestone_template'

/**
 * 商机转项目：先弹确认框选里程碑模板（幂等，已有项目直接返回）。
 * 从 opportunity/index.vue 机械抽出；弹框渲染留在父组件，这里只负责预选模板与提交。
 */
export const useOpportunityConvert = (deps: {
  message: ReturnType<typeof useMessage>
  getList: () => Promise<void>
}) => {
  const convertVisible = ref(false)
  const convertLoading = ref(false)
  const convertSubmitting = ref(false)
  const convertRow = ref<any>()
  const convertTemplateId = ref<number>()
  const templateOptions = ref<MilestoneTemplate[]>([])

  const convertToProject = async (row: Opportunity) => {
    convertRow.value = row
    convertVisible.value = true
    if (!templateOptions.value.length) {
      convertLoading.value = true
      try {
        templateOptions.value = (await MilestoneTemplateApi.getList()) ?? []
      } finally {
        convertLoading.value = false
      }
    }
    // 默认选中上次用过的模板；没有就选默认模板，再没有就选第一个
    const last = Number(localStorage.getItem(LAST_TEMPLATE_KEY))
    const exists = (id?: number) => id != null && templateOptions.value.some((tpl) => tpl.id === id)
    convertTemplateId.value = exists(last)
      ? last
      : (templateOptions.value.find((tpl) => tpl.isDefault)?.id ?? templateOptions.value[0]?.id)
  }

  /** 确认转换：带上所选模板 */
  const confirmConvert = async () => {
    if (!convertRow.value) return
    convertSubmitting.value = true
    try {
      await OpportunityApi.convertToProject(convertRow.value.id, convertTemplateId.value)
      if (convertTemplateId.value != null) {
        localStorage.setItem(LAST_TEMPLATE_KEY, String(convertTemplateId.value))
      }
      deps.message.success('已转为交付项目')
      convertVisible.value = false
      deps.getList()
    } finally {
      convertSubmitting.value = false
    }
  }

  return {
    convertVisible,
    convertLoading,
    convertSubmitting,
    convertRow,
    convertTemplateId,
    templateOptions,
    convertToProject,
    confirmConvert
  }
}
