<template>
  <!--
    E-46：开票台账「待补票号」快捷条。
    已开票但没填票号的行会卡住后续对账（票号是和税务/客户对下的唯一凭据），
    这里常驻一行「N 张票已开未填票号」，点开只列这些行，行内直接补票号回车保存。
  -->
  <div v-if="count > 0" class="ino" :class="{ 'is-open': open }">
    <button type="button" class="ino__head" @click="open = !open">
      <span class="ino__dot"></span>
      <span class="ino__text">
        <b>{{ count }}</b> 张票已开未填票号
        <span class="ino__hint">票号是跟客户和税务对账的唯一凭据，补上才能核销对平</span>
      </span>
      <span class="ino__toggle">{{ open ? '收起' : '逐张补票号' }}</span>
    </button>
    <div v-if="open" class="ino__list">
      <div v-for="row in rows" :key="row.id!" class="ino__row">
        <span class="ino__name">{{ row.opportunityName || '未命名商机' }}</span>
        <span class="ino__amount">{{ formatWan(row.amount) }}</span>
        <span class="ino__date">{{ row.issuedDate || '—' }}</span>
        <el-input
          v-model="drafts[row.id!]"
          size="small"
          class="ino__input"
          :placeholder="`票号（${row.code || row.id}）`"
          
          @keydown.enter.prevent="submit(row)"
        />
        <el-button
          size="small"
          type="primary"
          :loading="savingId === row.id"
          :disabled="!drafts[row.id!]?.trim()"
          @click="submit(row)"
        >
          保存
        </el-button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { InvoiceApi, type Invoice } from '@/api/channel/invoice'
import { formatWan } from '../components/useChannelFormat'

defineOptions({ name: 'InvoiceNoQuickFix' })

const props = defineProps<{
  /** 当前页的全部发票 */
  invoices: Invoice[]
  canUpdate: boolean
}>()

const emit = defineEmits<{ (e: 'saved'): void }>()

const message = useMessage()
const open = ref(false)
const drafts = reactive<Record<number, string>>({})
const savingId = ref<number>()

/** 已开票（issued）但票号空着的行 */
const rows = computed(() =>
  props.invoices
    .filter((row) => row.status === 'issued' && !String(row.invoiceNo ?? '').trim())
    .map((row) => row as Invoice & { opportunityName?: string })
)
const count = computed(() => rows.value.length)

const submit = async (row: Invoice) => {
  const invoiceNo = (drafts[row.id!] ?? '').trim()
  if (!invoiceNo || savingId.value) return
  savingId.value = row.id
  try {
    await InvoiceApi.updateInvoiceNo(row.id!, row.lockVersion ?? 0, invoiceNo)
    delete drafts[row.id!]
    message.success('票号已补')
    emit('saved')
  } finally {
    savingId.value = undefined
  }
}
</script>

<style scoped lang="scss">
.ino {
  margin-bottom: 10px;
  border: 1px solid var(--el-color-warning-light-5);
  border-radius: 8px;
  background: var(--el-color-warning-light-9);
  overflow: hidden;

  &.is-open {
    border-color: var(--el-color-warning-light-3);
  }
}

.ino__head {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  padding: 8px 12px;
  text-align: left;
  background: transparent;
  border: none;
  cursor: pointer;
  font-size: 13px;
}

.ino__dot {
  flex: none;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--el-color-warning);
}

.ino__text {
  flex: 1;
  min-width: 0;
  color: var(--el-color-warning-dark-2);

  b {
    font-variant-numeric: tabular-nums;
  }
}

.ino__hint {
  margin-left: 6px;
  color: var(--el-text-color-secondary);
}

.ino__toggle {
  flex: none;
  font-size: 12px;
  color: var(--el-color-primary);
}

.ino__list {
  padding: 0 12px 8px;
  border-top: 1px solid var(--el-color-warning-light-7);
}

.ino__row {
  display: grid;
  grid-template-columns: minmax(140px, 1.4fr) 100px 96px minmax(160px, 1fr) auto;
  gap: 8px;
  align-items: center;
  padding: 6px 0;
  font-size: 13px;
}

.ino__name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ino__amount,
.ino__date {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
  text-align: right;
}
</style>
