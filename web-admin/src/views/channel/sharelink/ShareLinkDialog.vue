<template>
  <Dialog v-model="visible" :title="'分享 · ' + name" width="560px">
    <div class="share-tip">
      对方打开链接不需要登录，只能看到项目名称、阶段、约定价和水印。有效期默认 7 天、最长 90 天，随时可撤销。
    </div>
    <el-form :model="form" inline class="share-form">
      <el-form-item label="过期">
        <el-date-picker
          v-model="form.expiresTime"
          type="datetime"
          value-format="YYYY-MM-DD HH:mm:ss"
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
          row.expiresTime ? String(row.expiresTime).replace('T', ' ').slice(0, 16) : '—'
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
  </Dialog>
</template>

<script setup lang="ts">
import { ShareLink, ShareLinkApi } from '@/api/channel/sharelink'

/** 商机详情里的「分享」：为这个项目生成对外链接，看谁看过，随时撤销 */
defineOptions({ name: 'ChannelShareLinkDialog' })

const message = useMessage()
const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const opportunityId = ref<number>()
const name = ref('')
const list = ref<ShareLink[]>([])
const form = reactive({ expiresTime: '', watermark: '' })

/** 过期时间默认给 7 天；只能选今天到 90 天以内 */
const MAX_VALID_DAYS = 90
const pad = (n: number) => String(n).padStart(2, '0')
const toText = (d: Date) =>
  `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:00`
const defaultExpires = () => {
  const d = new Date()
  d.setDate(d.getDate() + 7)
  return toText(d)
}
const disabledDate = (date: Date) => {
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  const max = new Date()
  max.setDate(max.getDate() + MAX_VALID_DAYS)
  max.setHours(23, 59, 59, 999)
  return date.getTime() < today.getTime() || date.getTime() > max.getTime()
}

const load = async () => {
  loading.value = true
  try {
    list.value = await ShareLinkApi.list(opportunityId.value)
  } finally {
    loading.value = false
  }
}

const open = async (id: number, projectName?: string) => {
  opportunityId.value = id
  name.value = projectName || ''
  Object.assign(form, { expiresTime: defaultExpires(), watermark: '' })
  visible.value = true
  await load()
}
defineExpose({ open })

/** 后端返回站内路径，复制时补上当前站点地址 */
const fullUrl = (url: string) => (url.startsWith('http') ? url : window.location.origin + url)

const copy = async (url: string) => {
  try {
    await navigator.clipboard.writeText(fullUrl(url))
    message.success('链接已复制')
  } catch {
    message.warning('浏览器不允许复制：' + fullUrl(url))
  }
}

const create = async () => {
  saving.value = true
  try {
    const link = await ShareLinkApi.create({
      opportunityId: opportunityId.value!,
      expiresTime: form.expiresTime || null,
      watermark: form.watermark || undefined
    })
    await copy(link.url)
    await load()
  } finally {
    saving.value = false
  }
}

const revoke = async (row: ShareLink) => {
  await message.confirm('撤销后该链接立即失效，确定撤销？')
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
