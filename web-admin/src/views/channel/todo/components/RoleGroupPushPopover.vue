<template>
  <el-popover placement="bottom-end" trigger="click" width="360" @show="onShow">
    <template #reference>
      <el-button plain class="role-group-push-btn">
        <Icon icon="ep:user" class="mr-5px" /> 按角色推到群
      </el-button>
    </template>

    <div class="role-group-push">
      <div class="role-group-push__head">
        <span class="role-group-push__title">按角色推到群里</span>
        <span class="role-group-push__hint">整组人收同一条摘要，不影响个人推送设置</span>
      </div>

      <div class="role-group-push__row is-block">
        <span class="role-group-push__label">角色</span>
        <el-select v-model="roleCode" size="small" @change="syncForm">
          <el-option
            v-for="(label, code) in ROLE_GROUP_LABELS"
            :key="code"
            :label="label"
            :value="code"
          />
        </el-select>
      </div>

      <div class="role-group-push__row is-block">
        <span class="role-group-push__label">推送到</span>
        <el-radio-group v-model="platform" size="small">
          <el-radio-button v-for="(label, key) in PUSH_PLATFORM_LABELS" :key="key" :value="key">
            {{ label }}
          </el-radio-button>
        </el-radio-group>
      </div>

      <div class="role-group-push__row is-block">
        <span class="role-group-push__label">Webhook 地址</span>
        <el-input
          v-model="webhookUrl"
          size="small"
          clearable
          :placeholder="current?.webhookUrl ? '留空表示不改' : '粘贴群机器人 Webhook 地址'"
        />
        <span v-if="current?.webhookUrl" class="role-group-push__hint">
          已保存：{{ current.webhookUrl }}
        </span>
      </div>

      <div class="role-group-push__row is-block">
        <span class="role-group-push__label">签名密钥</span>
        <el-input v-model="signSecret" size="small" clearable placeholder="可不填；留空表示不改" />
        <span v-if="current?.signSecret" class="role-group-push__hint">
          已配置，不修改请不要动这里
        </span>
      </div>

      <div class="role-group-push__row">
        <span class="role-group-push__label">启用</span>
        <el-switch v-model="enabled" size="small" />
        <span class="role-group-push__status">{{ statusText }}</span>
      </div>

      <div class="role-group-push__foot">
        <el-button
          v-if="current?.id"
          size="small"
          type="danger"
          plain
          :loading="removing"
          @click="remove"
          >删除</el-button
        >
        <span class="role-group-push__spacer"></span>
        <el-button size="small" :disabled="!current?.id" :loading="testing" @click="test"
          >发测试</el-button
        >
        <el-button size="small" type="primary" :loading="saving" @click="save">保存</el-button>
      </div>
    </div>
  </el-popover>
</template>

<script setup lang="ts">
import { ElMessageBox } from 'element-plus'
import {
  PUSH_PLATFORM_LABELS,
  ROLE_GROUP_LABELS,
  RoleGroupApi,
  type PushRoleGroup
} from '@/api/channel/push'

/**
 * 十期 Batch 2：按角色推送群机器人配置浮层。
 *
 * 保存必须带 lockVersion 做乐观锁；后端只回显打码地址（含 "..."），
 * 输入框留空即表示不修改该字段。零 Emoji、零嵌套白卡。
 */
defineOptions({ name: 'RoleGroupPushPopover' })

const message = useMessage()
const roleCode = ref('channel_sales')
const platform = ref('wecom')
const webhookUrl = ref('')
const signSecret = ref('')
const enabled = ref(true)
const groups = ref<PushRoleGroup[]>([])
const loading = ref(false)
const saving = ref(false)
const testing = ref(false)
const removing = ref(false)

const current = computed(() => groups.value.find((item) => item.roleCode === roleCode.value))

const statusText = computed(() => {
  if (loading.value) return '读取中…'
  if (!current.value) return '这个角色还没配'
  if (current.value.lastStatus === 'sent') return '上次推送成功'
  if (current.value.lastStatus === 'failed') return '上次推送失败，请检查地址或密钥'
  return '已配置，未推送过'
})

const syncForm = () => {
  webhookUrl.value = ''
  signSecret.value = ''
  platform.value = current.value?.platform || 'wecom'
  enabled.value = current.value?.enabled ?? true
}

const onShow = async () => {
  loading.value = true
  try {
    groups.value = (await RoleGroupApi.list()) ?? []
  } catch {
    groups.value = []
  } finally {
    loading.value = false
  }
  syncForm()
}

const save = async () => {
  if (!current.value && !webhookUrl.value.trim()) {
    message.warning('请先填 Webhook 地址')
    return
  }
  saving.value = true
  try {
    await RoleGroupApi.save({
      roleCode: roleCode.value,
      platform: platform.value,
      // 留空时回传已有打码值，后端据此保留原配置不修改
      webhookUrl: webhookUrl.value.trim() || current.value?.webhookUrl || '',
      signSecret: signSecret.value.trim() || undefined,
      enabled: enabled.value,
      lockVersion: current.value?.lockVersion ?? 0
    })
    message.success('已保存')
    await onShow()
  } finally {
    saving.value = false
  }
}

const test = async () => {
  if (!current.value?.id) return
  testing.value = true
  try {
    const result = await RoleGroupApi.test(current.value.id)
    message.success(result || '已发送')
    await onShow()
  } finally {
    testing.value = false
  }
}

const remove = async () => {
  if (!current.value?.id) return
  try {
    await ElMessageBox.confirm(
      `删掉后这个角色的群机器人不再收到推送，个人推送设置不受影响。确定删除？`,
      '删除角色群推送',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '再想想' }
    )
  } catch {
    return
  }
  removing.value = true
  try {
    await RoleGroupApi.remove(current.value.id)
    message.success('已删除')
    await onShow()
  } finally {
    removing.value = false
  }
}
</script>

<style scoped>
.role-group-push {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.role-group-push__head {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding-bottom: 8px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.role-group-push__title {
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.role-group-push__row {
  display: flex;
  gap: 8px;
  align-items: center;
}

.role-group-push__row.is-block {
  flex-direction: column;
  align-items: stretch;
  gap: 4px;
}

.role-group-push__label {
  flex: none;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.role-group-push__hint {
  font-size: 12px;
  color: var(--el-text-color-placeholder);
  word-break: break-all;
}

.role-group-push__status {
  flex: 1;
  min-width: 0;
  text-align: right;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.role-group-push__foot {
  display: flex;
  gap: 8px;
  align-items: center;
  padding-top: 8px;
  border-top: 1px solid var(--el-border-color-lighter);
}

.role-group-push__spacer {
  flex: 1;
  min-width: 0;
}
</style>
