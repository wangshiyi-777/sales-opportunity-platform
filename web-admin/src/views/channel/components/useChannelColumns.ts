import { ref } from 'vue'

export interface ChannelColumnOption {
  key: string
  label: string
}

/**
 * 列表列显隐：保存被隐藏的列 key，配合模板里的 v-if="!isHidden('xxx')" 使用。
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
  const hidden = ref<string[]>([...defaultHidden])

  const isHidden = (key: string) => hidden.value.includes(key)

  return { hidden, isHidden }
}
