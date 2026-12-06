<template>
  <Drawer v-model="visible" :title="drawerTitle" width="560">
    <div v-loading="loading">
      <!-- 价格与结算：合并自原「价格与结算」抽屉，价格与凭证在同一处维护 -->
      <div v-if="showPrice" v-hasPermi="['channel:opportunity:update']" class="price-block">
        <el-form :model="priceForm" label-position="top">
          <el-form-item label="成本价">
            <el-input v-model="priceForm.costPrice" placeholder="我们报的开发成本，不知道就留空" clearable>
              <template #append>元</template>
            </el-input>
            <div v-if="costWan" class="mt-2px text-12px text-[var(--el-text-color-secondary)]">
              = {{ costWan }}
            </div>
          </el-form-item>
          <el-form-item label="约定价">
            <el-input
              v-model="priceForm.agreedPrice"
              placeholder="电信约定给我们的价格，不知道就留空"
              clearable
            >
              <template #append>元</template>
            </el-input>
          </el-form-item>
          <el-form-item label="结算方式">
            <el-select v-model="priceForm.settlementMethod" placeholder="未知" clearable class="!w-full">
              <el-option
                v-for="item in SETTLEMENT_OPTIONS"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="回款通道">
            <PartySelect
              v-model="priceForm.collectionPartyId"
              placeholder="经谁回款，如季总；直接回款留空"
            />
          </el-form-item>
        </el-form>
        <div class="price-hint">
          开发成本差额 = 成本价 − 约定价；实际收款差额 = 约定价 − 合同价 −
          签约时被扣的通道费。价格留空时使用确认报价里的我方成本 / 给渠道结算价。
        </div>
        <el-button class="mt-10px" type="primary" :loading="priceSaving" @click="savePrice">
          保存价格与结算
        </el-button>
        <el-divider content-position="left">价格凭证</el-divider>
      </div>

      <div class="evidence-tip">
        约定价多半是在微信、电话里谈的。把聊天原文或截图存下来，对账时会显示「有凭证」。保存后原文不能再改。
      </div>
      <el-empty v-if="!items.length && !adding" description="还没有凭证" :image-size="60" />
      <div v-for="item in items" :key="item.id" class="evidence">
        <div class="evidence-head">
          <el-tag size="small">{{ priceLabel(item.priceType) }}</el-tag>
          <b>{{ formatAmount(item.amount, '') }}</b>
          <el-tag size="small" type="success" effect="plain">{{
            evidenceLabel(item.evidenceType)
          }}</el-tag>
          <span class="evidence-date">{{ item.occurredDate }}</span>
          <span v-if="item.counterpart" class="evidence-date">· {{ item.counterpart }}</span>
          <el-tag v-if="item.mismatch" size="small" type="warning">与商机现价不一致</el-tag>
          <el-button
            link
            type="danger"
            size="small"
            class="ml-auto"
            v-hasPermi="['channel:debt:delete']"
            @click="remove(item)"
            >删除</el-button
          >
        </div>
        <div v-if="item.content" class="evidence-content">{{ item.content }}</div>
        <ChannelAttachment v-if="item.fileIds" :value="item.fileIds" />
        <div class="evidence-hash">
          哈希 {{ item.contentHash.slice(0, 16) }}…
          <template v-if="item.stampedTime">
            · 已存证 {{ String(item.stampedTime).replace('T', ' ').slice(0, 16) }}
            <el-button link size="small" type="primary" @click="verify(item)">核验</el-button>
          </template>
          <el-button
            v-else
            link
            size="small"
            type="primary"
            v-hasPermi="['channel:debt:create']"
            @click="stamp(item)"
          >
            存证
          </el-button>
        </div>
      </div>

      <!-- 9. 约定价确认函：生成 → 发给对方 → 对方回复确认后存为凭证 -->
      <div v-if="letterMode" class="evidence-form">
        <div class="evidence-tip"
          >复制下面的确认函发给对方；对方回复确认后，填确认人并存为凭证。</div
        >
        <el-input v-model="letter" type="textarea" :rows="9" />
        <el-form :model="confirmForm" label-width="88px" class="mt-10px">
          <el-form-item label="确认人" required>
            <el-input
              v-model="confirmForm.confirmer"
              placeholder="对方回复确认的人"
              maxlength="100"
            />
          </el-form-item>
          <el-form-item label="确认方式">
            <el-radio-group v-model="confirmForm.evidenceType">
              <el-radio-button value="chat">聊天回复</el-radio-button>
              <el-radio-button value="document">盖章/文件</el-radio-button>
            </el-radio-group>
          </el-form-item>
        </el-form>
      </div>

      <el-form v-if="adding" :model="form" label-position="top" class="evidence-form">
        <el-form-item label="价格类型" required>
          <el-radio-group v-model="form.priceType">
            <el-radio-button v-for="item in PRICE_TYPES" :key="item.value" :value="item.value">{{
              item.label
            }}</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="价格" required>
          <el-input v-model="form.amount" placeholder="凭证里说的价格">
            <template #append>元</template>
          </el-input>
          <div v-if="amountWan" class="mt-2px text-12px text-[var(--el-text-color-secondary)]">
            = {{ amountWan }}
          </div>
        </el-form-item>
        <el-form-item label="凭证类型" required>
          <el-select v-model="form.evidenceType" class="!w-full">
            <el-option
              v-for="item in EVIDENCE_TYPES"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="谈定日期" required>
          <el-date-picker
            v-model="form.occurredDate"
            type="date"
            value-format="YYYY-MM-DD"
            class="!w-full"
          />
        </el-form-item>
        <el-form-item label="对方经办人">
          <el-input v-model="form.counterpart" placeholder="如：王科长" maxlength="100" />
        </el-form-item>
        <el-form-item label="原文">
          <el-input
            v-model="form.content"
            type="textarea"
            :rows="4"
            placeholder="粘贴聊天或邮件原文"
          />
        </el-form-item>
        <el-form-item label="截图/附件">
          <ChannelUploadFile v-model="form.fileIds" :limit="10" />
        </el-form-item>
        <el-form-item v-if="form.priceType !== 'contract'" label="">
          <el-checkbox v-model="form.updatePrice"
            >同时把商机的{{ priceLabel(form.priceType) }}改成这个价格</el-checkbox
          >
        </el-form-item>
      </el-form>
    </div>
    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
      <template v-if="letterMode">
        <el-button @click="copyLetter">复制确认函</el-button>
        <el-button type="primary" :loading="saving" @click="confirmLetter"
          >对方已确认，存为凭证</el-button
        >
      </template>
      <template v-else-if="!adding">
        <el-button
          v-if="prices.agreed != null"
          v-hasPermi="['channel:debt:create']"
          @click="startLetter"
        >
          生成确认函
        </el-button>
        <el-button type="primary" v-hasPermi="['channel:debt:create']" @click="startAdd">
          添加凭证
        </el-button>
      </template>
      <el-button v-else type="primary" :loading="saving" @click="submit">保存凭证</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { generateUUID } from '@/utils'
