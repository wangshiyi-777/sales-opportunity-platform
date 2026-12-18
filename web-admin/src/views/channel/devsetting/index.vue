<template>
  <ContentWrap>
    <el-alert
      type="info"
      :closable="false"
      show-icon
      title="Codeup 连接信息在这里填写，不需要改配置文件。令牌只需代码管理的只读权限（读代码库、提交、合并请求、差异），请不要给写权限。"
      class="mb-12px"
    />

    <!-- 连接状态 -->
    <el-card shadow="never" class="dev-setting__card">
      <template #header><b>Codeup 连接</b></template>
      <div class="dev-setting__status">
        <el-tag :type="status.connected ? 'success' : 'info'">
          {{ status.connected ? '已连接' : '未测试' }}
        </el-tag>
        <span v-if="status.total != null"
          >能看到 <b>{{ status.total }}</b> 个仓库</span
        >
        <span v-if="status.testedAt" class="dev-setting__hint"
          >上次测试于 {{ formatDateTime(status.testedAt) }}</span
        >
        <span v-if="lastSyncText" class="dev-setting__hint">上次同步仓库：{{ lastSyncText }}</span>
      </div>
      <el-form
        ref="formRef"
        v-loading="loading"
        :model="form"
        label-width="140px"
        class="dev-setting"
      >
        <el-form-item label="服务接入点域名">
          <el-input v-model="form.domain" placeholder="openapi-rdc.aliyuncs.com" class="!w-420px" />
        </el-form-item>
        <el-form-item label="组织 ID">
          <el-input v-model="form.organizationId" placeholder="中心版必填" class="!w-420px" />
          <div class="dev-setting__hint">在云效组织管理后台 → 基本信息里查看</div>
        </el-form-item>
        <el-form-item label="个人访问令牌">
          <template v-if="!tokenEditing">
            <span class="dev-setting__masked">{{ form.token || '未配置' }}</span>
            <el-button link type="primary" @click="tokenEditing = true">更换令牌</el-button>
          </template>
          <el-input
            v-else
            v-model="form.token"
            type="password"
            show-password
            placeholder="提交打码值表示不修改，清空表示删除"
            class="!w-420px"
          />
        </el-form-item>
        <el-form-item>
          <el-button :loading="testing" @click="testConnection">测试连接</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <!-- AI 调用监控 -->
    <el-card shadow="never" class="dev-setting__card">
      <template #header>
        <b>AI 调用监控</b>
      </template>
      <div class="dev-setting__status">
        <el-tag :type="aiCalls.breakers?.length ? 'danger' : 'success'">
          {{ aiCalls.breakers?.length ? '已暂停（熔断）' : '正常' }}
        </el-tag>
        <span
          >今天调用 <b>{{ aiCalls.todayCalls ?? 0 }}</b> 次 · 失败
          <b>{{ aiCalls.todayFailed ?? 0 }}</b> 次</span
        >
        <span>
          当前模型：<b>{{ currentModel || '未配置' }}</b>
        </span>
      </div>
      <div v-if="aiCalls.breakers?.length" class="dev-setting__status">
        <span class="dev-setting__hint-text">
          超时或网络问题导致的暂停，10 分钟后会自动试一次；余额不足或密钥错误要先充值或换密钥，再点下面的「恢复」。
        </span>
      </div>
      <div
        v-for="breaker in aiCalls.breakers ?? []"
        :key="breaker.model_id"
        class="dev-setting__hint"
      >
        <span style="color: var(--el-color-danger)">
          已熔断：{{ breaker.model_name || `模型 #${breaker.model_id}` }} ·
          {{ failKindLabel(breaker.fail_kind) }} ——
          {{ breaker.reason }}
        </span>
        <el-button link type="primary" @click="resumeBreaker(breaker.model_id)">恢复</el-button>
      </div>
      <div class="dev-setting__status">
        <el-select
          v-model="filterCaller"
          placeholder="调用方"
          clearable
          size="small"
          style="width: 180px"
          @change="loadCalls"
        >
          <el-option
            v-for="item in callerOptions"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </el-select>
        <el-select
          v-model="filterStatus"
          placeholder="结果"
          clearable
          size="small"
          style="width: 160px"
          @change="loadCalls"
        >
          <el-option
            v-for="item in statusOptions"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </el-select>
        <el-button size="small" @click="loadCalls">刷新</el-button>
      </div>
      <div class="dev-setting__chart">
        <div v-for="bar in hourBars" :key="bar.hour" class="dev-setting__col">
          <div
            class="dev-setting__bar"
            :style="{ height: bar.height + '%' }"
            :title="`${bar.hour} 时：成功 ${bar.ok} · 失败 ${bar.fail}`"
          >
            <div
              v-if="bar.fail"
              class="dev-setting__bar-fail"
              :style="{ flexGrow: bar.fail }"
            ></div>
            <div v-if="bar.ok" class="dev-setting__bar-ok" :style="{ flexGrow: bar.ok }"></div>
          </div>
        </div>
      </div>
      <div class="dev-setting__hours">
        <span v-for="bar in hourBars" :key="bar.hour">{{ bar.hour }}</span>
      </div>
      <div v-for="group in failSummary" :key="group.kind" class="dev-setting__hint">
        <span style="color: var(--el-color-danger)"
          >{{ failKindLabel(group.kind) }} × {{ group.count }} 次</span
        >
        <template v-if="group.first">（最近 {{ group.first }}～{{ group.last }}）</template>
      </div>
      <el-table :data="aiCallList" size="small" max-height="320" class="mt-8px">
        <el-table-column label="时间" width="150">
          <template #default="{ row }">{{ formatDateTime(row.started_time) }}</template>
        </el-table-column>
        <el-table-column label="调用方" width="140">
          <template #default="{ row }">{{ callerLabel(row.caller) }}</template>
        </el-table-column>
        <el-table-column label="模型" width="140" prop="model_name" show-overflow-tooltip />
        <el-table-column label="对象" min-width="140" prop="ref_name" show-overflow-tooltip />
        <el-table-column label="结果" min-width="200">
          <template #default="{ row }">
            <el-tag
              size="small"
              :type="
                row.status === 'succeeded'
                  ? 'success'
                  : row.status === 'blocked'
                    ? 'info'
                    : 'danger'
              "
            >
              {{
                row.status === 'succeeded'
                  ? '成功'
                  : row.status === 'blocked'
                    ? '未调用·已熔断'
                    : row.fail_kind || '失败'
              }}
            </el-tag>
            <span v-if="row.error_message" class="dev-setting__hint">{{ row.error_message }}</span>
          </template>
        </el-table-column>
        <el-table-column label="用量" width="100" align="right">
          <template #default="{ row }">{{
            (row.input_tokens ?? 0) + (row.output_tokens ?? 0) || '—'
          }}</template>
        </el-table-column>
        <el-table-column label="耗时" width="80" align="right">
          <template #default="{ row }">{{
            row.duration_ms ? Math.round(row.duration_ms / 1000) + 's' : '—'
          }}</template>
        </el-table-column>
      </el-table>
    </el-card>

    <!-- Codeup 折算参数 -->
    <el-card shadow="never" class="dev-setting__card">
      <template #header><b>Codeup 折算参数</b></template>
      <div class="dev-setting__status">
        <span class="dev-setting__hint-text">
          零日报填报：按关联仓库的去重活跃人·日 × 折算系数算投入人天，再乘内部单价折算人力成本。
          这两个参数只影响<strong>之后的新立项</strong>——立项时把当时的值快照进项目，历史与已结项项目按快照算，改这里不会让老项目利润漂移。
        </span>
      </div>
      <el-form
        :model="laborConfig"
        label-width="140px"
        class="dev-setting"
        v-loading="laborLoading"
      >
        <el-form-item label="活跃天折算系数">
          <el-input-number
            v-model="laborConfig.activeDayFactor"
            :min="0.01"
            :max="9999.99"
            :step="0.1"
            :precision="2"
            :controls="false"
            class="!w-220px"
          />
          <span class="dev-setting__hint">1 个去重活跃人·日折算多少人天，默认 1.2</span>
        </el-form-item>
        <!-- 内部人力单价是内部底账金额：仅总控（channel:finance:secret）可见/可改（§1.1 红线） -->
        <el-form-item v-if="canSecret" label="内部人力单价">
          <el-input-number
            v-model="laborConfig.manDayCost"
            :min="0.01"
            :max="99999999"
            :step="100"
            :precision="2"
            :controls="false"
            class="!w-220px"
          />
          <span class="dev-setting__hint">元/人天，默认 1200；项目结项后成本按立项快照冻结</span>
        </el-form-item>
        <el-form-item>
          <el-button
            type="primary"
            :loading="laborSaving"
            v-hasPermi="['channel:dev-setting:update']"
            @click="saveLaborConfig"
          >
            保存折算参数
          </el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <!-- 本地代码副本 -->
    <el-card shadow="never" class="dev-setting__card">
      <template #header><b>本地代码副本</b></template>
      <div class="dev-setting__status">
        <el-tag :type="mirror.diskLow ? 'danger' : 'success'">
          {{ mirror.diskLow ? '磁盘不足 5GB，已暂停克隆' : '正常' }}
        </el-tag>
        <span
          >已放下 <b>{{ mirror.readyCount ?? 0 }}</b> 个 · 还有
          <b>{{ mirror.pendingCount ?? 0 }}</b> 个放不下、走接口</span
        >
        <span
          >占用 <b>{{ ((mirror.usedMb ?? 0) / 1024).toFixed(1) }} GB</b> /
          {{ ((mirror.quotaMb ?? 0) / 1024).toFixed(0) }} GB</span
        >
        <span
          >磁盘剩余 <b>{{ ((mirror.freeMb ?? 0) / 1024).toFixed(1) }} GB</b></span
        >
      </div>
      <el-form :model="form" label-width="140px" class="dev-setting">
        <el-form-item label="副本根目录">
          <el-input
            v-model="form.mirrorRoot"
            placeholder="/opt/channel-sales/repos"
            class="!w-420px"
          />
        </el-form-item>
        <el-form-item label="副本总上限(MB)">
          <el-input-number
            v-model="form.mirrorQuotaMb"
            :min="0"
            :max="18432"
            :controls="false"
            class="!w-220px"
            :placeholder="mirror.quotaMb ? String(mirror.quotaMb) : '当前生效值'"
          />
          <span class="dev-setting__hint"
            >硬上限 18432MB（18GB），调不上去；空着就用当前生效值</span
          >
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="saving" @click="save">保存</el-button>
        </el-form-item>
      </el-form>
      <div v-if="mirror.top?.length" class="dev-setting__hint">最大的 10 个：</div>
      <div v-for="item in mirror.top ?? []" :key="item.name" class="dev-setting__hint">
        {{ item.name }} · {{ ((item.mirror_size ?? 0) / 1024 / 1024).toFixed(1) }} MB
      </div>
      <div v-if="mirror.failed?.length" class="dev-setting__hint mt-8px">克隆失败：</div>
      <div v-for="item in mirror.failed ?? []" :key="item.name" class="dev-setting__hint">
        <span style="color: var(--el-color-danger)">{{ item.name }}：{{ item.mirror_error }}</span>
      </div>
    </el-card>

    <!-- AI 分析与审查 -->
    <el-card shadow="never" class="dev-setting__card">
      <template #header><b>AI 分析与审查</b></template>
      <el-form :model="form" label-width="140px" class="dev-setting">
        <el-form-item label="总开关">
          <el-switch v-model="form.reviewEnabled" />
        </el-form-item>
        <el-form-item label="默认分支直接推送也审">
          <el-switch v-model="form.reviewPushEnabled" />
        </el-form-item>
        <el-form-item label="每日 token 上限">
          <el-input-number
            v-model="form.dailyTokenBudget"
            :min="0"
            :controls="false"
            class="!w-220px"
          />
          <span class="dev-setting__hint">
            今日已用 <b>{{ (statusBar?.tokensUsed ?? 0).toLocaleString('zh-CN') }}</b> · 近 7 天日均
            <b>{{ (statusBar?.tokensWeekAvg ?? 0).toLocaleString('zh-CN') }}</b> ·
            <b>0 表示不设上限</b>
          </span>
        </el-form-item>
        <el-form-item label="深度分析并发数">
          <el-input-number
            v-model="form.deepConcurrency"
            :min="1"
            :max="8"
            :controls="false"
            class="!w-220px"
          />
          <span class="dev-setting__hint"
            >同时分析几个仓库，默认 2，最大 8。并发越高越容易撞限流</span
          >
        </el-form-item>
        <el-form-item label="单仓库 token 上限">
          <el-input-number
            v-model="form.deepTokenLimit"
            :min="10000"
            :step="10000"
            :controls="false"
            class="!w-220px"
          />
          <span class="dev-setting__hint">超过就停止剩余模块，默认 300000</span>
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
    </el-card>
  </ContentWrap>
