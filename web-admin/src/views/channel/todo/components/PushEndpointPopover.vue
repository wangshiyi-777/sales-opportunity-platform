<template>
  <el-popover v-if="canEdit" placement="bottom-end" trigger="click" width="330" @show="onShow">
    <template #reference>
      <el-button plain><Icon icon="ep:promotion" class="mr-5px" /> 推到我的群</el-button>
    </template>
    <div class="push-ep">
      <div class="push-ep__row">
        <span class="push-ep__label">推送到</span>
        <el-radio-group v-model="platform" size="small">
          <el-radio-button v-for="(label, key) in PUSH_PLATFORM_LABELS" :key="key" :value="key">
            {{ label }}
          </el-radio-button>
        </el-radio-group>
      </div>

      <div class="push-ep__row is-block">
        <span class="push-ep__label">Webhook 地址</span>
        <el-input
          v-model="webhookUrl"
          size="small"
          clearable
          :placeholder="current?.webhookUrl ? '留空表示不改' : '粘贴群机器人 Webhook 地址'"
        />
        <span v-if="current?.webhookUrl" class="push-ep__hint">已保存：{{ current.webhookUrl }}</span>
      </div>

      <div class="push-ep__row is-block">
        <span class="push-ep__label">加签密钥</span>
        <el-input v-model="signSecret" size="small" clearable placeholder="可不填；留空表示不改" />
        <span v-if="current?.signSecret" class="push-ep__hint">已配置，不修改请不要动这里</span>
      </div>

      <div class="push-ep__foot">
        <span class="push-ep__status">{{ statusText }}</span>
        <el-button size="small" :loading="testing" @click="test">发测试</el-button>
        <el-button size="small" type="primary" :loading="saving" @click="save">保存</el-button>
      </div>
    </div>
  </el-popover>
</template>

<script setup lang="ts">
import { PUSH_PLATFORM_LABELS, PushApi, type PushEndpoint } from '@/api/channel/push'
import { checkPermi } from '@/utils/permission'

/**
 * 十期 Batch 1：本人企微 / 飞书 / 钉钉 Webhook 配置浮层。
 *
 * 保存必须带 lockVersion 做乐观锁；后端只回显打码地址（主机名 + 末尾 4 位），
 * 输入框留空即表示不修改该字段（后端对含 "..." 或空值视为不改）。零 Emoji、零嵌套白卡。
 */
defineOptions({ name: 'PushEndpointPopover' })

const message = useMessage()
const canEdit = computed(() => checkPermi(['channel:task:update']))
const platform = ref<string>('wecom')
const webhookUrl = ref('')
const signSecret = ref('')
const endpoints = ref<PushEndpoint[]>([])
const loading = ref(false)
const saving = ref(false)
const testing = ref(false)

const current = computed(() => endpoints.value.find((item) => item.platform === platform.value))

const statusText = computed(() => {
  if (loading.value) return '读取中…'
  if (!current.value) return '还没配置'
  if (current.value.lastStatus === 'sent') return '上次推送成功'
  if (current.value.lastStatus === 'failed') return '上次推送失败，请检查地址或密钥'
  return '已配置，未推送过'
})

const onShow = async () => {
  if (!canEdit.value) return
  loading.value = true
  try {
    endpoints.value = (await PushApi.mine()) ?? []
  } catch {
    endpoints.value = []
  } finally {
    loading.value = false
  }
  webhookUrl.value = ''
  signSecret.value = ''
}

const save = async () => {
  if (!canEdit.value) return
  if (!current.value && !webhookUrl.value.trim()) {
    message.warning('请先填 Webhook 地址')
    return
  }
  saving.value = true
  try {
    await PushApi.saveMine({
      platform: platform.value,
      webhookUrl: webhookUrl.value.trim() || undefined,
      signSecret: signSecret.value.trim() || undefined,
      enabled: true,
      lockVersion: current.value?.lockVersion ?? 0
    })
    message.success('已保存')
    webhookUrl.value = ''
    signSecret.value = ''
    await onShow()
  } finally {
    saving.value = false
  }
}

const test = async () => {
  if (!canEdit.value) return
  testing.value = true
  try {
    const result = await PushApi.test(platform.value)
    message.success(result || '已发送')
  } finally {
    testing.value = false
  }
}
</script>

<style scoped>
.push-ep {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.push-ep__row {
  display: flex;
  gap: 8px;
  align-items: center;
}

.push-ep__row.is-block {
  flex-direction: column;
  align-items: stretch;
  gap: 4px;
}

.push-ep__label {
  flex: none;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.push-ep__hint {
  font-size: 12px;
  color: var(--el-text-color-placeholder);
}

.push-ep__foot {
  display: flex;
  gap: 8px;
  align-items: center;
  padding-top: 8px;
  border-top: 1px solid var(--el-border-color-lighter);
}

.push-ep__status {
  flex: 1;
  min-width: 0;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