import {
  EVIDENCE_TYPES,
  EvidenceApi,
  PRICE_TYPES,
  PriceEvidence,
  evidenceLabel,
  priceLabel
} from '@/api/channel/evidence'
import { OpportunityApi } from '@/api/channel/opportunity'
import { PriceConfirmApi } from '@/api/channel/priceconfirm'
import { EvidenceProofApi } from '@/api/channel/evidenceproof'
import { SETTLEMENT_OPTIONS } from '@/api/channel/debt'
import { formatAmount, formatAmountWan } from '../components/useChannelFormat'
import ChannelUploadFile from '../components/ChannelUploadFile.vue'
import ChannelAttachment from '../components/ChannelAttachment.vue'
import PartySelect from './PartySelect.vue'

/**
 * 某个项目的价格凭证：查看、添加、删除；生成约定价确认函；存证与核验。
 * showPrice=true 时同一抽屉里还维护成本价 / 约定价 / 结算方式 / 回款通道（项目详情合并入口用）。
 */
defineOptions({ name: 'ChannelEvidenceDialog' })

const props = defineProps<{ showPrice?: boolean }>()

const emit = defineEmits<{ success: [] }>()
const message = useMessage()
const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const adding = ref(false)
const opportunityId = ref<number>()
const name = ref('')
const items = ref<PriceEvidence[]>([])
const prices = reactive<{ cost?: number | null; agreed?: number | null }>({})

const drawerTitle = computed(() => (props.showPrice ? '价格与凭证 · ' : '价格凭证 · ') + name.value)

