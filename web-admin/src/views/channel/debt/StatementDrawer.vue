<template>
  <el-drawer v-model="visible" :title="'对账单 · ' + (channelName || '全部渠道')" size="980px">
    <div v-loading="loading">
      <!-- 新建 -->
      <div class="st-new">
        <el-form inline :model="form" class="st-new__form">
          <el-form-item label="截至">
            <el-date-picker
              v-model="form.asOfDate"
              type="date"
              value-format="YYYY-MM-DD"
              class="!w-150px"
            />
          </el-form-item>
          <el-form-item label="我方名称">
            <el-input v-model="form.ourName" placeholder="对账单抬头" class="!w-220px" />
          </el-form-item>
          <el-form-item>
            <el-button @click="preview">预览</el-button>
            <el-button
              type="primary"
              v-hasPermi="['channel:debt:create']"
              :loading="saving"
              @click="create"
            >
              生成对账单
            </el-button>
          </el-form-item>
        </el-form>
        <div class="st-tip"
          >生成后内容冻结，之后改价格、登记还款不影响这份对账单；可打印或在打印对话框里另存为 PDF
          发给对方。</div
        >
      </div>

      <!-- 记录 -->
      <el-table
        :data="statements"
        size="small"
        :max-height="260"
        highlight-current-row
        @row-click="open"
      >
        <template #empty>
          <el-empty description="还没有对账单" :image-size="50" />
        </template>
        <el-table-column label="编号" prop="statementNo" width="140" />
        <el-table-column label="渠道" prop="channelName" min-width="100" />
        <el-table-column label="截至" prop="asOfDate" width="100" />
        <el-table-column label="还欠" align="right" width="110">
          <template #default="{ row }">{{ formatMoneyExact(row.totalOwed) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="150">
          <template #default="{ row }">
            <el-tag size="small" :type="STATEMENT_STATUS[row.status].type">{{
              STATEMENT_STATUS[row.status].label
            }}</el-tag>
            <span v-if="row.confirmedDate" class="st-muted"> {{ row.confirmedDate }}</span>
          </template>
        </el-table-column>
      </el-table>

      <!-- 正文 -->
      <div v-if="current || previewData" class="st-actions">
        <template v-if="current">
          <b>{{ current.statementNo }}</b>
          <el-tag size="small" :type="STATEMENT_STATUS[current.status].type">{{
            STATEMENT_STATUS[current.status].label
          }}</el-tag>
          <span v-if="current.confirmBy" class="st-muted">确认人 {{ current.confirmBy }}</span>
          <span v-if="current.disputeNote" class="st-warn">异议：{{ current.disputeNote }}</span>
        </template>
        <el-tag v-else type="warning">预览，未保存</el-tag>
        <span class="ml-auto"></span>
        <el-button size="small" @click="print">打印 / 另存 PDF</el-button>
        <el-button size="small" @click="copyText">复制文字版</el-button>
        <template v-if="current && current.status !== 'void' && current.status !== 'confirmed'">
          <el-button
            v-if="current.status === 'draft'"
            size="small"
            type="primary"
            @click="mark('sent')"
          >
            标记已发出
          </el-button>
          <el-button size="small" type="success" @click="confirmVisible = true"
            >对方已确认</el-button
          >
          <el-button size="small" type="warning" @click="dispute">有异议</el-button>
        </template>
        <el-button
          v-if="current && current.status !== 'void'"
          size="small"
          type="danger"
          link
          @click="voidIt"
        >
          作废
        </el-button>
      </div>
      <ChannelAttachment
        v-if="current?.confirmFileIds"
        :value="current.confirmFileIds"
        class="mb-8px"
      />
      <div v-if="current?.snapshot || previewData" class="st-paper">
        <StatementView ref="viewRef" :data="(current?.snapshot || previewData)!" />
      </div>
    </div>

    <Drawer v-model="confirmVisible" title="对方已确认" width="480px">
      <el-form :model="confirmForm" label-position="top" class="st-confirm">
        <section class="ap-form-group">
          <div class="ap-form-group__title">
            <ChIcon name="check" :size="13" />
            <span>对方怎么确认的</span>
            <span class="ap-form-group__hint">确认日期即诉讼时效重新起算点</span>
          </div>
          <div class="ap-form-grid-2">
            <div class="af-cell">
              <div class="af-cell__head"><ChIcon name="user" :size="13" />确认人</div>
              <el-form-item>
                <el-input
                  v-model="confirmForm.confirmBy"
                  placeholder="对方经办人"
                  maxlength="100"
                />
              </el-form-item>
            </div>
            <div class="af-cell">
              <div class="af-cell__head"><ChIcon name="calendar" :size="13" />确认日期</div>
              <el-form-item>
                <el-date-picker
                  v-model="confirmForm.confirmedDate"
                  type="date"
                  value-format="YYYY-MM-DD"
                  class="!w-full"
                />
              </el-form-item>
            </div>
          </div>
          <div class="af-cell__body">
            <div class="af-cell__head"><ChIcon name="inbox" :size="13" />盖章件</div>
            <ChannelUploadFile v-model="confirmForm.fileIds" :limit="5" />
          </div>
          <div class="af-foot-note">对方确认的日期会作为诉讼时效的重新起算点。</div>
        </section>
      </el-form>
      <template #footer>
        <el-button @click="confirmVisible = false">取消</el-button>
        <el-button type="primary" @click="submitConfirm">确认对账单</el-button>
      </template>
    </Drawer>
  </el-drawer>
