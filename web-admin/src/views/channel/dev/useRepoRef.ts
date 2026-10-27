/**
 * 仓库当前分支的共享状态：文件 / 提交 / 分支三个页签共用一个分支，切了都跟着变。
 */
import { ref, watch, type Ref } from 'vue'
import { DevRepositoryApi } from '@/api/channel/devrepository'

const cache = new Map<number, Ref<string | undefined>>()
const branchCache = new Map<number, Ref<any[]>>()

export function useRepoRef(repositoryId: Ref<number | undefined>, defaultRef?: Ref<string | null | undefined>) {
  const currentRef = ref<string>()
  const branches = ref<any[]>([])
  const loaded = ref(false)

  const ensure = async () => {
    const id = repositoryId.value
    if (!id) return
    if (!cache.has(id)) cache.set(id, ref<string | undefined>())
    if (!branchCache.has(id)) branchCache.set(id, ref<any[]>([]))
    branches.value = branchCache.get(id)!.value
    if (!loaded.value) {
      const list = (await DevRepositoryApi.branches(id)) ?? []
      branches.value = list
      branchCache.set(id, ref(list))
      currentRef.value =
        defaultRef?.value || list.find((item: any) => item.defaultBranch)?.name || list[0]?.name
      cache.set(id, currentRef)
      loaded.value = true
    } else {
      currentRef.value = cache.get(id)!.value
    }
  }

  watch(
    () => repositoryId.value,
    async (id, old) => {
      if (id && id !== old) {
        loaded.value = false
      }
      await ensure()
    },
    { immediate: true }
  )

  const setRef = (value: string) => {
    currentRef.value = value
    if (repositoryId.value) cache.set(repositoryId.value, currentRef)
  }

  return { currentRef, branches, setRef, reload: async () => { loaded.value = false; await ensure() } }
}
