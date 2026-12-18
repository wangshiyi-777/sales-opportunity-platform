import { defineComponent as defineVueComponent, h } from 'vue'
import {
  componentRenderProps,
  defineComponent,
  type ComponentRenderProps
} from '@openuidev/vue-lang'
import { TextSchema } from '../schemas'
import { tidyAmounts } from '../../../useMoneyText'

/** 一段文字：body / title / hint */
export const Text = defineComponent({
  name: 'Text',
  props: TextSchema,
  description: '一段文字；variant 取 body / title / hint',
  component: defineVueComponent({
    props: componentRenderProps,
    setup: (p: ComponentRenderProps<typeof TextSchema>) => () =>
      // 模型写在句子里的金额（如「473266.09 元」）补千分位，与卡片里的金额口径一致
      h('p', { class: ['agent-genui__text', `is-${p.props.variant ?? 'body'}`] }, tidyAmounts(p.props.text))
  })
})