</template>

<script setup lang="ts">
import { DevSettingApi, type DevSetting } from '@/api/channel/devsetting'
import { DevRunLogApi, type DevStatusBar } from '@/api/channel/devrunlog'
import { DevRepositoryApi } from '@/api/channel/devrepository'
import dayjs from 'dayjs'
import { formatDateTime } from '../components/useChannelFormat'
import { useChannelPerm } from '../components/useChannelPerm'
import { ElMessageBox } from 'element-plus'

defineOptions({ name: 'ChannelDevSetting' })

const message = useMessage()
const loading = ref(false)
const saving = ref(false)
const testing = ref(false)
const tokenEditing = ref(false)
const form = ref<DevSetting>({})
const lastFullSyncAt = ref('')
/** 「上次同步仓库」：后端给的是毫秒时间戳，格式化成时间再显示 */
const lastSyncText = computed(() => {
  const raw = lastFullSyncAt.value
  if (raw === undefined || raw === null || raw === '') return ''
  const num = Number(raw)
  return formatDateTime(Number.isFinite(num) ? num : raw)
})
const statusBar = ref<DevStatusBar>()
const status = reactive<{ connected: boolean; total?: number; testedAt?: string }>({
  connected: false
})
const mirror = ref<Record<string, any>>({})
const aiCalls = ref<Record<string, any>>({})
const currentModel = ref<string>('')

