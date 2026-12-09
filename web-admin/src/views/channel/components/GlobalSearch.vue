<template>
  <!-- 顶栏命令台入口：点一下或 Ctrl/⌘ K 打开（快捷键由下级 CommandPalette 监听） -->
  <div
    class="cmd-trigger"
    :class="{ 'is-apple': isApple, 'custom-hover': !isApple }"
    :title="`${shortcutLabel} 打开命令台：搜单据或直接执行动作`"
    @click.stop="onOpen"
  >
    <ChIcon v-if="isApple" name="search" :size="13.5" class="cmd-trigger__ico" />
    <Icon v-else icon="ep:search" :color="color" :size="14" />
    <span class="cmd-trigger__text">搜项目、客户，或执行命令</span>
    <kbd class="cmd-trigger__kbd">{{ shortcutLabel }}</kbd>
  </div>

  <CommandPalette v-model="visible" :actions="commands" @close="onClose" />
</template>

<script setup lang="ts">
import { Icon } from '@/components/Icon'
import { useRouter } from 'vue-router'
import { useAppStore } from '@/store/modules/app'
import { useUiEdition } from '@/hooks/web/useUiEdition'
import { checkPermi } from '@/utils/permission'
import { ReceivableLedgerApi } from '@/api/channel/receivableledger'
import { useAgentContext } from './agent/useAgentContext'
import ChIcon from './ChIcon.vue'
import CommandPalette from './command/CommandPalette.vue'
import { buildChannelCommands, PaletteDeps } from './command/channelCommands'
import { PaletteAction } from './command/useCommandPalette'
import { FOCUS_BOARD_SEARCH } from './command/useCommandPalette'

defineOptions({ name: 'ChannelGlobalSearch' })

withDefaults(defineProps<{ color?: string }>(), { color: 'var(--top-header-text-color)' })

const router = useRouter()
const appStore = useAppStore()
const { isApple } = useUiEdition()
const { openAgent, activeRecord } = useAgentContext()
const visible = ref(false)

const isMac = /Mac|iPhone|iPad/.test(navigator.platform || navigator.userAgent)
const shortcutLabel = computed(() => (isMac ? '⌘ K' : 'Ctrl K'))

/**
 * 命令台真正干活的几件小事。
 *
 * 注意不要在这里 import 业务页面组件：顶栏全站共用，拖一个大页面进来会拖慢每次登录首屏。
 * 「新建项目」走「跳到看板 + action=create」，看板自己识别参数后弹出建单抽屉。
 */
const deps: PaletteDeps = {
  can: (perm) => checkPermi([perm]),
  goBoard: ({ tab, flag, focusSearch }) => {
    router.push({
      path: '/channel/project',
      query: { ...(tab ? { tab } : {}), ...(flag ? { flag } : {}), focus: '1' }
    })
    if (focusSearch) {
      // router.push 是异步的：等看板渲染完再把焦点交给搜索框
      setTimeout(() => window.dispatchEvent(new CustomEvent(FOCUS_BOARD_SEARCH)), 400)
    }
  },
  goRoute: (to) => {
    const [path, search] = to.split('?')
    const query: Record<string, string> = {}
    if (search) {
      for (const pair of search.split('&')) {
        const [key, value] = pair.split('=')
        if (key) query[key] = decodeURIComponent(value ?? '')
      }
    }
    router.push({ path, query })
  },
  createProject: () => {
    router.push({ path: '/channel/project', query: { action: 'create' } })
  },
  openCapture: () => openAgent(),
  toggleTheme: () => appStore.setIsDark(!appStore.isDark),
  copy: async (text) => {
    try {
      await navigator.clipboard.writeText(text)
      return true
    } catch {
      // HTTP 测试站没有 clipboard API：退回临时 textarea + execCommand
      const area = document.createElement('textarea')
      area.value = text
      area.style.position = 'fixed'
      area.style.opacity = '0'
      document.body.appendChild(area)
      area.select()
      try {
        document.execCommand('copy')
        return true
      } catch {
        return false
      } finally {
        document.body.removeChild(area)
      }
    }
  },
  /**
   * 本周催款清单：取逾期最狠的前 5 份合同，逐份生成按单催办话术再拼起来。
   * 金额与渠道名脱敏由后端 chase-draft 算好，这里只做「把几段话接起来」。
   */
  buildWeeklyChaseText: async () => {
    const page = await ReceivableLedgerApi.list({ pageNo: 1, pageSize: 5, focus: 'overdue' })
    const rows = (page?.list ?? []).filter((row) => Number(row.overdue ?? 0) > 0)
    if (!rows.length) return null
    const drafts = await Promise.all(rows.map((row) => ReceivableLedgerApi.chaseDraft(row.contractId).catch(() => null)))
    const sections = drafts
      .map((draft, index) => {
        if (!draft) return ''
        return `${index + 1}. ${draft.opportunityName ?? '未命名项目'}\n${draft.text ?? ''}`
      })
      .filter(Boolean)
    if (!sections.length) return null
    return `本周要催的回款（${sections.length} 单）\n\n${sections.join('\n\n')}`
  }
}

