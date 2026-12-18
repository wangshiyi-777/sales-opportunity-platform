<template>
  <Drawer v-model="visible" :title="'分享 · ' + name" width="560px">
    <div class="share-tip">
      对方打开链接不需要登录，只能看到项目名称、阶段、约定价和水印。有效期默认 7 天、最长 90
      天，随时可撤销。
    </div>
    <el-form :model="form" inline class="share-form">
      <el-form-item label="过期">
        <el-date-picker
          v-model="form.expiresTime"
          type="datetime"
          value-format="x"
          placeholder="默认 7 天，最多 90 天"
          :disabled-date="disabledDate"
          class="!w-190px"
        />
      </el-form-item>
      <el-form-item label="水印">
        <el-input
          v-model="form.watermark"
          maxlength="200"
          placeholder="留空自动生成"
          class="!w-150px"
        />
      </el-form-item>
      <el-form-item>
        <el-button
          type="primary"
          :loading="saving"
          v-hasPermi="['channel:debt:create']"
          @click="create"
        >
          生成并复制
        </el-button>
      </el-form-item>
    </el-form>
    <el-table v-loading="loading" :data="list" size="small">
      <template #empty>
        <el-empty description="还没有分享过" :image-size="50" />
      </template>
      <el-table-column label="链接" min-width="150">
        <template #default="{ row }">
          <el-button link type="primary" :disabled="row.status !== 'active'" @click="copy(row.url)">
            复制链接
          </el-button>
        </template>
      </el-table-column>
      <el-table-column label="过期" min-width="130">
        <template #default="{ row }">{{
          row.expiresTime ? formatDate(row.expiresTime, 'YYYY-MM-DD HH:mm') : '—'
        }}</template>
      </el-table-column>
      <el-table-column label="查看" prop="viewCount" width="60" align="center" />
      <el-table-column label="" width="80" align="center">
        <template #default="{ row }">
          <el-button
            v-if="row.status === 'active'"
            link
            type="danger"
            v-hasPermi="['channel:debt:delete']"
            @click="revoke(row)"
          >
            撤销
          </el-button>
          <span v-else class="share-tip">已撤销</span>
        </template>
      </el-table-column>
    </el-table>
  </Drawer>
</template>

<script setup lang="ts">
import { generateUUID } from '@/utils'
import { ShareLink, ShareLinkApi } from '@/api/channel/sharelink'
import { formatDate } from '@/utils/formatTime'
import { copyPlainText } from '../components/useChannelFormat'

/** 商机详情里的「分享」：为这个项目生成对外链接，看谁看过，随时撤销 */
defineOptions({ name: 'ChannelShareLinkDialog' })

const message = useMessage()
const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const opportunityId = ref<number>()
const name = ref('')
const list = ref<ShareLink[]>([])
const form = reactive<{ expiresTime?: number; watermark: string }>({
  expiresTime: undefined,
  watermark: ''
})

/**
 * 过期时间默认给 7 天；只能选今天到 90 天以内。
 * 注意 value-format 用 "x"（毫秒时间戳）：后端的 LocalDateTime 反序列化只认时间戳，
 * 传 "YYYY-MM-DD HH:mm:ss" 字符串会被解析成 1970-01-01。
 */
const MAX_VALID_DAYS = 90
const DAY_MS = 86400000
const defaultExpires = () => Date.now() + 7 * DAY_MS
const disabledDate = (date: Date) => {
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return date.getTime() < today.getTime() || date.getTime() > Date.now() + MAX_VALID_DAYS * DAY_MS
}

const load = async () => {
  loading.value = true
  try {
    list.value = await ShareLinkApi.list(opportunityId.value)
  } finally {
    loading.value = false
  }
}

/** 本次打开生成的幂等键：连点「创建」只会生成一条链接，成功后换新键 */
let shareKey = 'share-' + generateUUID()

const open = async (id: number, projectName?: string) => {
  opportunityId.value = id
  name.value = projectName || ''
  shareKey = 'share-' + generateUUID()
  Object.assign(form, { expiresTime: defaultExpires(), watermark: '' })
  visible.value = true
  await load()
}
defineExpose({ open })

/** 后端返回站内路径，复制时补上当前站点地址 */
const fullUrl = (url: string) => (url.startsWith('http') ? url : window.location.origin + url)

const copy = async (url: string) => {
  const ok = await copyPlainText(fullUrl(url))
  if (ok) message.success('链接已复制')
  else message.warning('浏览器不允许复制：' + fullUrl(url))
}

const create = async () => {
  saving.value = true
  try {
    const link = await ShareLinkApi.create({
      opportunityId: opportunityId.value!,
      expiresTime: form.expiresTime || null,
      watermark: form.watermark || undefined,
      requestKey: shareKey
    })
    shareKey = 'share-' + generateUUID()
    await copy(link.url)
    await load()
  } finally {
    saving.value = false
  }
}

const revoke = async (row: ShareLink) => {
  await message.dangerConfirm('撤销后该链接立即失效，对方将无法再打开查看。', {
    title: '撤销这个分享链接？',
    action: '撤销'
  })
  await ShareLinkApi.revoke(row.id)
  message.success('已撤销')
  await load()
}
</script>

<style scoped>
.share-tip {
  margin-bottom: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.share-form :deep(.el-form-item) {
  margin-bottom: 8px;
}
</style>