interface AiCall {
  caller?: string
  model_name?: string
  ref_name?: string
  status?: string
  fail_kind?: string
  error_message?: string
  input_tokens?: number
  output_tokens?: number
  duration_ms?: number
  started_time?: string | number
}
interface HourBar {
  hour: number
  ok: number
  fail: number
  height: number
}
interface FailGroup {
  kind: string
  count: number
  first: string
  last: string
}

const callerOptions: { value: string; label: string }[] = [
  { value: 'repo_analysis', label: '仓库速览' },
  { value: 'repo_match', label: '推荐判定' },
  { value: 'repo_deep_planner', label: '深度分析·划模块' },
  { value: 'repo_deep_module', label: '深度分析·读模块' },
  { value: 'repo_deep_summary', label: '深度分析·汇总' },
  { value: 'deep_module', label: '深度分析·读模块（旧单轮）' },
  { value: 'deep_summary', label: '深度分析·汇总（旧单轮）' },
  { value: 'ai_review', label: '代码审查' },
  { value: 'scope_check', label: '范围对照' },
  { value: 'import_rows', label: '导入识别' },
  { value: 'assistant', label: '业务助手' },
  { value: 'channel_assistant', label: '业务助手' },
  { value: 'channel_assistant_genui', label: '业务助手(卡片)' },
  { value: 'inbox_parse', label: '随手记拆单' },
  { value: 'excel_import', label: 'Excel导入' },
  { value: 'dev_repo_analysis', label: '代码分析' },
  { value: 'mobile_intent', label: '移动端·意图' },
  { value: 'unknown', label: '未知' }
]
const callerLabel = (code?: string) =>
  code ? (callerOptions.find((item) => item.value === code)?.label ?? code) : '—'
