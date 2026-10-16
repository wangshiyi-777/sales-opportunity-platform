<template>
  <ContentWrap>
    <div class="mb-8px text-13px text-[var(--el-text-color-secondary)]">
      把系统内的欠款/项目清单导出为
      Excel，列与原表一致：项目、客户、渠道、成本价、约定价、合同价、开发成本差额、实际收款差额、已收、留存利润。
    </div>
    <el-form :model="query" label-width="90px" class="max-w-560px">
      <el-form-item label="渠道">
        <ChannelPartySelect v-model="query.channelPartyId" placeholder="留空即导出全部渠道" />
      </el-form-item>
      <el-form-item>
        <el-button
          type="primary"
          :loading="exporting"
          v-hasPermi="['channel:export:debt']"
          @click="handleExport"
        >
          <Icon icon="ep:download" class="mr-5px" /> 导出 Excel
        </el-button>
      </el-form-item>
    </el-form>
  </ContentWrap>
</template>

<script setup lang="ts">
import download from '@/utils/download'
import { ChannelExportApi } from '@/api/channel/export'
import ChannelPartySelect from '../debt/PartySelect.vue'

defineOptions({ name: 'ChannelExport' })

const message = useMessage()
const exporting = ref(false)
const query = reactive<{ channelPartyId: number | null }>({ channelPartyId: null })

const handleExport = async () => {
  try {
    await message.exportConfirm()
  } catch {
    return
  }
  exporting.value = true
  try {
    const data = await ChannelExportApi.exportDebt(query.channelPartyId ?? undefined)
    download.excel(data, '欠款项目清单.xls')
  } catch {
    message.error('导出失败，请稍后重试')
  } finally {
    exporting.value = false
  }
}
</script>