/**
 * E-33：当前页上下文动作。在项目详情里按 ⌘K，先给这一单能做的事，
 * 并标「来源：当前页」；点了跳回该单详情并按动作唤起对应表单（detail.vue 认 ?action）。
 */
const contextCommands = computed<PaletteAction[]>(() => {
  const record = activeRecord.value
  if (!record) return []
  const base = { path: '/channel/project/detail', query: { id: record.id } }
  const label = (text: string) => `${text}（当前页：${record.name ?? record.id}）`
  return [
    {
      key: 'ctx-follow',
      label: label('在这一单记跟进'),
      hint: '打开当前项目的跟进表单',
      icon: 'ep:edit-pen',
      group: '当前页',
      keywords: 'current context followup',
      visible: () => checkPermi(['channel:follow-up:create']),
      run: async () => {
        await router.push({ ...base, query: { ...base.query, tab: 'followup', action: 'followup' } })
      }
    },
    {
      key: 'ctx-receipt',
      label: label('在这单登记到账'),
      hint: '记一笔回款并核销',
      icon: 'ep:money',
      group: '当前页',
      keywords: 'current context receipt',
      visible: () => checkPermi(['channel:receipt:create']),
      run: async () => {
        await router.push({ ...base, query: { ...base.query, tab: 'receipt', action: 'receipt' } })
      }
    },
    {
      key: 'ctx-board',
      label: label('回看板找同渠道的单'),
      hint: '带着这个渠道回项目看板',
      icon: 'ep:grid',
      group: '当前页',
      keywords: 'current context board',
      run: () => deps.goRoute('/channel/project')
    }
  ]
})

const commands = computed<PaletteAction[]>(() => [...contextCommands.value, ...buildChannelCommands(deps)])

const onOpen = () => {
  visible.value = true
}

const onClose = () => {
  visible.value = false
}

onBeforeUnmount(() => {
  visible.value = false
})
</script>

<style scoped>
.cmd-trigger {
  display: flex;
  align-items: center;
  gap: 6px;
  height: 30px;
  min-width: 240px;
  padding: 0 8px 0 10px;
  border: 1px solid var(--el-border-color);
  border-radius: 6px;
  cursor: pointer;
}

.cmd-trigger__text {
  flex: 1;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.cmd-trigger__kbd {
  font-size: 11px;
  color: var(--el-text-color-secondary);
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
  padding: 0 5px;
  line-height: 16px;
}

.cmd-trigger.is-apple {
  gap: 7px;
  min-width: 248px;
  height: 28px;
  padding: 0 7px 0 9px;
  background: var(--ap-bg-subtle);
  border: 0.5px solid var(--ap-line);
  border-radius: var(--ap-r-ctrl, 8px);
  box-shadow: var(--ap-shadow-well);
  transition:
    background-color 0.14s ease,
    border-color 0.14s ease;
}

.cmd-trigger.is-apple:hover {
  background: var(--ap-bg-hover);
  border-color: var(--ap-line-strong);
}

.cmd-trigger__ico {
  color: var(--ap-ink-3);
}

.cmd-trigger.is-apple .cmd-trigger__text {
  font-size: 12.5px;
  color: var(--ap-ink-3);
}

.cmd-trigger.is-apple .cmd-trigger__kbd {
  padding: 0 5px;
  font-family: var(--ap-font-num, inherit);
  font-size: 10.5px;
  font-weight: 500;
  line-height: 16px;
  color: var(--ap-ink-3);
  background: var(--ap-bg-card);
  border: 0.5px solid var(--ap-line-strong);
  border-radius: 5px;
  box-shadow: 0 1px 0 var(--ap-line);
}
</style>
