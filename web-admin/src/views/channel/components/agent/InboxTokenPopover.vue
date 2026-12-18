<template>
  <el-popover
    placement="bottom-start"
    trigger="click"
    width="330"
    @show="onShow"
    @hide="onHide"
  >
    <template #reference>
      <el-button link size="small" class="inbox-token-btn"> 从手机快捷指令丢进来 </el-button>
    </template>

    <div class="inbox-token">
      <div class="inbox-token__head">
        <span class="inbox-token__title">手机快捷指令</span>
        <span class="inbox-token__hint">在手机上长按分享即可丢进收件箱</span>
      </div>

      <template v-if="issued">
        <div class="inbox-token__block">
          <span class="inbox-token__label">令牌（只显示这一次）</span>
          <div class="inbox-token__code">
            <span class="inbox-token__plain">{{ issued.token }}</span>
            <el-button link size="small" type="primary" @click="copyToken">复制</el-button>
          </div>
          <span class="inbox-token__warn">关掉这里就再也看不到，需要时只能重置</span>
        </div>

        <div class="inbox-token__block">
          <span class="inbox-token__label">用 curl 试一下</span>
          <div class="inbox-token__code is-wrap">
            <span class="inbox-token__curl">{{ issued.curlSample }}</span>
            <el-button link size="small" type="primary" @click="copyCurl">复制</el-button>
          </div>
        </div>

        <div v-if="issued.shortcutSteps?.length" class="inbox-token__block">
          <span class="inbox-token__label">快捷指令怎么设</span>
          <ol class="inbox-token__steps">
            <li v-for="(step, index) in issued.shortcutSteps" :key="index">{{ step }}</li>
          </ol>
        </div>

        <div class="inbox-token__foot">
          <el-button size="small" @click="issued = undefined">收起明文</el-button>
        </div>
      </template>

      <template v-else-if="loading">
        <div class="inbox-token__status">读取中…</div>
      </template>

      <template v-else-if="!view?.exists">
        <div class="inbox-token__status">还没生成令牌。生成后把地址加到手机快捷指令，就能随时丢进来。</div>
        <div class="inbox-token__foot">
          <el-button size="small" type="primary" :loading="issuing" @click="reset(false)">
            生成令牌
          </el-button>
        </div>
      </template>

      <template v-else>
        <div class="inbox-token__block">
          <div class="inbox-token__row">
            <span class="inbox-token__label">令牌</span>
            <span class="inbox-token__value">{{ view.hint || '已生成' }}</span>
          </div>
          <div class="inbox-token__row">
            <span class="inbox-token__label">状态</span>
            <span class="inbox-token__value">{{ view.enabled ? '可用' : '已停用' }}</span>
          </div>
          <div class="inbox-token__row">
            <span class="inbox-token__label">最近使用</span>
            <span class="inbox-token__value">{{ formatDateTime(view.lastUsedTime) }}</span>
          </div>
          <div class="inbox-token__row">
            <span class="inbox-token__label">用过几次</span>
            <span class="inbox-token__value">{{ view.useCount }} 次</span>
          </div>
        </div>

        <div class="inbox-token__foot">
          <el-button size="small" :loading="issuing" @click="reset(true)">重置</el-button>
          <el-button v-if="view.enabled" size="small" :loading="disabling" @click="disable">
            停用
          </el-button>
        </div>
      </template>
    </div>
  </el-popover>
</template>

<script setup lang="ts">
import { ElMessageBox } from 'element-plus'
import {
  InboxTokenApi,
  type InboxTokenIssued,
  type InboxTokenView
} from '@/api/channel/inbox'
import { copyPlainText, formatDateTime } from '../useChannelFormat'

/**
 * 十期 Batch 2：手机快捷指令投递令牌浮层。
 *
 * 触发权在父组件按权限与版本下沉，本组件只负责浮层内部逻辑；
 * 令牌明文只在生成 / 重置当次回传，关掉浮层立即清空内存；
 * 其余时候只显示脱敏 hint 与使用情况。零 Emoji、零嵌套白卡。
 */
defineOptions({ name: 'InboxTokenPopover' })

