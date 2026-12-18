<template>
  <ContentWrap>
    <el-alert
      type="warning"
      :closable="false"
      show-icon
      class="mb-8px"
      title="服务器默认不允许访问外网，中标公告暂未实现自动检索。此页仅支持手工登记，自动检索任务默认停用。"
    />
    <div class="mb-8px flex items-center justify-between">
      <span class="text-13px text-[var(--el-text-color-secondary)]"
        >手工登记公开的中标公告，命中后可关联到商机。</span
      >
      <el-button type="primary" plain v-hasPermi="['channel:opportunity:update']" @click="openForm">
        <Icon icon="ep:plus" class="mr-5px" /> 登记中标公告
      </el-button>
    </div>

    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table v-else v-loading="loading" :data="list" :stripe="true">
      <el-table-column label="发现日期" prop="foundDate" width="120" />
      <el-table-column label="公告标题" min-width="240" show-overflow-tooltip>
        <template #default="{ row }">
          <el-link v-if="safeUrl(row.url)" :href="safeUrl(row.url)!" :underline="false" target="_blank" type="primary">
            {{ row.title }}
          </el-link>
          <span v-else>{{ row.title }}</span>
        </template>
      </el-table-column>
      <el-table-column label="来源" prop="source" width="140" show-overflow-tooltip />
      <el-table-column label="关联商机" min-width="160">
        <template #default="{ row }">{{ row.opportunityName || '—' }}</template>
      </el-table-column>
      <el-table-column label="备注" prop="remark" min-width="160" show-overflow-tooltip />
      <el-table-column label="登记人" width="110">
        <template #default="{ row }">{{ creatorName(row.creator) }}</template>
      </el-table-column>
      <template #empty>
        <el-empty description="还没有中标公告" :image-size="80" />
      </template>
    </el-table>
  </ContentWrap>

  <Drawer v-model="visible" title="登记中标公告" width="480px">
    <el-form :model="form" label-width="90px">
      <el-form-item label="公告标题" required>
        <el-input v-model="form.title" maxlength="500" />
      </el-form-item>
      <el-form-item label="公告链接">
        <el-input v-model="form.url" maxlength="1000" placeholder="http(s)://" />
      </el-form-item>
      <el-form-item label="来源">
        <el-input v-model="form.source" maxlength="100" placeholder="如：中国政府采购网" />
      </el-form-item>
      <el-form-item label="发现日期">
        <el-date-picker
          v-model="form.foundDate"
          type="date"
          value-format="YYYY-MM-DD"
          class="!w-full"
        />
      </el-form-item>
      <el-form-item label="关联商机">
        <OpportunitySelect v-model="form.opportunityId" placeholder="可留空" />
      </el-form-item>
      <el-form-item label="备注">
        <el-input v-model="form.remark" maxlength="500" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { BidNotice, BidNoticeApi } from '@/api/channel/bidnotice'
import OpportunitySelect from '../components/OpportunitySelect.vue'
import { useChannelNames } from '../components/useChannelNames'

defineOptions({ name: 'ChannelBidNotice' })

/** 登记人存的是用户编号，列表里要显示姓名（e2e-full v4 P1-18） */
const { userName, loadUsers } = useChannelNames()
const creatorName = (creator?: string | null) => {
  const id = Number(creator)
  return Number.isInteger(id) && id > 0 ? userName(id) || creator || '—' : creator || '—'
}

/**
 * 只有 http/https 的链接才渲染成可点链接。
 *
 * 四期安全修复：公告链接由用户填写，历史数据里可能已经存了 `javascript:` 之类，
 * 直接绑到 href 会让别人一点就执行脚本（令牌在 localStorage，会被读走）。
 */
const safeUrl = (url?: string | null): string | undefined => {
  if (!url) return undefined
  const lower = url.trim().toLowerCase()
  return lower.startsWith('http://') || lower.startsWith('https://') ? url.trim() : undefined
}

const message = useMessage()
const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const saving = ref(false)
const list = ref<BidNotice[]>([])
const visible = ref(false)
const form = reactive<{
  title: string
  url: string
  source: string
  foundDate: string
  opportunityId?: number
  remark: string
}>({ title: '', url: '', source: '', foundDate: '', opportunityId: undefined, remark: '' })

const today = () => {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

const getList = async () => {
  loading.value = true
  try {
    list.value = await BidNoticeApi.list()
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

const openForm = () => {
  Object.assign(form, {
    title: '',
    url: '',
    source: '',
    foundDate: today(),
    opportunityId: undefined,
    remark: ''
  })
  visible.value = true
}

const submit = async () => {
  if (!form.title.trim()) {
    message.warning('请填写公告标题')
    return
  }
  saving.value = true
  try {
    await BidNoticeApi.create({
      title: form.title.trim(),
      url: form.url || undefined,
      source: form.source || undefined,
      foundDate: form.foundDate || undefined,
      opportunityId: form.opportunityId,
      remark: form.remark || undefined
    })
    message.success('已登记')
    visible.value = false
    await getList()
  } finally {
    saving.value = false
  }
}

onMounted(() => {
  loadUsers()
  getList()
})
</script>
