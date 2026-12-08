<template>
  <ContentWrap>
    <div class="mb-10px">
      <b class="text-15px">导入与备份</b>
      <span class="ib-hint ml-8px">
        系统是主账本，Excel 是备份：Excel 只做一次全量迁移，之后每周日自动导一份全量 Excel 兜底。
      </span>
    </div>

    <!-- 一次性迁移 -->
    <el-card shadow="never" class="mb-12px">
      <template #header>
        <div class="flex items-center justify-between">
          <b>一次性 Excel 迁移</b>
          <div class="flex items-center gap-8px">
            <el-tag v-if="reconcile?.balanced" type="success" size="small">已对平</el-tag>
            <el-tag v-else-if="reconcile?.batch" type="warning" size="small"
              >还有 {{ diffRowCount }} 个渠道有差额</el-tag
            >
            <el-tag v-else type="info" size="small">还没导入过</el-tag>
            <el-button type="primary" size="small" @click="goImport">
              <Icon icon="ep:upload" class="mr-4px" /> 导入 Excel
            </el-button>
          </div>
        </div>
      </template>

      <div class="mb-10px text-13px text-[var(--ap-ink-3,var(--el-text-color-secondary))]">
        <div>1. 点右上「导入 Excel」最后导一次全量（预览、校验、备注里取日期）。</div>
        <div>2. 看下面的对比表：合同额、已收、还欠三项按渠道对上（差额为 0）才算迁移完成。</div>
        <div>3. 缺价格的项目在这一步补齐；确认后就不再用反复导入。</div>
      </div>

      <div v-if="reconcile?.batch" class="mb-8px text-13px">
        对比基准：<b>{{ reconcile.batch.fileName }}</b>
        <span class="ib-hint ml-8px">
          {{ formatDateTime(reconcile.batch.appliedTime) }}
        </span>
      </div>
      <div v-if="reconcile?.batch && !reconcile.batch.excelTotals" class="ib-note is-warn">
        <ChBadge tone="amber" icon="alert" dense>缺对照</ChBadge>
        <span>这次导入没有记下 Excel 侧的合计（升级前导的）；再导一次全量，就能看到 Excel 合计与系统合计的对比。</span>
      </div>
      <div v-if="!reconcile?.batch" class="ib-note">
        <ChBadge tone="neutral" icon="dot" dense>还没导入</ChBadge>
        <span>还没有成功导入过：先做一次全量导入，这里才有对比基准。</span>
      </div>

      <el-table v-if="reconcile?.batch" v-loading="loading" :data="reconcile.rows"  class="mt-8px">
        <el-table-column label="渠道" min-width="150">
          <template #default="{ row }">{{ row.channel }}</template>
        </el-table-column>
        <el-table-column label="合同额（Excel / 系统 / 差）" min-width="230" align="right">
          <template #default="{ row }">
            {{ cell(row, 'contract') }}
          </template>
        </el-table-column>
        <el-table-column label="已收（Excel / 系统 / 差）" min-width="230" align="right">
          <template #default="{ row }">
            {{ cell(row, 'received') }}
          </template>
        </el-table-column>
        <el-table-column label="还欠（Excel / 系统 / 差）" min-width="230" align="right">
          <template #default="{ row }">
            {{ cell(row, 'owed') }}
          </template>
        </el-table-column>
        <el-table-column label="结果" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="row.balanced ? 'success' : 'danger'" size="small">
              {{ row.balanced ? '对平' : '有差额' }}
            </el-tag>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="两侧都没有数据" :image-size="80" />
        </template>
      </el-table>
    </el-card>

    <!-- 定期导出备份 -->
    <el-card shadow="never">
      <template #header>
        <div class="flex items-center justify-between">
          <div>
            <b>定期导出备份</b>
            <span class="ml-8px text-12px text-[var(--ap-ink-3,var(--el-text-color-secondary))] dark:text-[var(--el-text-color-secondary)]">
              每周日凌晨自动导一份；服务器只留最近 8 份
            </span>
          </div>
          <el-button type="primary" plain :loading="exporting" @click="handleExport">
            <Icon icon="ep:download" class="mr-5px" /> 立即导一份
          </el-button>
        </div>
      </template>

      <el-table v-loading="loading" :data="files" >
        <el-table-column label="文件名" min-width="280" show-overflow-tooltip>
          <template #default="{ row }">
            <span>{{ row.name }}</span>
            <el-tag v-if="row.name === files[0]?.name" size="small" type="success" class="ml-6px">最新</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="大小" width="110" align="right">
          <template #default="{ row }">{{ formatSize(row.size) }}</template>
        </el-table-column>
        <el-table-column label="导出时间" width="200" align="center">
          <template #default="{ row }">
            <div>{{ formatTime(row.time) }}</div>
            <!-- 备份太久没更新，签子上的数只是几天前的：下载前先说清 -->
            <div v-if="ageHint(row.time)" class="backup-age">{{ ageHint(row.time) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100" align="center" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="handleDownload(row.name)">下载</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="还没有备份，点右上角「立即导一份」" :image-size="80" />
        </template>
      </el-table>
    </el-card>
  </ContentWrap>
</template>

<script setup lang="ts">
import download from '@/utils/download'
import ChBadge from '../components/ChBadge.vue'
import { formatAmount, formatDateTime } from '../components/useChannelFormat'
import { ChannelBackupApi, BackupFile, ReconcileResult } from '@/api/channel/backup'

/**
 * 导入与备份：一次性 Excel 迁移的对账表 + 每周全量 Excel 备份的下载。
 *
 * 迁移对账的口径见 ChannelReconcileService：Excel 侧是导入当时记下的合计，
 * 系统侧是当前实时合计，两边按渠道比合同额 / 已收 / 还欠。
 */
defineOptions({ name: 'ChannelImportBackup' })

/** 有差额的渠道数：光写「还有差额」看不出差多少家，迁移到哪一步没概念 */
const diffRowCount = computed(
  () => (reconcile.value?.rows ?? []).filter((row: any) => row.balanced === false).length
)

const message = useMessage()
const router = useRouter()
/** 「导入 Excel」是商机页挂在另一个路由上的入口（台账明细 › 商机 › 导入 Excel），进去会自动打开导入抽屉 */
const goImport = () => router.push({ path: '/channel/ledger-detail/deal/import' })
const loading = ref(false)
const exporting = ref(false)
const files = ref<BackupFile[]>([])
const reconcile = ref<ReconcileResult>()

/** Excel / 系统 / 差额 一行三个数；差额不为 0 标红 */
const cell = (row: any, metric: string) => {
  const excel = formatAmount(row.excel?.[metric], '')
  const system = formatAmount(row.system?.[metric], '')
  const diff = Number(row.diff?.[metric] ?? 0)
  const diffText = diff === 0 ? '0' : (diff > 0 ? '+' : '') + formatAmount(diff, '')
  return `${excel} / ${system} / ${diffText}`
}

const formatSize = (size?: number) => {
  if (!size) return '—'
  return size >= 1024 * 1024 ? `${(size / 1024 / 1024).toFixed(1)} MB` : `${Math.ceil(size / 1024)} KB`
}

const formatTime = (time?: number) => {
  if (!time) return '—'
  return formatDateTime(time)
}

/** 备份距今多久：超过 9 天（每周导一次 + 一天余量）就提示「这份不新了」 */
const ageHint = (time?: number) => {
  if (!time) return ''
  const days = Math.floor((Date.now() - time) / 86400000)
  if (days <= 0) return '今天导的'
  if (days <= 9) return `${days} 天前`
  return `${days} 天前导的，已经不新了，建议先「立即导一份」`
}

const load = async () => {
  loading.value = true
  try {
    const [list, compare] = await Promise.all([
      ChannelBackupApi.list(),
      ChannelBackupApi.reconcile()
    ])
    files.value = list
    reconcile.value = compare
  } finally {
    loading.value = false
  }
}

const handleExport = async () => {
  exporting.value = true
  try {
    const name = await ChannelBackupApi.export()
    message.success(`已导出 ${name}`)
    await load()
  } finally {
    exporting.value = false
  }
}

const handleDownload = async (name: string) => {
  const data = await ChannelBackupApi.download(name)
  download.excel(data, name)
}

onMounted(load)
</script>

<style scoped lang="scss">
.ib-hint {
  font-size: 12.5px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
}

/* 提示条：胶囊 + 一行字，替掉 el-alert 大色块 */
.ib-note {
  display: flex;
  gap: 8px;
  align-items: center;
  padding: 8px 10px;
  margin-bottom: 8px;
  font-size: 12.5px;
  line-height: 1.6;
  color: var(--ap-ink-2, var(--el-text-color-regular));
  background: var(--ap-bg-subtle, var(--el-fill-color-light));
  border: 0.5px solid var(--ap-line, var(--el-border-color-lighter));
  border-radius: var(--ap-r-ctrl, 6px);

  &.is-warn {
    color: var(--ap-amber, var(--el-color-warning-dark-2));
    background: var(--ap-amber-bg, var(--el-color-warning-light-9));
    border-color: var(--ap-amber-bd, var(--el-color-warning-light-7));
  }
}

.backup-age {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
