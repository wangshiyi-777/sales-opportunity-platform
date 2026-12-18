import { defineComponent as defineVueComponent, h } from 'vue'
import {
  componentRenderProps,
  defineComponent,
  type ComponentRenderProps
} from '@openuidev/vue-lang'
import { TextSchema } from '../schemas'

/** 一段文字：body / title / hint */
export const Text = defineComponent({
  name: 'Text',
  props: TextSchema,
  description: '一段文字；variant 取 body / title / hint',
  component: defineVueComponent({
    props: componentRenderProps,
    setup: (p: ComponentRenderProps<typeof TextSchema>) => () =>
      h('p', { class: ['agent-genui__text', `is-${p.props.variant ?? 'body'}`] }, p.props.text)
  })
})
