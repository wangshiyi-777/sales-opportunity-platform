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
            <el-tag v-if="reconcileDenied" type="info" size="small">对账无权查看</el-tag>
            <el-tag v-else-if="reconcileError" type="warning" size="small">对账加载失败</el-tag>
            <el-tag v-else-if="reconcile?.batch && diffRowCount === 0" type="success" size="small"
              >已对平</el-tag
            >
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
        <span
          >这次导入没有记下 Excel 侧的合计（升级前导的）；再导一次全量，就能看到 Excel
          合计与系统合计的对比。</span
        >
      </div>
      <div v-if="reconcileDenied" class="ib-note is-warn">
        <ChBadge tone="amber" icon="alert" dense>无权查看对账</ChBadge>
        <span>无权查看对账（需要私账/对账权限）。备份列表与导出不受影响。</span>
      </div>
      <div v-else-if="reconcileError" class="ib-note is-warn">
        <ChBadge tone="amber" icon="alert" dense>加载失败</ChBadge>
        <span>{{ reconcileError }}。备份列表与导出不受影响。</span>
      </div>
      <div v-else-if="!reconcile?.batch" class="ib-note">
        <ChBadge tone="neutral" icon="dot" dense>还没导入</ChBadge>
        <span>还没有成功导入过：先做一次全量导入，这里才有对比基准。</span>
      </div>

      <el-table v-if="reconcile?.batch" v-loading="loading" :data="reconcile.rows" class="mt-8px">
        <el-table-column label="渠道" min-width="110">
          <template #default="{ row }">{{ row.channel }}</template>
        </el-table-column>
        <el-table-column label="合同额（Excel / 系统 / 差）" min-width="170" align="right">
          <template #default="{ row }">
            <div>{{ formatMoneyExact(row.excel?.contract) }}</div>
            <div class="ib-sys">{{ formatMoneyExact(row.system?.contract) }}</div>
            <div class="ib-diff-line" :class="diffTone(row, 'contract')">{{
              hasDiff(row, 'contract') ? '差 ' + diffText(row, 'contract') : '已平'
            }}</div>
          </template>
        </el-table-column>
        <el-table-column label="已收（Excel / 系统 / 差）" min-width="170" align="right">
          <template #default="{ row }">
            <div>{{ formatMoneyExact(row.excel?.received) }}</div>
            <div class="ib-sys">{{ formatMoneyExact(row.system?.received) }}</div>
            <div class="ib-diff-line" :class="diffTone(row, 'received')">{{
              hasDiff(row, 'received') ? '差 ' + diffText(row, 'received') : '已平'
            }}</div>
          </template>
        </el-table-column>
        <el-table-column label="还欠（Excel / 系统 / 差）" min-width="170" align="right">
          <template #default="{ row }">
            <div>{{ formatMoneyExact(row.excel?.owed) }}</div>
            <div class="ib-sys">{{ formatMoneyExact(row.system?.owed) }}</div>
            <div class="ib-diff-line" :class="diffTone(row, 'owed')">{{
              hasDiff(row, 'owed') ? '差 ' + diffText(row, 'owed') : '已平'
            }}</div>
          </template>
        </el-table-column>
        <el-table-column label="结果" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="isBalancedRow(row) ? 'success' : 'warning'" size="small">
              {{ isBalancedRow(row) ? '对平' : diffSummary(row) }}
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
            <span
              class="ml-8px text-12px text-[var(--ap-ink-3,var(--el-text-color-secondary))] dark:text-[var(--el-text-color-secondary)]"
            >
              每周日凌晨自动导一份；服务器只留最近 8 份
            </span>
          </div>
          <el-button type="primary" plain :loading="exporting" @click="handleExport">
            <Icon icon="ep:download" class="mr-5px" /> 立即导一份
          </el-button>
        </div>
      </template>

      <div v-if="listError" class="ib-note is-warn mb-8px">
        <ChBadge tone="amber" icon="alert" dense>加载失败</ChBadge>
        <span>{{ listError }}</span>
      </div>
      <el-table v-loading="loading" :data="files">
        <el-table-column label="文件名" min-width="280" show-overflow-tooltip>
          <template #default="{ row }">
            <span>{{ row.name }}</span>
            <el-tag v-if="row.name === files[0]?.name" size="small" type="success" class="ml-6px"
              >最新</el-tag
            >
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
import { checkPermi } from '@/utils/permission'
import ChBadge from '../components/ChBadge.vue'
import { formatDateTime, formatMoneyExact } from '../components/useChannelFormat'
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
  () => (reconcile.value?.rows ?? []).filter((row: any) => !isBalancedRow(row)).length
)

