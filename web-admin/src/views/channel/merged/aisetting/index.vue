<template>
  <div class="ai-setting">
    <section class="ai-setting__section">
      <div class="ai-setting__head">
        <b>接入与模型</b>
        <span>AI 服务的接入（API Key、地址、协议、代理）与它下面的模型，密钥加密存储</span>
      </div>
      <component :is="providerComp" />
    </section>

    <section class="ai-setting__section">
      <div class="ai-setting__head">
        <b>调用监控</b>
        <span>今天调了多少、花了多少 token、有没有失败</span>
      </div>
      <component :is="runComp" />
    </section>

    <section class="ai-setting__section">
      <div class="ai-setting__head">
        <b>问答记录</b>
        <span>老板问过的问题和当时的数（自动留痕，不用手动记）</span>
      </div>
      <component :is="qaComp" />
    </section>
  </div>
</template>

<script setup lang="ts">
import { loadChannelPage as load } from '../../components/mergedPage'

/**
 * AI 设置：一页到底，不再套二级页签。
 *
 * 按《界面优化方案》：
 *   上半「接入与模型」+ 下半「调用监控」；「工具调用」是代码生成的原始表，对人没用，去掉。
 *   「问答记录」保留（改成自动留痕），去掉手动的「记录问答」按钮。
 */
defineOptions({ name: 'ChannelAiSetting' })

const providerComp = load('aiprovider')
const runComp = load('airun')
const qaComp = load('qalog')
</script>

<style scoped>
.ai-setting {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.ai-setting__head {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 8px;
}

.ai-setting__head b {
  font-size: 15px;
}

.ai-setting__head span {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
