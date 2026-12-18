<template>
  <Drawer
    :model-value="configVisible"
    :title="configDrawerTitle"
    width="560px"
    @update:model-value="(v) => emit('update:configVisible', v)"
  >
    <el-form :model="configForm" label-width="110px">
      <el-form-item label="名称" required><el-input v-model="configForm.name" /></el-form-item>
      <el-form-item label="供应商预设">
        <el-select
          v-model="configPresetKey"
          clearable
          class="!w-full"
          placeholder="选常见供应商，自动填平台与接口地址"
          @change="onPresetChange"
        >
          <el-option
            v-for="item in PROVIDER_PRESETS"
            :key="item.key"
            :label="item.label"
            :value="item.key"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="接口地址">
        <el-input
          v-model="configForm.apiUrl"
          placeholder="留空用平台默认；OpenAI 兼容填到域名即可"
        />
      </el-form-item>
      <el-form-item label="API Key">
        <el-input v-model="configForm.apiKey" placeholder="留空表示不修改" show-password />
      </el-form-item>
      <el-form-item label="状态">
        <el-switch v-model="configForm.status" :active-value="1" :inactive-value="0" />
      </el-form-item>
      <el-form-item label="备注"><el-input v-model="configForm.remark" /></el-form-item>

      <el-collapse v-model="configAdvancedOpen" class="adv-collapse">
        <el-collapse-item name="adv" title="高级设置">
          <el-form-item label="平台" required>
            <el-select v-model="configForm.platform" class="!w-full">
              <el-option
                v-for="item in AI_PLATFORMS"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="文本协议">
            <el-input
              v-model="configForm.textProtocol"
              placeholder="如 openai_chat / openai_responses，留空用默认"
            />
          </el-form-item>
          <el-form-item label="OpenAI 补 /v1">
            <el-switch v-model="configForm.autoAppendV1Path" />
          </el-form-item>
          <el-form-item label="代理类型">
            <el-select
              v-model="configForm.proxyType"
              clearable
              class="!w-full"
              placeholder="不启用"
            >
              <el-option label="HTTP" value="http" />
              <el-option label="SOCKS5" value="socks5" />
            </el-select>
          </el-form-item>
          <template v-if="configForm.proxyType">
            <el-form-item label="代理主机"
              ><el-input v-model="configForm.proxyHost"
            /></el-form-item>
            <el-form-item label="代理端口"
              ><el-input v-model.number="configForm.proxyPort"
            /></el-form-item>
            <el-form-item label="代理用户名"
              ><el-input v-model="configForm.proxyUsername"
            /></el-form-item>
            <el-form-item label="代理密码">
              <el-input v-model="configForm.proxyPassword" show-password />
            </el-form-item>
          </template>
        </el-collapse-item>
      </el-collapse>
    </el-form>
    <template #footer>
      <el-button @click="emit('update:configVisible', false)">取消</el-button>
      <el-button type="primary" :loading="saving" @click="saveConfig">保存</el-button>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import { AI_PLATFORMS, PROVIDER_PRESETS } from '@/api/channel/aiprovider'
import { useAiProvider } from './useAiProvider'

/**
 * 接入配置抽屉（从 aiprovider/index.vue 机械抽出）：名称 / 平台 / 接口地址 / API Key / 代理与高级设置。
 * 表单与保存逻辑沿用 useAiProvider，密钥输入保持 show-password，不落任何日志。
 */
defineOptions({ name: 'AiProviderConfigDrawer' })

const props = defineProps<{
  configVisible: boolean
  aiProvider: ReturnType<typeof useAiProvider>
}>()
const emit = defineEmits<{ 'update:configVisible': [v: boolean] }>()

const {
  configForm,
  configDrawerTitle,
  configPresetKey,
  configAdvancedOpen,
  onPresetChange,
  saveConfig,
  saving
} = props.aiProvider
</script>

<style scoped>
.adv-collapse {
  margin-top: 8px;
  border-top: 1px solid var(--el-border-color-lighter);
}

.adv-collapse :deep(.el-collapse-item__header) {
  font-weight: 600;
  color: var(--el-text-color-regular);
}
</style>
