<template>
  <section class="ap-form-group import-intro">
    <div class="ap-form-group__title">
      <ChIcon name="sparkles" :size="13" />
      <span>怎么识别</span>
      <span class="ap-form-group__hint">
        <ChBadge tone="cobalt" icon="dot">可反复导入，只补差额</ChBadge>
      </span>
    </div>
    <div class="import-intro__rows">
      <div class="import-intro__row">
        <ChIcon name="folder" :size="14" />
        <span
          >按「归属 + 客户名称 +
          项目名称」认同一个项目，重复导入按表更新三价、阶段、合同金额和开票收款。</span
        >
      </div>
      <div class="import-intro__row">
        <ChIcon name="alert-circle" :size="14" />
        <span>作废的项目、「培育中心」「短信服务费」页不导入；备注里的日期会拆成跟进记录。</span>
      </div>
      <div class="import-intro__row">
        <ChIcon name="check" :size="14" />
        <span
          >签约、中标、开票、收款日期用于合同和开票收款；识别不准的标「存疑」，展开行修正后会被记住。</span
        >
      </div>
    </div>
  </section>
</template>

<script setup lang="ts">
import ChIcon from '../components/ChIcon.vue'
import ChBadge from '../components/ChBadge.vue'

/** Excel 导入顶部「怎么识别」说明盒（从 ExcelImportDialog.vue 机械抽出，文案与样式零改动）。 */
defineOptions({ name: 'ExcelImportIntro' })
</script>

<style scoped>
.import-intro__rows {
  padding-bottom: 10px;
}

.import-intro__row {
  display: flex;
  gap: 9px;
  align-items: flex-start;
  padding: 7px 0;
  font-size: 12.5px;
  line-height: 1.65;
  color: var(--ap-ink-2, var(--el-text-color-regular));
  border-top: 0.5px solid var(--ap-line-soft, var(--el-border-color-lighter));

  &:first-child {
    border-top: 0;
    padding-top: 0;
  }

  svg {
    flex: none;
    margin-top: 2px;
    color: var(--ap-ink-3, var(--el-text-color-secondary));
  }
}

/* 老版：说明盒退回原浅灰提示块，胶囊计数退成朴素一行文字 */
html[data-ui-edition='classic'] .import-intro__row {
  border-top: 0;
}
</style>
