<template>
  <ContentWrap>
    <div class="mb-8px flex items-center gap-8px">
      <ChannelOpportunitySelect
        v-model="opportunityId"
        placeholder="按商机筛选"
        style="width: 300px"
      />
      <el-button type="primary" @click="getList">查询</el-button>
      <div class="flex-1"></div>
      <el-button type="primary" plain @click="openForm" v-hasPermi="['channel:debt:create']">
        <Icon icon="ep:plus" class="mr-5px" /> 创建分享链接
      </el-button>
    </div>

    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table v-else v-loading="loading" :data="list" :stripe="true">
      <el-table-column label="商机" prop="opportunityName" min-width="180" show-overflow-tooltip />
      <el-table-column label="链接" min-width="220">
        <template #default="{ row }">
          <el-button link type="primary" @click="copy(row.url)">{{ row.url }}</el-button>
        </template>
      </el-table-column>
      <el-table-column label="水印" prop="watermark" min-width="180" show-overflow-tooltip />
      <el-table-column label="过期时间" min-width="170">
        <template #default="{ row }">
          {{ row.expiresTime ? formatDate(row.expiresTime, 'YYYY-MM-DD HH:mm') : '—' }}
          <!-- 过期了但状态还写着「有效」，对方点开是打不开的：说清，别再拿这条链接去发 -->
          <div v-if="expiresIn(row)" class="share-expiry">{{ expiresIn(row) }}</div>
        </template>
      </el-table-column>
      <el-table-column label="查看次数" width="100" align="center">
        <template #default="{ row }">
          <span v-if="Number(row.viewCount) > 0">{{ row.viewCount }}</span>
          <!-- 一次都没被打开过：客户可能没收到或没点，这比「看过几次」更该盯 -->
          <span v-else class="share-never">一次都没打开</span>
        </template>
      </el-table-column>
      <el-table-column label="最近查看" prop="lastViewTime" min-width="180">
        <template #default="{ row }">
          {{ row.lastViewTime || '—' }}
          <!-- 最后一次打开是一周前：对方看过就搁着了，别再等回音，直接问一句 -->
          <div v-if="silentViewDays(row) >= 7" class="share-silent">
            已 {{ silentViewDays(row) }} 天没人再看
          </div>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="110" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.status !== 'active'" size="small" type="info">已撤销</el-tag>
          <el-tag v-else-if="isExpired(row)" size="small" type="danger">已过期</el-tag>
          <el-tag v-else size="small" type="success">有效</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="100" align="center" fixed="right">
        <template #default="{ row }">
          <el-button
            v-if="row.status === 'active'"
            link
            type="danger"
            @click="revoke(row)"
            v-hasPermi="['channel:debt:delete']"
          >
            撤销
          </el-button>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty description="还没有分享链接" :image-size="80" />
      </template>
    </el-table>
  </ContentWrap>

  <Drawer v-model="visible" title="创建分享链接" width="480px">
    <el-form :model="form" label-width="90px">
      <el-form-item label="商机" required>
        <ChannelOpportunitySelect v-model="form.opportunityId" />
      </el-form-item>
      <el-form-item label="过期时间">
        <el-date-picker
          v-model="form.expiresTime"
          type="datetime"
          value-format="x"
          placeholder="默认 7 天，最多 90 天"
          :disabled-date="disabledDate"
          class="!w-full"
        />
        <!-- 常设 7 / 30 / 90 天三个常用档，挑一个就完，不用手动开日历 -->
        <div class="expiry-presets">
          <el-button
            v-for="preset in EXPIRY_PRESETS"
            :key="preset.days"
            link
            size="small"
            :type="presetActive(preset.days) ? 'primary' : 'default'"
            @click="form.expiresTime = Date.now() + preset.days * DAY_MS"
          >
            {{ preset.label }}
          </el-button>
          <span class="expiry-hint">按天算，选完可再精确到时刻</span>
        </div>
      </el-form-item>
      <el-form-item label="水印文字">
        <el-input v-model="form.watermark" maxlength="200" placeholder="留空自动生成" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">创建</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { generateUUID } from '@/utils'
import { ShareLink, ShareLinkApi } from '@/api/channel/sharelink'
import { formatDate } from '@/utils/formatTime'
import { copyPlainText } from '../components/useChannelFormat'
import ChannelOpportunitySelect from '../components/OpportunitySelect.vue'

defineOptions({ name: 'ChannelShareLink' })

const message = useMessage()
const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const saving = ref(false)
/** 本次填写的幂等键：连点只生成一条链接，成功后换新键 */
let shareKey = 'share-' + generateUUID()
const list = ref<ShareLink[]>([])
const opportunityId = ref<number>()
const visible = ref(false)

/**
 * 过期时间默认 7 天；只能选今天到 90 天以内（后端也会再校验一次）。
 * value-format 用 "x"（毫秒时间戳）：后端的 LocalDateTime 反序列化只认时间戳。
 */