/** ===== 价格与结算（合并自 PriceDialog，保存逻辑保持一致） ===== */
const priceSaving = ref(false)
const lockVersion = ref(0)
const text = (value: unknown) => (value === null || value === undefined ? '' : String(value))
const priceForm = reactive<{
  costPrice: string
  agreedPrice: string
  settlementMethod?: string | null
  collectionPartyId?: number | null
}>({ costPrice: '', agreedPrice: '' })
const priceOriginal = reactive<{
  costPrice: string
  agreedPrice: string
  settlementMethod?: string | null
  collectionPartyId?: number | null
}>({ costPrice: '', agreedPrice: '' })

/** 金额实时换算成「万」，避免用户数位数（25 的表单规范） */
const costWan = computed(() => {
  const raw = priceForm.costPrice
  const num = Number(raw)
  if (!raw || Number.isNaN(num)) return ''
  return formatAmountWan(num)
})

const parsePrice = (value: string) => {
  const raw = String(value ?? '')
    .replace(/,/g, '')
    .trim()
  if (!raw) return null
  const n = Number(raw)
  return Number.isNaN(n) || n < 0 ? undefined : n
}

const savePrice = async () => {
  const costPrice = parsePrice(priceForm.costPrice)
  const agreedPrice = parsePrice(priceForm.agreedPrice)
  if (costPrice === undefined || agreedPrice === undefined) {
    message.warning('价格需为不小于 0 的数字')
    return
  }
  const pricesChanged =
    parsePrice(priceOriginal.costPrice) !== costPrice ||
    parsePrice(priceOriginal.agreedPrice) !== agreedPrice
  const settlementChanged =
    (priceOriginal.settlementMethod ?? null) !== (priceForm.settlementMethod ?? null) ||
    (priceOriginal.collectionPartyId ?? null) !== (priceForm.collectionPartyId ?? null)
  priceSaving.value = true
  try {
    let version = lockVersion.value
    if (pricesChanged) {
      await OpportunityApi.updatePrices({
        id: opportunityId.value!,
        lockVersion: version,
        costPrice,
        agreedPrice
      })
      version++
    }
    if (settlementChanged) {
      await OpportunityApi.updateSettlement({
        id: opportunityId.value!,
        lockVersion: version,
        settlementMethod: priceForm.settlementMethod || null,
        collectionPartyId: priceForm.collectionPartyId || null
      })
    }
    message.success('已保存')
    priceOriginal.costPrice = text(costPrice)
    priceOriginal.agreedPrice = text(agreedPrice)
    priceOriginal.settlementMethod = priceForm.settlementMethod ?? null
    priceOriginal.collectionPartyId = priceForm.collectionPartyId ?? null
    prices.cost = costPrice
    prices.agreed = agreedPrice
    emit('success')
  } finally {
    priceSaving.value = false
  }
}

/** 金额实时换算成「万」，避免用户数位数（25 的表单规范） */
const form = reactive({
  priceType: 'agreed' as 'agreed' | 'cost' | 'contract',
  amount: '',
  evidenceType: 'chat',
  occurredDate: '',
  counterpart: '',
  content: '',
  fileIds: '',
  updatePrice: true,
  /** 幂等键：同一次存证重复提交只落一笔（后端按它去重） */
  requestKey: ''
})

const amountWan = computed(() => {
  const raw = form.amount
  const num = Number(raw)
  if (!raw || Number.isNaN(num)) return ''
  return formatAmountWan(num)
})