</template>

<script setup lang="ts">
import { ElMessageBox } from 'element-plus'
import {
  STATEMENT_STATUS,
  Statement,
  StatementApi,
  StatementSnapshot
} from '@/api/channel/statement'
import { formatMoneyExact } from '../components/useChannelFormat'
import { copyPlainText } from '../components/useChannelFormat'
import ChannelUploadFile from '../components/ChannelUploadFile.vue'
import ChannelAttachment from '../components/ChannelAttachment.vue'
import StatementView from './StatementView.vue'
import ChIcon from '../components/ChIcon.vue'
import { printStatement, yuan } from './statementStyle'

/** 渠道对账单：生成（冻结快照）、查看、打印、记录对方确认或异议 */
defineOptions({ name: 'ChannelStatementDrawer' })

const emit = defineEmits<{ changed: [] }>()
const message = useMessage()
const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const channel = ref<number>()
const channelName = ref('')
const statements = ref<Statement[]>([])
const current = ref<Statement>()
const previewData = ref<StatementSnapshot>()
const viewRef = ref()
const OUR_NAME_KEY = 'channel_statement_our_name'

const today = () => {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}
const readOurName = () => {
  try {
    return localStorage.getItem(OUR_NAME_KEY) || ''
  } catch {
    return ''
  }
}
const form = reactive({ asOfDate: today(), ourName: readOurName() })

const load = async () => {
  loading.value = true
  try {
    statements.value = await StatementApi.list(channel.value)
  } finally {
    loading.value = false
  }
}

const open = async (row: Statement) => {
  previewData.value = undefined
  current.value = await StatementApi.get(row.id)
}

const show = async (channelPartyId?: number, name?: string) => {
  channel.value = channelPartyId
  channelName.value = name || ''
  current.value = undefined
  previewData.value = undefined
  form.asOfDate = today()
  form.ourName = readOurName()
  visible.value = true
  await load()
}
defineExpose({ open: show })

const rememberOurName = () => {
  try {
    if (form.ourName) localStorage.setItem(OUR_NAME_KEY, form.ourName)
  } catch {
    // 浏览器不允许存储时忽略
  }
}

const preview = async () => {
  rememberOurName()
  current.value = undefined
  previewData.value = await StatementApi.preview({
    channelPartyId: channel.value,
    asOfDate: form.asOfDate,
    ourName: form.ourName || undefined
  })
}

const create = async () => {
  rememberOurName()
  saving.value = true
  try {
    const id = await StatementApi.create({
      channelPartyId: channel.value,
      asOfDate: form.asOfDate,
      ourName: form.ourName || undefined
    })
    message.success('已生成对账单')
    await load()
    current.value = await StatementApi.get(id)
    previewData.value = undefined
    emit('changed')
  } finally {
    saving.value = false
  }
}

