<template>
  <MergedTabsPage :tabs="tabs" default-tab="export" />
</template>

<script setup lang="ts">
import MergedTabsPage from '../components/MergedTabsPage.vue'
import { loadChannelPage as load } from '../components/mergedPage'

/**
 * 工具箱（过渡态）。
 *
 * 新方案里这个入口整个取消：里面的东西要么删了、要么换到设置或项目页。
 * 现在先摘掉「已删」和「别处已有」的，剩下的等第 3、6 步有了新家再撤：
 *   中标公告、招投标日历 —— 依赖外网，删
 *   一句话问数据 —— 和对话助手重复，删
 *   每日简报 —— 首页就是简报
 *   老板只读视图 —— 和首页重复（现在从每日简报进，一起没了）
 *   月度复盘、数据自检、问答留痕 —— 别处已有
 *   交接包 —— 多人功能，先隐藏
 * 还留着的去处：导出中心 → 设置 › 导入与备份；发票照片识别 → 项目页 › 收（待接看图模型）；
 *             合同归档核对 → 项目页 › 签；分享链接 → 设置
 */
defineOptions({ name: 'ChannelToolbox' })

const tabs = [
  { key: 'export', label: '导出中心', comp: load('export') },
  { key: 'invoice-recognition', label: '发票照片识别', comp: load('invoicerecognition') },
  { key: 'contract-archive', label: '合同归档核对', comp: load('contractarchive') },
  { key: 'share-link', label: '分享链接', comp: load('sharelink') }
]
</script>