const message = useMessage()
const loading = ref(false)
const issuing = ref(false)
const disabling = ref(false)
const view = ref<InboxTokenView>()
const issued = ref<InboxTokenIssued>()

const loadView = async () => {
  loading.value = true
  try {
    view.value = await InboxTokenApi.mine()
  } catch {
    view.value = undefined
  } finally {
    loading.value = false
  }
}

const onShow = async () => {
  issued.value = undefined
  await loadView()
}

/** 关掉浮层即清空明文，避免令牌留在内存里被截图或复读到 */
const onHide = () => {
  issued.value = undefined
}

const reset = async (existing: boolean) => {
  if (existing) {
    try {
      await ElMessageBox.confirm(
        '重置后旧令牌立即失效，手机上已设好的快捷指令要重新填一次。确定重置？',
        '重置令牌',
        { type: 'warning', confirmButtonText: '重置', cancelButtonText: '再想想' }
      )
    } catch {
      return
    }
  }
  issuing.value = true
  try {
    issued.value = await InboxTokenApi.reset({ lockVersion: view.value?.lockVersion })
    view.value = {
      exists: true,
      enabled: true,
      hint: issued.value.hint,
      lastUsedTime: view.value?.lastUsedTime,
      useCount: view.value?.useCount ?? 0,
      lockVersion: issued.value.lockVersion
    }
    message.success('已生成新的令牌')
  } finally {
    issuing.value = false
  }
}

const disable = async () => {
  if (!view.value) return
  disabling.value = true
  try {
    await InboxTokenApi.disable({ lockVersion: view.value.lockVersion })
    message.success('已停用')
    await loadView()
  } finally {
    disabling.value = false
  }
}

const copyToken = async () => {
  if (!issued.value) return
  const ok = await copyPlainText(issued.value.token)
  if (ok) message.success('令牌已复制')
  else message.warning('复制失败，请手动选择文字复制')
}

const copyCurl = async () => {
  if (!issued.value) return
  const ok = await copyPlainText(issued.value.curlSample)
  if (ok) message.success('示例已复制')
  else message.warning('复制失败，请手动选择文字复制')
}
</script>

<style scoped>
.inbox-token-btn {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.inbox-token {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.inbox-token__head {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding-bottom: 8px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.inbox-token__title {
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.inbox-token__hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.inbox-token__block {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding-bottom: 8px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.inbox-token__row {
  display: flex;
  gap: 8px;
  align-items: baseline;
  font-size: 12px;
}

.inbox-token__label {
  flex: none;
  min-width: 64px;
  color: var(--el-text-color-secondary);
}

.inbox-token__value {
  flex: 1;
  min-width: 0;
  color: var(--el-text-color-primary);
  font-variant-numeric: tabular-nums;
  word-break: break-all;
}

.inbox-token__code {
  display: flex;
  gap: 8px;
  align-items: center;
}

.inbox-token__code.is-wrap {
  align-items: flex-start;
}

.inbox-token__plain {
  flex: 1;
  min-width: 0;
  padding: 4px 6px;
  font-family: var(--el-font-family-mono, monospace);
  font-size: 12px;
  color: var(--el-text-color-primary);
  word-break: break-all;
  background: var(--el-fill-color-light);
  border-radius: 4px;
}

.inbox-token__curl {
  flex: 1;
  min-width: 0;
  padding: 4px 6px;
  font-family: var(--el-font-family-mono, monospace);
  font-size: 11px;
  line-height: 1.5;
  color: var(--el-text-color-regular);
  word-break: break-all;
  background: var(--el-fill-color-light);
  border-radius: 4px;
}

.inbox-token__warn {
  font-size: 11px;
  color: var(--el-color-warning);
}

.inbox-token__steps {
  margin: 0;
  padding-left: 16px;
  font-size: 12px;
  line-height: 1.7;
  color: var(--el-text-color-regular);
}

.inbox-token__status {
  font-size: 12px;
  line-height: 1.6;
  color: var(--el-text-color-secondary);
}

.inbox-token__foot {
  display: flex;
  gap: 8px;
  justify-content: flex-end;
}
</style>