const statusOptions: { value: string; label: string }[] = [
  { value: 'succeeded', label: '成功' },
  { value: 'failed', label: '失败' },
  { value: 'blocked', label: '未调用·已熔断' }
]
const failKindLabels: Record<string, string> = {
  NO_MODEL: '没配模型',
  NO_BALANCE: '余额不足',
  AUTH: '密钥失效',
  RATE_LIMIT: '模型限流',
  TIMEOUT: '请求超时',
  NETWORK: '网络不通',
  SERVER: '服务端错误',
  EMPTY: '空响应',
  PARSE: '输出格式不对',
  BLOCKED: '未调用·已熔断'
}
const failKindLabel = (kind?: string): string => (kind ? (failKindLabels[kind] ?? kind) : '未知')

const filterCaller = ref<string>()
const filterStatus = ref<string>()

const aiCallList = computed<AiCall[]>(() => (aiCalls.value.list ?? []) as AiCall[])
const loadCalls = async () => {
  currentModel.value = (await DevRepositoryApi.aiCurrentModel().catch(() => null)) ?? ''
  aiCalls.value =
    (await DevRepositoryApi.aiCalls({
      caller: filterCaller.value || undefined,
      status: filterStatus.value || undefined,
      pageNo: 1,
      pageSize: 20
    }).catch(() => ({}))) ?? {}
}

