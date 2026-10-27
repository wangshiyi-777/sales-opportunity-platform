<template>
  <ContentWrap>
    <el-alert
      type="info"
      :closable="false"
      show-icon
      title="Codeup 连接信息在这里填写，不需要改配置文件。令牌只需代码管理的只读权限（读代码库、提交、合并请求、差异），请不要给写权限。"
      class="mb-12px"
    />
    <el-form ref="formRef" v-loading="loading" :model="form" label-width="140px" class="dev-setting">
      <el-divider content-position="left">Codeup 连接</el-divider>
      <el-form-item label="服务接入点域名">
        <el-input v-model="form.domain" placeholder="openapi-rdc.aliyuncs.com" class="!w-420px" />
      </el-form-item>
      <el-form-item label="组织 ID">
        <el-input v-model="form.organizationId" placeholder="中心版必填" class="!w-420px" />
        <div class="dev-setting__hint">在云效组织管理后台 → 基本信息里查看</div>
      </el-form-item>
      <el-form-item label="个人访问令牌">
        <el-input
          v-model="form.token"
          type="password"
          show-password
          placeholder="已保存时显示打码值；提交打码值表示不修改，清空表示删除"
          class="!w-420px"
        />
      </el-form-item>
      <el-form-item>
        <el-button :loading="testing" @click="testConnection">测试连接</el-button>
        <span v-if="lastFullSyncAt" class="dev-setting__hint">上次同步仓库：{{ lastFullSyncAt }}</span>
      </el-form-item>

      <el-divider content-position="left">AI Review</el-divider>
      <el-form-item label="总开关">
        <el-switch v-model="form.reviewEnabled" />
      </el-form-item>
      <el-form-item label="默认分支直接推送也审">
        <el-switch v-model="form.reviewPushEnabled" />
      </el-form-item>
      <el-form-item label="每日 token 上限">
        <el-input-number v-model="form.dailyTokenBudget" :min="0" :controls="false" class="!w-220px" />
      </el-form-item>
      <el-form-item label="默认审查要点">
        <el-input
          v-model="form.defaultReviewRules"
          type="textarea"
          :rows="6"
          class="!w-720px"
          placeholder="如：金额一律 BigDecimal、元、两位小数；所有查询带租户；状态变更走动作接口"
        />
      </el-form-item>

      <el-form-item>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </el-form-item>
    </el-form>
  </ContentWrap>
</template>

<script setup lang="ts">
import { DevSettingApi, type DevSetting } from '@/api/channel/devsetting'
import { ElMessageBox } from 'element-plus'

defineOptions({ name: 'ChannelDevSetting' })

const message = useMessage()
const loading = ref(false)
const saving = ref(false)
const testing = ref(false)
const form = ref<DevSetting>({})
const lastFullSyncAt = ref('')

const load = async () => {
  loading.value = true
  try {
    const data = await DevSettingApi.get()
    form.value = data ?? {}
    lastFullSyncAt.value = data?.lastFullSyncAt ?? ''
  } finally {
    loading.value = false
  }
}

const save = async () => {
  saving.value = true
  try {
    await DevSettingApi.update(form.value)
    message.success('已保存')
    await load()
  } finally {
    saving.value = false
  }
}

const testConnection = async () => {
  if (!form.value.organizationId) {
    message.warning('请先填写组织 ID')
    return
  }
  if (!form.value.token) {
    message.warning('请先填写个人访问令牌')
    return
  }
  testing.value = true
  try {
    // 用页面上刚填的值直接测，不必先保存
    const total = await DevSettingApi.testConnection({
      domain: form.value.domain,
      organizationId: form.value.organizationId,
      token: form.value.token
    })
    await ElMessageBox.alert(`连接成功，能看到 ${total} 个仓库。`, '测试连接', { type: 'success' })
  } catch (error: any) {
    await ElMessageBox.alert(
      `连接失败：${error?.msg ?? error?.message ?? '请检查组织 ID、令牌与网络'}`,
      '测试连接',
      { type: 'error' }
    )
  } finally {
    testing.value = false
  }
}

onMounted(load)
</script>

<style lang="scss" scoped>
.dev-setting {
  max-width: 900px;
}

.dev-setting__hint {
  margin-left: 12px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
