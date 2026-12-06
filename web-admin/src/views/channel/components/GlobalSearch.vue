<template>
  <!-- 顶栏里的搜索入口：点开或按 Ctrl/⌘ K 打开 -->
  <div class="gs-trigger custom-hover" @click.stop="open">
    <Icon icon="ep:search" :color="color" :size="14" />
    <span class="gs-trigger__text">搜商机、客户、渠道、合同…</span>
    <kbd class="gs-trigger__kbd">{{ shortcutLabel }}</kbd>
  </div>

  <ElDialog v-model="visible" width="620px" :show-close="false" append-to-body class="gs-dialog">
    <template #header>
      <div class="gs-head">
        <Icon icon="ep:search" :size="16" />
        <input
          ref="inputRef"
          v-model="keyword"
          class="gs-input"
          placeholder="搜商机、客户、渠道、合同…"
          @keydown.esc="close"
          @keydown.enter="goFirst"
        />
        <kbd class="gs-trigger__kbd">Esc</kbd>
      </div>
    </template>

    <div v-loading="loading" class="gs-body">
      <template v-if="grouped.length">
        <div v-for="group in grouped" :key="group.type" class="gs-group">
          <div class="gs-group__title">{{ group.typeLabel }}</div>
          <div
            v-for="item in group.items"
            :key="item.type + '-' + item.id"
            class="gs-item"
            :class="{ 'gs-item--active': activeKey === item.type + '-' + item.id }"
            @click="go(item)"
            @mouseenter="activeKey = item.type + '-' + item.id"
          >
            <span class="gs-item__title">{{ item.title }}</span>
            <span v-if="item.subtitle" class="gs-item__sub">{{ item.subtitle }}</span>
          </div>
        </div>
      </template>
      <el-empty
        v-else-if="keyword && !loading && !searchFailed"
        description="没搜到，换个词试试"
        :image-size="60"
      />
      <!-- 网络或服务出问题与「没搜到」是两件事：否则用户会以为系统里真的没有 -->
      <div v-else-if="keyword && !loading && searchFailed" class="gs-tip">
        搜索没成功，可能是网络不稳，请再试一次
      </div>
      <div v-else class="gs-tip">输入名称或编号开始搜索</div>
    </div>
  </ElDialog>
</template>

<script setup lang="ts">
import { ChannelSearchApi, ChannelSearchItem } from '@/api/channel/search'
import { Icon } from '@/components/Icon'
import { useRouter } from 'vue-router'

defineOptions({ name: 'ChannelGlobalSearch' })

withDefaults(defineProps<{ color?: string }>(), { color: 'var(--top-header-text-color)' })

const router = useRouter()
const visible = ref(false)
const loading = ref(false)
const keyword = ref('')
const list = ref<ChannelSearchItem[]>([])
const inputRef = ref<HTMLInputElement>()
const activeKey = ref('')
/** 上一次搜索是否失败（网络/服务异常），与「没搜到」分开提示 */
const searchFailed = ref(false)

const isMac = /Mac|iPhone|iPad/.test(navigator.platform || navigator.userAgent)
const shortcutLabel = computed(() => (isMac ? '⌘ K' : 'Ctrl K'))

/** 按类型分组，保持后端返回的顺序 */
const grouped = computed(() => {
  const groups: { type: string; typeLabel: string; items: ChannelSearchItem[] }[] = []
  for (const item of list.value) {
    let group = groups.find((g) => g.type === item.type)
    if (!group) {
      group = { type: item.type, typeLabel: item.typeLabel, items: [] }
      groups.push(group)
    }
    group.items.push(item)
  }
  return groups
})

const flat = computed(() => grouped.value.flatMap((g) => g.items))

let timer: ReturnType<typeof setTimeout> | undefined
/** 四期（W-14）：搜索请求序号，慢的旧响应不能覆盖新关键字的结果 */
let searchSeq = 0
watch(keyword, (value) => {
  activeKey.value = ''
  if (timer) clearTimeout(timer)
  const text = (value || '').trim()
  if (!text) {
    list.value = []
    return
  }
  // 输入时防抖，别每敲一个字打一次接口
  timer = setTimeout(async () => {
    // 四期（W-14）：请求序号。慢的旧响应不能覆盖新关键字的结果
    const seq = ++searchSeq
    loading.value = true
    searchFailed.value = false
    try {
      const data = (await ChannelSearchApi.search(text)) ?? []
      if (seq === searchSeq) list.value = data
    } catch {
      if (seq === searchSeq) {
        list.value = []
        searchFailed.value = true
      }
    } finally {
      if (seq === searchSeq) loading.value = false
    }
  }, 250)
})

const open = () => {
  visible.value = true
  keyword.value = ''
  list.value = []
  searchFailed.value = false
  nextTick(() => inputRef.value?.focus())
}

const close = () => {
  visible.value = false
}

/** 点结果：跳到对应列表页，并把名称作为筛选条件带过去 */
const go = (item: ChannelSearchItem) => {
  close()
  // 合并页的路由会带 ?tab=xxx（比如 /channel/relation?tab=party），
  // router.push 的 path 不解析查询串，得自己拆开
  const [path, search] = item.route.split('?')
  const query: Record<string, string> = { name: item.title }
  if (search) {
    for (const pair of search.split('&')) {
      const [key, value] = pair.split('=')
      if (key) {
        query[key] = decodeURIComponent(value ?? '')
      }
    }
  }
  router.push({ path, query })
}

const goFirst = () => {
  const first = flat.value[0]
  if (first) go(first)
}

/** Ctrl/⌘ K 唤起（在渠道页面上才响应） */
const onKeydown = (event: KeyboardEvent) => {
  if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k') {
    event.preventDefault()
    open()
  }
}

onMounted(() => window.addEventListener('keydown', onKeydown))
onUnmounted(() => {
  window.removeEventListener('keydown', onKeydown)
  if (timer) clearTimeout(timer)
})
</script>

<style scoped>
.gs-trigger {
  display: flex;
  align-items: center;
  gap: 6px;
  height: 30px;
  padding: 0 8px 0 10px;
  border: 1px solid var(--el-border-color);
  border-radius: 6px;
  cursor: pointer;
  min-width: 240px;
}

.gs-trigger__text {
  flex: 1;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.gs-trigger__kbd {
  font-size: 11px;
  color: var(--el-text-color-secondary);
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
  padding: 0 5px;
  line-height: 16px;
}

.gs-head {
  display: flex;
  align-items: center;
  gap: 8px;
}

.gs-input {
  flex: 1;
  border: none;
  outline: none;
  font-size: 15px;
  background: transparent;
  color: var(--el-text-color-primary);
}

.gs-body {
  max-height: 420px;
  overflow-y: auto;
}

.gs-group__title {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  padding: 8px 4px 4px;
}

.gs-item {
  display: flex;
  align-items: baseline;
  gap: 8px;
  padding: 7px 10px;
  border-radius: 6px;
  cursor: pointer;
}

.gs-item--active,
.gs-item:hover {
  background: var(--el-fill-color-light);
}

.gs-item__title {
  font-size: 14px;
  color: var(--el-color-primary);
}

.gs-item__sub {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.gs-tip {
  padding: 24px 0;
  text-align: center;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
</style>
