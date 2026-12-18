<template>
  <ContentWrap>
    <div class="mb-8px text-13px text-[var(--el-text-color-secondary)]">
      全局税率用于含税/不含税口径换算，默认 6%。修改后对之后的换算生效，不影响已保存的数据。
    </div>
    <el-form :model="config" label-width="110px" class="max-w-560px" v-loading="loading">
      <el-form-item label="增值税率">
        <el-input v-model="config.taxRate" class="!w-200px">
          <template #append>%</template>
        </el-input>
      </el-form-item>
      <el-form-item label="说明">
        <el-input v-model="config.remark" maxlength="500" />
      </el-form-item>
      <el-form-item>
        <el-button
          type="primary"
          :loading="saving"
          v-hasPermi="['channel:tax:update']"
          @click="save"
        >
          保存
        </el-button>
      </el-form-item>
    </el-form>
  </ContentWrap>

  <ContentWrap class="mt-12px">
    <div class="mb-8px font-bold">含税 / 不含税换算</div>
    <el-form :model="convert" label-width="110px" class="max-w-560px">
      <el-form-item label="换算方向">
        <el-radio-group v-model="convert.mode">
          <el-radio-button value="incl">输入含税价</el-radio-button>
          <el-radio-button value="excl">输入不含税价</el-radio-button>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="金额">
        <el-input v-model="convert.amount" class="!w-200px" placeholder="请输入金额">
          <template #append>元</template>
        </el-input>
        <el-button class="ml-12px" type="primary" plain @click="doConvert">换算</el-button>
      </el-form-item>
    </el-form>
    <el-descriptions v-if="result" :column="2" border class="mt-8px max-w-560px">
      <el-descriptions-item label="不含税金额">{{
        formatMoneyExact(result.exclusiveAmount)
      }}</el-descriptions-item>
      <el-descriptions-item label="含税金额">{{
        formatMoneyExact(result.inclusiveAmount)
      }}</el-descriptions-item>
      <el-descriptions-item label="税额">{{
        formatMoneyExact(result.taxAmount)
      }}</el-descriptions-item>
      <el-descriptions-item label="税率">{{ result.taxRate }}%</el-descriptions-item>
    </el-descriptions>
  </ContentWrap>
</template>

<script setup lang="ts">
import { TaxApi, TaxConfig } from '@/api/channel/tax'
import { formatMoneyExact } from '@/views/channel/components/useChannelFormat'

defineOptions({ name: 'ChannelTax' })

const message = useMessage()
const loading = ref(false)
const saving = ref(false)
const config = reactive<TaxConfig>({ taxRate: 6, remark: '' })
const convert = reactive<{ mode: 'incl' | 'excl'; amount: string }>({ mode: 'incl', amount: '' })
const result = ref<Awaited<ReturnType<typeof TaxApi.convert>> | null>(null)

const getConfig = async () => {
  loading.value = true
  try {
    const data = await TaxApi.getConfig()
    config.taxRate = Number(data.taxRate)
    config.remark = data.remark ?? ''
  } finally {
    loading.value = false
  }
}

const save = async () => {
  const rate = Number(config.taxRate)
  if (Number.isNaN(rate) || rate < 0 || rate > 100) {
    message.warning('税率应为 0 到 100 之间的数字')
    return
  }
  saving.value = true
  try {
    await TaxApi.updateConfig({ taxRate: rate, remark: config.remark })
    message.success('已保存')
  } finally {
    saving.value = false
  }
}

const doConvert = async () => {
  const amount = Number(String(convert.amount).replace(/,/g, ''))
  if (Number.isNaN(amount) || amount < 0) {
    message.warning('请输入大于等于 0 的金额')
    return
  }
  result.value = await TaxApi.convert(amount, convert.mode)
}

onMounted(getConfig)
</script>
