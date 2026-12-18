<template>
  <ContentWrap>
    <div class="mb-8px flex items-center justify-between">
      <div class="flex items-center gap-8px">
        <el-date-picker
          v-model="year"
          type="year"
          value-format="YYYY"
          placeholder="选择年度"
          class="!w-140px"
        />
      </div>
      <el-button
        type="primary"
        plain
        @click="openForm()"
        v-hasPermi="['channel:annual-target:create']"
      >
        <Icon icon="ep:plus" class="mr-5px" />新增目标
      </el-button>
    </div>

    <el-skeleton v-if="firstLoading" :rows="8" animated />
    <el-table v-else v-loading="loading" :data="progress" :stripe="true">
      <el-table-column label="对象" min-width="180">
        <template #default="{ row }">
          {{ row.userName || '全公司' }} · {{ row.channelName || '不限渠道' }}
        </template>
      </el-table-column>
      <el-table-column label="签约" min-width="220">
        <template #default="{ row }">
          <div>{{ formatWan(row.signedAmount) }} / {{ formatWan(row.signTarget) }}</div>
          <el-progress :percentage="percent(row.signRate)" :stroke-width="8" />
          <!-- 差多少才够：百分比看不出「还差多少万」，而那是要不要冲刺的唯一依据 -->
          <div class="target-gap">{{ gapText(row.signedAmount, row.signTarget) }}</div>
        </template>
      </el-table-column>
      <el-table-column label="回款" min-width="220">
        <template #default="{ row }">
          <div>{{ formatWan(row.receivedAmount) }} / {{ formatWan(row.receiptTarget) }}</div>
          <el-progress :percentage="percent(row.receiptRate)" :stroke-width="8" />
          <div class="target-gap">{{ gapText(row.receivedAmount, row.receiptTarget) }}</div>
        </template>
      </el-table-column>
      <el-table-column label="追欠" min-width="220">
        <template #default="{ row }">
          <div
            >{{ formatWan(row.debtRecoveredAmount) }} / {{ formatWan(row.debtTarget) }}</div
          >
          <el-progress :percentage="percent(row.debtRate)" :stroke-width="8" />
          <div class="target-gap">{{ gapText(row.debtRecoveredAmount, row.debtTarget) }}</div>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="140" align="center" fixed="right">
        <template #default="{ row }">
          <el-button
            link
            type="primary"
            @click="openForm(row)"
            v-hasPermi="['channel:annual-target:update']"
            >编辑</el-button
          >
          <el-button
            link
            type="danger"
            @click="remove(row)"
            v-hasPermi="['channel:annual-target:delete']"
            >删除</el-button
          >
        </template>
      </el-table-column>
      <template #empty><el-empty description="还没有年度目标" :image-size="80" /></template>
    </el-table>
  </ContentWrap>

  <Drawer v-model="visible" title="年度目标" width="480px">
    <el-form :model="form" label-width="90px">
      <el-form-item label="年度" required>
        <el-date-picker v-model="form.year" type="year" value-format="YYYY" class="!w-full" />
      </el-form-item>
      <el-form-item label="用户">
        <UserSelect v-model="form.userId" placeholder="留空即全公司" />
      </el-form-item>
      <el-form-item label="渠道">
        <ChannelPartySelect v-model="form.channelPartyId" placeholder="留空即不限渠道" />
      </el-form-item>
      <el-form-item label="签约目标">
        <el-input v-model="form.signTarget"><template #append>元</template></el-input>
      </el-form-item>
      <el-form-item label="回款目标">
        <el-input v-model="form.receiptTarget"><template #append>元</template></el-input>
      </el-form-item>
      <el-form-item label="追欠目标">
        <el-input v-model="form.debtTarget"><template #append>元</template></el-input>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { AnnualTarget, AnnualTargetApi, AnnualTargetProgress } from '@/api/channel/annualtarget'
import UserSelect from '../components/UserSelect.vue'
import ChannelPartySelect from '../debt/PartySelect.vue'
import { formatAmount, formatWan } from '../components/useChannelFormat'

defineOptions({ name: 'ChannelAnnualTarget' })

const message = useMessage()
const year = ref(String(new Date().getFullYear()))
const progress = ref<AnnualTargetProgress[]>([])
const loading = ref(false)
/** 首次加载用骨架屏，之后的翻页/筛选还用表格自带的 loading（规则 04） */
const firstLoading = ref(true)
const visible = ref(false)
const saving = ref(false)
const form = reactive<AnnualTarget>({
  year: Number(year.value),
  userId: null,
  channelPartyId: null,
  signTarget: '',
  receiptTarget: '',
  debtTarget: ''
})

const percent = (rate?: number | null) =>
  rate == null ? 0 : Math.min(100, Math.max(0, Number(rate)))

/**
 * 离目标还差多少：够了就写「已达成本期目标」，没够写「还差 X」。
 * 按分做差（×100 取整再除），避免浮点尾差把「刚好达标」写成差 0.01。
 */
const gapText = (actual?: number | null, target?: number | null): string => {
  if (target == null || Number(target) <= 0) return '未设目标'
  const gapCents = Math.round(Number(target) * 100) - Math.round(Number(actual ?? 0) * 100)
  if (gapCents <= 0) return '已达成'
  return `还差 ${formatAmount(gapCents / 100, '')}`
}

const toNumber = (value: any): number | null => {
  if (value === undefined || value === null || value === '') return null
  const num = Number(String(value).replace(/,/g, ''))
  return Number.isNaN(num) ? null : num
}

const load = async () => {
  loading.value = true
  try {
    progress.value = await AnnualTargetApi.progress(Number(year.value))
  } finally {
    loading.value = false
    firstLoading.value = false
  }
}

const openForm = (row?: AnnualTargetProgress) => {
  Object.assign(form, {
    id: row?.id,
    year: row?.year ?? Number(year.value),
    userId: row?.userId ?? null,
    channelPartyId: row?.channelPartyId ?? null,
    signTarget: row?.signTarget ?? '',
    receiptTarget: row?.receiptTarget ?? '',
    debtTarget: row?.debtTarget ?? ''
  })
  visible.value = true
}

const submit = async () => {
  if (!form.year) {
    message.warning('请选择年度')
    return
  }
  saving.value = true
  try {
    const data: AnnualTarget = {
      ...form,
      year: Number(form.year),
      signTarget: toNumber(form.signTarget),
      receiptTarget: toNumber(form.receiptTarget),
      debtTarget: toNumber(form.debtTarget)
    }
    if (form.id) await AnnualTargetApi.update(data)
    else await AnnualTargetApi.create(data)
    message.success('已保存')
    visible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

const remove = async (row: AnnualTargetProgress) => {
  await message.dangerConfirm('删除后这条年度目标不可恢复。', {
    title: '删除这个年度目标？',
    action: '删除'
  })
  await AnnualTargetApi.remove(row.id!)
  message.success('已删除')
  await load()
}

// 换年度自动刷新进度
watch(year, () => load())
onMounted(load)
</script>

<style lang="scss" scoped>
.target-gap {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}
</style>
