import { ref, watch } from 'vue'
import { useRoute } from 'vue-router'

export interface ChannelColumnOption {
  key: string
  label: string
}

/** 所有渠道列表默认隐藏的低价值列：内部编号、币种（首期只支持 CNY） */
const GLOBAL_DEFAULT_HIDDEN = ['id', 'currency']
const STORAGE_PREFIX = 'channel-columns:'

/**
 * 列表列显隐：保存被隐藏的列 key，配合模板里的 v-if="!isHidden('xxx')" 使用。
 * 用户的选择按页面路由记在浏览器本地，下次打开保持一致。
 *
 * 用法：
 *   const { hidden, isHidden } = useChannelColumns(['remark', 'createTime'])
 *   const columnOptions: ChannelColumnOption[] = [{ key: 'code', label: '编码' }, ...]
 *   <el-table-column v-if="!isHidden('code')" ... />
 *   <ChannelColumnSetting v-model="hidden" :columns="columnOptions" />
 *
 * @param defaultHidden 默认隐藏的列 key（列较多的页面可隐藏次要列）
 */
export const useChannelColumns = (defaultHidden: string[] = []) => {
  let storageKey = ''
  try {
    storageKey = STORAGE_PREFIX + (useRoute()?.path ?? '')
  } catch {
    storageKey = ''
  }
  const read = (): string[] | null => {
    if (!storageKey) return null
    try {
      const raw = localStorage.getItem(storageKey)
      const parsed = raw ? JSON.parse(raw) : null
      return Array.isArray(parsed) ? parsed.filter((key) => typeof key === 'string') : null
    } catch {
      return null
    }
  }
  const hidden = ref<string[]>(read() ?? [...new Set([...GLOBAL_DEFAULT_HIDDEN, ...defaultHidden])])

  watch(
    hidden,
    (value) => {
      if (!storageKey) return
      try {
        localStorage.setItem(storageKey, JSON.stringify(value))
      } catch {
        // 浏览器禁用本地存储时忽略，只影响下次打开的默认显隐
      }
    },
    { deep: true }
  )

  const isHidden = (key: string) => hidden.value.includes(key)

  return { hidden, isHidden }
}