const today = () => {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

const load = async () => {
  loading.value = true
  try {
    items.value = await EvidenceApi.list(opportunityId.value!)
  } finally {
    loading.value = false
  }
}

const open = async (id: number, opportunityName?: string) => {
  opportunityId.value = id
  name.value = opportunityName || ''
  adding.value = false
  letterMode.value = false
  visible.value = true
  const data = await OpportunityApi.getOpportunity(id)
  name.value = data.name || name.value
  prices.cost =
    data.costPrice === null || data.costPrice === undefined ? null : Number(data.costPrice)
  prices.agreed =
    data.agreedPrice === null || data.agreedPrice === undefined ? null : Number(data.agreedPrice)
  if (props.showPrice) {
    lockVersion.value = data.lockVersion ?? 0
    priceForm.costPrice = text(data.costPrice)
    priceForm.agreedPrice = text(data.agreedPrice)
    priceForm.settlementMethod = data.settlementMethod ?? null
    priceForm.collectionPartyId = data.collectionPartyId ?? null
    Object.assign(priceOriginal, { ...priceForm })
  }
  await load()
  if (!items.value.length && !props.showPrice) startAdd()
}
defineExpose({ open })

const letterMode = ref(false)
const letter = ref('')
const confirmForm = reactive<{ confirmer: string; evidenceType: 'chat' | 'document' }>({
  confirmer: '',
  evidenceType: 'chat'
})

const startLetter = async () => {
  letter.value = await PriceConfirmApi.letter(opportunityId.value!)
  Object.assign(confirmForm, { confirmer: '', evidenceType: 'chat' })
  adding.value = false
  letterMode.value = true
}

const copyLetter = async () => {
  try {
    await navigator.clipboard.writeText(letter.value)
    message.success('已复制，可直接粘贴到微信')
  } catch {
    message.warning('浏览器不允许复制，请手动选择文字')
  }
}

const confirmLetter = async () => {
  if (!confirmForm.confirmer.trim()) {
    message.warning('请填写确认人')
    return
  }
  saving.value = true
  try {
    await PriceConfirmApi.confirm({
      opportunityId: opportunityId.value!,
      confirmer: confirmForm.confirmer.trim(),
      evidenceType: confirmForm.evidenceType,
      letter: letter.value
    })
    message.success('已存为价格凭证')
    letterMode.value = false
    await load()
    emit('success')
  } finally {
    saving.value = false
  }
}

/** 54. 存证：把当前内容哈希加时间戳封存；之后可核验内容没被改过 */
const stamp = async (item: PriceEvidence) => {
  await EvidenceProofApi.stamp(item.id)
  message.success('已存证')
  await load()
}

const verify = async (item: PriceEvidence) => {
  const result = await EvidenceProofApi.verify(item.id)
  if (result.matched) message.success('核验通过：内容与存证时一致')
  else message.error('核验不通过：内容与存证时不一致')
}

const startAdd = () => {
  letterMode.value = false
  Object.assign(form, {
    priceType: 'agreed',
    amount: prices.agreed == null ? '' : String(prices.agreed),
    evidenceType: 'chat',
    occurredDate: today(),
    counterpart: '',
    content: '',
    fileIds: '',
    updatePrice: true,
    // 每次新开存证 = 新的一条；提交时复用，连点或超时重试不会存成两份
    requestKey: 'evidence-' + generateUUID()
  })
  adding.value = true
}

const submit = async () => {
  const amount = Number(String(form.amount).replace(/,/g, ''))
  if (form.amount === '' || Number.isNaN(amount) || amount < 0) {
    message.warning('请填写价格')
    return
  }
  if (
    !form.content.trim() &&
    (!form.fileIds || form.fileIds === '[]') &&
    form.evidenceType !== 'verbal'
  ) {
    message.warning('请粘贴原文或上传截图；只有口头约定可以都不填')
    return
  }
  saving.value = true
  try {
    await EvidenceApi.create({
      opportunityId: opportunityId.value!,
      priceType: form.priceType,
      amount,
      evidenceType: form.evidenceType,
      occurredDate: form.occurredDate,
      counterpart: form.counterpart || undefined,
      content: form.content || undefined,
      fileIds: form.fileIds || undefined,
      updatePrice: form.priceType !== 'contract' && form.updatePrice,
      requestKey: form.requestKey
    })
    message.success('已保存凭证')
    adding.value = false
    await load()
    emit('success')
  } finally {
    saving.value = false
  }
}

const remove = async (item: PriceEvidence) => {
  await message.dangerConfirm('删除后这条凭证不再显示，商机当前价格不受影响。这个操作会记进系统日志。', {
    title: '删除这条凭证？',
    action: '删除'
  })
  await EvidenceApi.delete(item.id)
  message.success('已删除')
  await load()
  emit('success')
}
</script>

<style scoped>
.price-block {
  margin-bottom: 4px;
}

.price-hint {
  margin-top: 2px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--el-text-color-secondary);
}

.evidence-tip {
  margin-bottom: 10px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--el-text-color-secondary);
}

.evidence {
  padding: 10px 0;
  border-top: 1px solid var(--el-border-color-extra-light);
}

.evidence-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  font-size: 13px;
}

.evidence-head b {
  font-variant-numeric: tabular-nums;
}

.evidence-date,
.evidence-hash {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.evidence-content {
  margin: 6px 0;
  padding: 8px 10px;
  border-radius: 6px;
  background: var(--el-fill-color-light);
  font-size: 12px;
  line-height: 1.6;
  white-space: pre-wrap;
}

.evidence-hash {
  margin-top: 4px;
}

.evidence-form {
  margin-top: 12px;
  padding-top: 12px;
  border-top: 1px dashed var(--el-border-color);
}
</style>