/** 后端 started_time 可能是数字时间戳（毫秒/秒）或字符串，统一交给 dayjs 解析 */
const toDay = (value?: string | number | null): dayjs.Dayjs | null => {
  if (value === undefined || value === null || value === '') return null
  const normalized =
    typeof value === 'number' && value > 0 && value < 1e12 ? value * 1000 : value
  const d = dayjs(normalized)
  return d.isValid() ? d : null
}
const hourOf = (value?: string | number | null): number => {
  const d = toDay(value)
  if (!d) return -1
  const hour = d.hour()
  return hour >= 0 && hour <= 23 ? hour : -1
}
const hhmm = (value?: string | number | null): string => {
  const d = toDay(value)
  return d ? d.format('HH:mm') : ''
}

const hourBars = computed<HourBar[]>(() => {
  const buckets = Array.from({ length: 24 }, () => ({ ok: 0, fail: 0 }))
  for (const row of aiCallList.value) {
    const hour = hourOf(row.started_time)
    if (hour < 0) continue
    if (row.status === 'succeeded') {
      buckets[hour].ok += 1
    } else {
      buckets[hour].fail += 1
    }
  }
  const max = Math.max(1, ...buckets.map((item) => item.ok + item.fail))
  return buckets.map((item, hour) => ({
    hour,
    ok: item.ok,
    fail: item.fail,
    height: Math.round(((item.ok + item.fail) / max) * 100)
  }))
})

const failSummary = computed<FailGroup[]>(() => {
  const groups = new Map<string, { count: number; times: string[] }>()
  for (const row of aiCallList.value) {
    if (row.status === 'succeeded' || !row.fail_kind) continue
    const group = groups.get(row.fail_kind) ?? { count: 0, times: [] }
    group.count += 1
    if (row.started_time) group.times.push(hhmm(row.started_time))
    groups.set(row.fail_kind, group)
  }
  return [...groups.entries()]
    .filter(([, group]) => group.count >= 3)
    .map(([kind, group]) => ({
      kind,
      count: group.count,
      first: group.times.length ? group.times[group.times.length - 1] : '',
      last: group.times.length ? group.times[0] : ''
    }))
})
const resumeBreaker = async (modelId: number) => {
  await DevRepositoryApi.resumeBreaker(modelId)
  message.success('已恢复')
  await loadCalls()
}

const load = async () => {
  loading.value = true
  try {
    const data = await DevSettingApi.get()
    form.value = data ?? {}
    lastFullSyncAt.value = data?.lastFullSyncAt ?? ''
    statusBar.value = await DevRunLogApi.statusBar().catch(() => undefined)
    mirror.value = (await DevRepositoryApi.mirrorStatus().catch(() => ({}))) ?? {}
    await loadCalls()
    if (data?.organizationId && data?.token) {
      status.connected = true
    }
  } finally {
    loading.value = false
  }
}

