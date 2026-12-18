<template>
  <ContentWrap>
    <div class="mb-8px text-13px text-[var(--el-text-color-secondary)]">
      谈完价一键生成简短确认函，对方回复确认后存为价格凭证。
    </div>
    <div class="flex flex-wrap items-center gap-8px">
      <ChannelOpportunitySelect v-model="opportunityId" style="width: 320px" />
      <el-button
        type="primary"
        :loading="loading"
        @click="generate"
        v-hasPermi="['channel:debt:query']"
      >
        生成确认函
      </el-button>
    </div>
  </ContentWrap>

  <Drawer v-model="visible" title="约定价确认函" width="620px">
    <el-input v-model="letter" type="textarea" :rows="12" readonly />
    <div class="mt-12px flex items-center gap-8px">
      <el-button @click="copy">复制</el-button>
    </div>
    <el-divider />
    <el-form :model="confirmForm" label-width="90px">
      <el-form-item label="确认人" required>
        <el-input v-model="confirmForm.confirmer" placeholder="对方回复确认的人" maxlength="100" />
      </el-form-item>
      <el-form-item label="凭证类型">
        <el-select v-model="confirmForm.evidenceType" class="!w-full">
          <el-option label="文件" value="document" />
          <el-option label="聊天" value="chat" />
        </el-select>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
      <el-button
        type="primary"
        :loading="saving"
        @click="confirm"
        v-hasPermi="['channel:debt:create']"
      >
        标记已确认并存为凭证
      </el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { PriceConfirmApi } from '@/api/channel/priceconfirm'
import { copyPlainText } from '../components/useChannelFormat'
import ChannelOpportunitySelect from '../components/OpportunitySelect.vue'

defineOptions({ name: 'ChannelPriceConfirm' })

const message = useMessage()
const opportunityId = ref<number>()
const letter = ref('')
const loading = ref(false)
const saving = ref(false)
const visible = ref(false)
const confirmForm = reactive<{ confirmer: string; evidenceType: 'document' | 'chat' }>({
  confirmer: '',
  evidenceType: 'document'
})

const generate = async () => {
  if (!opportunityId.value) {
    message.warning('请选择商机')
    return
  }
  loading.value = true
  try {
    letter.value = await PriceConfirmApi.letter(opportunityId.value)
    visible.value = true
  } finally {
    loading.value = false
  }
}

const copy = async () => {
  const ok = await copyPlainText(letter.value)
  if (ok) message.success('已复制确认函')
  else message.warning('浏览器不允许复制，请手动选择文字')
}

const confirm = async () => {
  if (!opportunityId.value || !confirmForm.confirmer.trim()) {
    message.warning('请填写确认人')
    return
  }
  saving.value = true
  try {
    await PriceConfirmApi.confirm({
      opportunityId: opportunityId.value,
      confirmer: confirmForm.confirmer.trim(),
      evidenceType: confirmForm.evidenceType,
      letter: letter.value
    })
    message.success('已存为价格凭证')
    visible.value = false
  } finally {
    saving.value = false
  }
}
</script>
