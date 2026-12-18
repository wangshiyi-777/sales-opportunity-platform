import type { Ref } from 'vue'
import type { ExcelImportResult } from '@/api/channel/import'
import { formatMoneyExact } from '../components/useChannelFormat'
import { useAgentContext } from '../components/agent/useAgentContext'

/**
 * 导入后交给助手：带上本次导入的具体事实，逐个追问处理方式。
 * 从 ExcelImportDialog.vue 机械抽出；visible 由调用方传入（关闭抽屉后再拉起助手）。
 */
export const useExcelImportAgent = (
  result: Ref<ExcelImportResult | undefined>,
  warningCount: Ref<number>,
  visible: Ref<boolean>
) => {
  const { openAgent } = useAgentContext()

  const summarizeWithAgent = () => {
    const r = result.value
    if (!r) return
    const facts: string[] = [
      `我刚导入了一份 Excel：新建 ${r.created} 个、更新 ${r.updated} 个、无变化 ${r.unchanged} 个、跳过 ${r.skipped} 个${
        r.failed ? `、失败 ${r.failed} 个` : ''
      }。`
    ]
    if (r.debtBefore && r.debtAfter) {
      facts.push(
        `电信还欠 导入前 ${formatMoneyExact(r.debtBefore.outstanding)} → 导入后 ${formatMoneyExact(
          r.debtAfter.outstanding)}。`
      )
    }
    const missing = (r.missingProjects ?? []).map((item) => item.name).slice(0, 10)
    if (missing.length) {
      facts.push(`缺价格的项目有：${missing.join('、')}。`)
    }
    const warn = warningCount.value
    if (warn) facts.push(`有 ${warn} 行警告需要确认。`)
    if (r.doubtfulCount) facts.push(`备注存疑 ${r.doubtfulCount} 条。`)
    if (r.clueCount) facts.push(`待确认线索 ${r.clueCount} 条。`)
    if (r.unknownDateCount) facts.push(`日期未知 ${r.unknownDateCount} 笔。`)
    facts.push('请总结这次变化，并逐个问我缺价格的项目和警告怎么处理；我可以说「先不管」跳过。')
    visible.value = false
    openAgent(facts.join(''))
  }

  return { summarizeWithAgent }
}