const message = useMessage()
const router = useRouter()
/** 「导入 Excel」是商机页挂在另一个路由上的入口（台账明细 › 商机 › 导入 Excel），进去会自动打开导入抽屉 */
const goImport = () => router.push({ path: '/channel/ledger-detail/deal/import' })
const loading = ref(false)
const exporting = ref(false)
const files = ref<BackupFile[]>([])
const reconcile = ref<ReconcileResult>()
const reconcileError = ref('')
/** 无对账权限（不是加载失败）：tag/提示显示「无权查看对账」 */
const reconcileDenied = ref(false)
const listError = ref('')

/**
 * 对账口径：三项差额的绝对值都小于 0.01 才算这一行对平。
 * 后端会按分四舍五入，前端展示也必须同一口径，否则 +101.00 这种真实差额会被误标「对平」。
 */
const isBalancedRow = (row: any) =>
  ['contract', 'received', 'owed'].every((metric) => Math.abs(Number(row.diff?.[metric] ?? 0)) < 0.01)

/** 差额列：对平写 0，否则带符号的精确金额（+101.00 元 / -101.00 元） */
const diffText = (row: any, metric: string) => {
  const diff = Number(row.diff?.[metric] ?? 0)
  return Math.abs(diff) < 0.01 ? '0' : (diff > 0 ? '+' : '') + formatMoneyExact(diff)
}

const diffTone = (row: any, metric: string) =>
  Math.abs(Number(row.diff?.[metric] ?? 0)) < 0.01 ? '' : 'ib-diff'

/** 这一项有没有差额：折回同一列第三行时用来区分「已平」和「差 X 元」 */
const hasDiff = (row: any, metric: string) =>
  Math.abs(Number(row.diff?.[metric] ?? 0)) >= 0.01

/** 结果列：对平 / 差 X 元（取三项里绝对值最大的那一个差额说明） */
const diffSummary = (row: any) => {
  const worst = ['contract', 'received', 'owed']
    .map((metric) => Number(row.diff?.[metric] ?? 0))
    .reduce((acc, value) => (Math.abs(value) > Math.abs(acc) ? value : acc), 0)
  return `差 ${formatMoneyExact(Math.abs(worst))}`
}

const formatSize = (size?: number) => {
  if (!size) return '—'
  return size >= 1024 * 1024
    ? `${(size / 1024 / 1024).toFixed(1)} MB`
    : `${Math.ceil(size / 1024)} KB`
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

/** 对账接口需要 channel:finance:secret（含成本/约定价）。无权限时直接不调用，避免必然失败的请求。 */
const canReconcile = () => checkPermi(['channel:finance:secret'])

const load = async () => {
  loading.value = true
  try {
    // 无对账权限：只加载备份列表，对账区块单独显示「无权」，不发起必然 403 的请求。
    if (!canReconcile()) {
      reconcile.value = undefined
      reconcileDenied.value = true
      reconcileError.value = ''
      try {
        files.value = await ChannelBackupApi.list()
        listError.value = ''
      } catch {
        // 列表失败单独提示，不影响对账区块
        files.value = []
        listError.value = '备份列表加载失败，请稍后重试'
      }
      return
    }
    const [listRes, compareRes] = await Promise.allSettled([
      ChannelBackupApi.list(),
      ChannelBackupApi.reconcile()
    ])
    if (listRes.status === 'fulfilled') {
      files.value = listRes.value
      listError.value = ''
    } else {
      // 列表失败单独提示，不影响对账区块
      files.value = []
      listError.value = '备份列表加载失败，请稍后重试'
    }
    reconcileDenied.value = false
    if (compareRes.status === 'fulfilled') {
      reconcile.value = compareRes.value
      reconcileError.value = ''
    } else {
      // 有权限仍失败（后端 403 会被 axios 拦截为 reject），统一显示加载失败
      reconcile.value = undefined
      reconcileError.value = '对账加载失败，请稍后重试'
    }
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

/* 系统侧的第二个数：比 Excel 侧弱一档，两行上下对照不抢眼 */
.ib-sys {
  font-size: 12px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
}

/* 有差额的数字标橙：既不标绿也不误报对平 */
.ib-diff {
  font-weight: 600;
  color: var(--ap-amber, var(--el-color-warning-dark-2));
}

/* 差额折回同一列第三行：比 Excel / 系统 两行再轻一档，对平时不抢眼 */
.ib-diff-line {
  font-size: 12px;
  color: var(--ap-ink-3, var(--el-text-color-secondary));
}
</style>