const MAX_VALID_DAYS = 90
const DAY_MS = 86400000
const defaultExpires = () => Date.now() + 7 * DAY_MS
/** 常用有效期档位：报价单 7 天、对账单 30 天、长期合作渠道 90 天（后端上限） */
const EXPIRY_PRESETS = [
  { days: 7, label: '7 天' },
  { days: 30, label: '30 天' },
  { days: 90, label: '90 天' }
]
/** 当前选的到期时间是否就是某一档（同一天算命中，便于高亮） */
const presetActive = (days: number) => {
  if (!form.expiresTime) return false
  const diff = Number(form.expiresTime) - Date.now()
  return diff > (days - 1) * DAY_MS && diff <= days * DAY_MS
}
const disabledDate = (date: Date) => {
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return date.getTime() < today.getTime() || date.getTime() > Date.now() + MAX_VALID_DAYS * DAY_MS
}

const form = reactive<{
  opportunityId?: number
  /** 毫秒时间戳（value-format="x"），后端 LocalDateTime 只认时间戳 */
  expiresTime?: number
  watermark: string
}>({ opportunityId: undefined, expiresTime: defaultExpires(), watermark: '' })

/** 过期时间已过：链接实际打不开了，状态列不能还写「有效」 */
const isExpired = (row: { expiresTime?: string | null }) => {
  if (!row.expiresTime) return false
  const time = new Date(row.expiresTime).getTime()
  return Number.isFinite(time) && time < Date.now()
}
/** 有效链接的剩余时间：48 小时内标黄，已过就写「已过期 N 天」 */
// 最近一次被打开距今几天；从没打开过或解析不出返回 0（未打开由「查看次数」那列负责说）
const silentViewDays = (row: { lastViewTime?: string | null }): number => {
  if (!row.lastViewTime) return 0
  const at = new Date(row.lastViewTime).getTime()
  if (!Number.isFinite(at)) return 0
  return Math.max(0, Math.floor((Date.now() - at) / 86_400_000))
}

const expiresIn = (row: { expiresTime?: string | null; status?: string }) => {
  if (!row.expiresTime) return ''
  const time = new Date(row.expiresTime).getTime()
  if (!Number.isFinite(time)) return ''
  const diff = time - Date.now()
  const days = Math.ceil(Math.abs(diff) / 86400000)
  if (diff < 0) return `已过期 ${days} 天`
  if (row.status !== 'active') return ''
  return diff <= 2 * 86400000 ? `还剩 ${days} 天，记得续发` : ''
}

const getList = async () => {
  loading.value = true
  try {
    list.value = await ShareLinkApi.list(opportunityId.value)
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

const openForm = () => {
  // 新开一次创建 = 一条新链接：换新键，避免沿用上一次的
  shareKey = 'share-' + generateUUID()
  Object.assign(form, {
    opportunityId: opportunityId.value,
    expiresTime: defaultExpires(),
    watermark: ''
  })
  visible.value = true
}

const submit = async () => {
  if (!form.opportunityId) {
    message.warning('请选择商机')
    return
  }
  saving.value = true
  try {
    const link = await ShareLinkApi.create({
      opportunityId: form.opportunityId,
      expiresTime: form.expiresTime || null,
      watermark: form.watermark || undefined,
      requestKey: shareKey
    })
    shareKey = 'share-' + generateUUID()
    await copy(link.url)
    message.success('已创建并复制链接')
    visible.value = false
    await getList()
  } finally {
    saving.value = false
  }
}

/** 后端返回的是站内路径，复制时补上当前站点地址，发给外部的人可以直接打开 */
const fullUrl = (url: string) => (url.startsWith('http') ? url : window.location.origin + url)

const copy = async (url: string) => {
  // HTTP 测试站是非安全上下文，navigator.clipboard 不可用：统一走 copyPlainText（含 textarea 降级）
  const ok = await copyPlainText(fullUrl(url))
  if (ok) message.success('链接已复制')
  else message.warning('浏览器不允许复制：' + fullUrl(url))
}

const revoke = async (row: ShareLink) => {
  await message.dangerConfirm('撤销后该链接立即失效，对方将无法再打开查看。', {
    title: '撤销这个分享链接？',
    action: '撤销'
  })
  await ShareLinkApi.revoke(row.id)
  message.success('已撤销')
  await getList()
}

onMounted(getList)
</script>
.share-never { font-size: 12px; color: var(--el-color-warning-dark-2); } .expiry-presets { display:
flex; align-items: center; gap: 4px; flex-wrap: wrap; margin-top: 4px; } .expiry-hint { margin-left:
6px; font-size: 12px; color: var(--el-text-color-secondary); }

<style lang="scss" scoped>
.share-silent {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}
</style>