/** Codeup 折算全局参数（研发成本折算）：只影响之后的新立项。单价仅总控可见（后端无 secret 时返回 null）。 */
const { canSecret } = useChannelPerm()
const laborConfig = reactive<{ activeDayFactor?: number; manDayCost?: number | null }>({
  activeDayFactor: 1.2,
  manDayCost: 1200
})
const laborLoading = ref(false)
const laborSaving = ref(false)
const loadLaborConfig = async () => {
  laborLoading.value = true
  try {
    const data = await DevSettingApi.getLaborConfig()
    laborConfig.activeDayFactor = Number(data?.activeDayFactor ?? 1.2)
    laborConfig.manDayCost = canSecret.value ? Number(data?.manDayCost ?? 1200) : null
  } catch {
    // 读不到就用默认值
  } finally {
    laborLoading.value = false
  }
}
const saveLaborConfig = async () => {
  if (!laborConfig.activeDayFactor || laborConfig.activeDayFactor <= 0) {
    message.warning('折算系数应大于 0')
    return
  }
  laborSaving.value = true
  try {
    await DevSettingApi.updateLaborConfig({
      activeDayFactor: laborConfig.activeDayFactor,
      // 无 secret 时后端不返回单价：不传（undefined 会被忽略），只改系数
      manDayCost: canSecret.value && laborConfig.manDayCost ? laborConfig.manDayCost : undefined
    })
    message.success('已保存（仅影响之后的新立项）')
    await loadLaborConfig()
  } finally {
    laborSaving.value = false
  }
}

const save = async () => {
  saving.value = true
  try {
    await DevSettingApi.update(form.value)
    message.success('已保存')
    tokenEditing.value = false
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
    const total = await DevSettingApi.testConnection({
      domain: form.value.domain,
      organizationId: form.value.organizationId,
      token: form.value.token
    })
    status.connected = true
    status.total = total
    status.testedAt = new Date().toISOString()
    await ElMessageBox.alert(`连接成功，能看到 ${total} 个仓库。`, '测试连接', { type: 'success' })
  } catch (error: any) {
    status.connected = false
    await ElMessageBox.alert(
      `连接失败：${error?.msg ?? error?.message ?? '请检查组织 ID、令牌与网络'}`,
      '测试连接',
      { type: 'error' }
    )
  } finally {
    testing.value = false
  }
}

onMounted(() => {
  load()
  loadLaborConfig()
})
</script>

<style lang="scss" scoped>
.dev-setting {
  max-width: 900px;
}

.dev-setting__card {
  margin-bottom: 16px;
}

.dev-setting__status {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
  font-size: 13px;
}

.dev-setting__hint {
  margin-left: 12px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.dev-setting__hint-text {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.dev-setting__masked {
  margin-right: 12px;
  font-family: monospace;
  color: var(--el-text-color-secondary);
}

.dev-setting__chart {
  display: flex;
  align-items: flex-end;
  gap: 2px;
  height: 100px;
  margin-top: 8px;
}

.dev-setting__col {
  flex: 1;
  min-width: 0;
  height: 100%;
  display: flex;
  align-items: flex-end;
  justify-content: center;
}

.dev-setting__bar {
  width: 70%;
  display: flex;
  flex-direction: column-reverse;
  border-radius: 2px 2px 0 0;
  overflow: hidden;
  background: var(--el-fill-color-light);
}

.dev-setting__bar-ok {
  background: var(--el-color-success);
}

.dev-setting__bar-fail {
  background: var(--el-color-danger);
}

.dev-setting__hours {
  display: flex;
  gap: 2px;
  margin-top: 2px;
}

.dev-setting__hours > span {
  flex: 1;
  min-width: 0;
  text-align: center;
  font-size: 9px;
  color: var(--el-text-color-secondary);
  transform: scale(0.85);
}
</style>