const print = () => {
  const html = viewRef.value?.html?.()
  const title = current.value?.statementNo || '对账单预览'
  if (!html || !printStatement(html, title)) message.warning('浏览器拦截了弹出窗口，请允许后重试')
}

const copyText = async () => {
  const data = current.value?.snapshot || previewData.value
  if (!data) return
  const lines = [
    `【对账单 ${data.statementNo}】${data.ourName} — ${data.channelName}，截至 ${data.asOfDate}`,
    ...data.projects.map(
      (row, index) =>
        `${index + 1}. ${row.name}：开发成本差额 ${yuan(row.costGap)}，实际收款差额 ${yuan(row.collectionGap)}，小计 ${yuan(row.subtotal)}`
    ),
    `差额合计 ${yuan(data.totals.owed)}，已还 ${yuan(data.totals.repaid)}，尚欠 ${yuan(data.totals.outstanding)} 元`,
    `留存利润余额（单独列示，不抵扣）${yuan(data.retained.balance)} 元`
  ]
  const ok = await copyPlainText(lines.join('\n'))
  if (ok) message.success('已复制，可直接粘贴到微信')
  else message.warning('浏览器不允许复制，请手动选择文字')
}

const refreshCurrent = async () => {
  if (current.value) current.value = await StatementApi.get(current.value.id)
  await load()
  emit('changed')
}

const mark = async (status: 'sent') => {
  await StatementApi.status({ id: current.value!.id, status })
  message.success('已标记')
  await refreshCurrent()
}

const confirmVisible = ref(false)
const confirmForm = reactive({ confirmBy: '', confirmedDate: today(), fileIds: '' })
const submitConfirm = async () => {
  await StatementApi.status({
    id: current.value!.id,
    status: 'confirmed',
    confirmBy: confirmForm.confirmBy || undefined,
    confirmedDate: confirmForm.confirmedDate,
    fileIds: confirmForm.fileIds || undefined
  })
  confirmVisible.value = false
  message.success('已记录对方确认')
  await refreshCurrent()
}

const dispute = async () => {
  const { value } = await ElMessageBox.prompt('对方对哪些项目有异议？', '记录异议', {
    inputType: 'textarea',
    inputValidator: (v) => !!v?.trim() || '请填写异议内容'
  })
  await StatementApi.status({ id: current.value!.id, status: 'disputed', note: value.trim() })
  message.success('已记录异议，改正后请重新生成对账单')
  await refreshCurrent()
}

const voidIt = async () => {
  await message.dangerConfirm('作废后这份对账单不能再修改，也不可恢复。', {
    title: '作废这份对账单？',
    action: '作废'
  })
  const voidedId = current.value!.id
  await StatementApi.status({ id: voidedId, status: 'void' })
  message.success('已作废')
  await refreshCurrent()
  // 刚作废这份已经不能再用：自动跳到同一渠道最新一份仍有效的对账单，省得人自己去列表里找
  if (current.value?.id === voidedId) {
    const next = statements.value.find((item) => item.id !== voidedId && item.status !== 'void')
    if (next) {
      await open(next)
    } else {
      current.value = undefined
    }
  }
}
</script>

<style scoped>
.st-new {
  margin-bottom: 10px;
  padding: 10px 12px 2px;
  border-radius: 8px;
  background: var(--el-fill-color-light);
}

.st-new__form :deep(.el-form-item) {
  margin-bottom: 8px;
}

.st-tip,
.st-muted {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.st-tip {
  margin-bottom: 8px;
}

.st-warn {
  font-size: 12px;
  color: var(--el-color-warning-dark-2);
}

.st-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin: 12px 0 8px;
}

.st-paper {
  overflow: auto;
  background: var(--el-bg-color);
  border: 0.5px solid var(--el-border-color-lighter);
  border-radius: 6px;
}

/* 打印时对账单必须保持纸白，不随夜间令牌变深 */
@media print {
  .st-paper {
    background: #fff;
  }
}
</style>
