<template>
  <Dialog v-model="visible" :title="'价格凭证 · ' + name" width="640px">
    <div v-loading="loading">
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
        <div class="evidence-hash">哈希 {{ item.contentHash.slice(0, 16) }}…</div>
      </div>

      <el-form v-if="adding" :model="form" label-width="88px" class="evidence-form">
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
      <el-button
        v-if="!adding"
        type="primary"
        v-hasPermi="['channel:debt:create']"
        @click="startAdd"
      >
        添加凭证
      </el-button>
      <el-button v-else type="primary" :loading="saving" @click="submit">保存凭证</el-button>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import {
  EVIDENCE_TYPES,
  EvidenceApi,
  PRICE_TYPES,
  PriceEvidence,
  evidenceLabel,
  priceLabel
} from '@/api/channel/evidence'
import { OpportunityApi } from '@/api/channel/opportunity'
import { formatAmount } from '../components/useChannelFormat'
import ChannelUploadFile from '../components/ChannelUploadFile.vue'
import ChannelAttachment from '../components/ChannelAttachment.vue'

/** 某个项目的价格凭证：查看、添加、删除 */
defineOptions({ name: 'ChannelEvidenceDialog' })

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
const form = reactive({
  priceType: 'agreed' as 'agreed' | 'cost' | 'contract',
  amount: '',
  evidenceType: 'chat',
  occurredDate: '',
  counterpart: '',
  content: '',
  fileIds: '',
  updatePrice: true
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
  visible.value = true
  const data = await OpportunityApi.getOpportunity(id)
  name.value = data.name || name.value
  prices.cost =
    data.costPrice === null || data.costPrice === undefined ? null : Number(data.costPrice)
  prices.agreed =
    data.agreedPrice === null || data.agreedPrice === undefined ? null : Number(data.agreedPrice)
  await load()
  if (!items.value.length) startAdd()
}
defineExpose({ open })

const startAdd = () => {
  Object.assign(form, {
    priceType: 'agreed',
    amount: prices.agreed == null ? '' : String(prices.agreed),
    evidenceType: 'chat',
    occurredDate: today(),
    counterpart: '',
    content: '',
    fileIds: '',
    updatePrice: true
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
      updatePrice: form.priceType !== 'contract' && form.updatePrice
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
  await message.confirm('删除这条凭证？')
  await EvidenceApi.delete(item.id)
  message.success('已删除')
  await load()
  emit('success')
}
</script>

<style scoped>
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
