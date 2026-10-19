<template>
  <!-- eslint-disable-next-line vue/no-v-html -->
  <div class="amd" v-html="html"></div>
</template>

<script setup lang="ts">
import MarkdownIt from 'markdown-it'

/**
 * 助手回答的 Markdown 渲染。
 * 安全：不渲染原始 HTML（html: false），代码块全部转义；回答里可能带着导入表格里的原文，不能信任。
 * 流式输出时内容不断变长，未闭合的表格、列表照常按已到的部分渲染。
 */
defineOptions({ name: 'ChannelAgentMarkdown' })

const props = defineProps<{ content: string }>()

const md = new MarkdownIt({ html: false, linkify: false, breaks: true, typographer: false })

// 链接一律新窗口打开，且不带来源信息
const defaultLink = md.renderer.rules.link_open
md.renderer.rules.link_open = (tokens, idx, options, env, self) => {
  tokens[idx].attrSet('target', '_blank')
  tokens[idx].attrSet('rel', 'noopener noreferrer')
  return defaultLink
    ? defaultLink(tokens, idx, options, env, self)
    : self.renderToken(tokens, idx, options)
}
// 表格外包一层，窄抽屉里可以横向滚动
md.renderer.rules.table_open = () => '<div class="amd-table"><table>'
md.renderer.rules.table_close = () => '</table></div>'

const html = computed(() => md.render(props.content || ''))
</script>

<style scoped>
.amd {
  font-size: 15px;
  line-height: 1.75;
  color: var(--el-text-color-primary);
  word-break: break-word;
}

.amd :deep(> :first-child) {
  margin-top: 0;
}

.amd :deep(> :last-child) {
  margin-bottom: 0;
}

.amd :deep(p) {
  margin: 0 0 10px;
}

.amd :deep(strong) {
  font-weight: 600;
}

.amd :deep(h1),
.amd :deep(h2),
.amd :deep(h3),
.amd :deep(h4) {
  margin: 16px 0 6px;
  font-size: 14px;
  font-weight: 600;
  line-height: 1.5;
}

.amd :deep(h1),
.amd :deep(h2) {
  font-size: 15px;
}

.amd :deep(ul),
.amd :deep(ol) {
  margin: 0 0 10px;
  padding-left: 1.4em;
}

.amd :deep(li) {
  margin: 3px 0;
}

.amd :deep(li::marker) {
  color: var(--el-text-color-secondary);
}

.amd :deep(.amd-table) {
  margin: 4px 0 12px;
  overflow-x: auto;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
}

.amd :deep(table) {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
  font-variant-numeric: tabular-nums;
}

.amd :deep(th) {
  padding: 7px 12px;
  font-weight: 500;
  color: var(--el-text-color-secondary);
  text-align: left;
  white-space: nowrap;
  background: var(--el-fill-color-light);
}

.amd :deep(td) {
  padding: 7px 12px;
  border-top: 1px solid var(--el-border-color-lighter);
}

/* 右对齐的数字列不换行 */
.amd :deep(td[style*='right']),
.amd :deep(th[style*='right']) {
  white-space: nowrap;
}

.amd :deep(blockquote) {
  margin: 4px 0 12px;
  padding: 8px 12px;
  color: var(--el-text-color-regular);
  background: var(--el-color-warning-light-9);
  border-left: 3px solid var(--el-color-warning-light-3);
  border-radius: 0 6px 6px 0;
}

.amd :deep(blockquote p) {
  margin: 0;
}

.amd :deep(code) {
  padding: 1px 5px;
  font-size: 12.5px;
  background: var(--el-fill-color-light);
  border-radius: 4px;
}

.amd :deep(pre) {
  margin: 4px 0 12px;
  padding: 10px 12px;
  overflow-x: auto;
  background: var(--el-fill-color-light);
  border-radius: 8px;
}

.amd :deep(pre code) {
  padding: 0;
  background: none;
}

.amd :deep(hr) {
  margin: 14px 0;
  border: 0;
  border-top: 1px solid var(--el-border-color-lighter);
}

.amd :deep(a) {
  color: var(--el-color-primary);
  text-decoration: none;
}

.amd :deep(a:hover) {
  text-decoration: underline;
}

/* 输出中：末尾闪烁的光标（类似 DeepSeek / 豆包） */
.amd.is-typing :deep(> :last-child::after) {
  display: inline-block;
  width: 7px;
  height: 1.05em;
  margin-left: 2px;
  vertical-align: -0.15em;
  content: '';
  background: var(--el-color-primary);
  border-radius: 1px;
  animation: amd-caret 1s steps(1) infinite;
}

@keyframes amd-caret {
  50% {
    opacity: 0;
  }
}

@media (prefers-reduced-motion: reduce) {
  .amd.is-typing :deep(> :last-child::after) {
    animation: none;
  }
}
</style>
