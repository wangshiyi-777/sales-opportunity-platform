import { defineComponent as defineVueComponent, h, inject, provide } from 'vue'
import {
  componentRenderProps,
  defineComponent,
  type ComponentRenderProps
} from '@openuidev/vue-lang'
import { CardSchema } from '../schemas'
import { CARD_DEPTH } from '../context'

/** 分组卡：1px 细边框标题区；卡内再放卡自动降级为「标题 + 细分割线」 */
export const Card = defineComponent({
  name: 'Card',
  props: CardSchema,
  description: '带标题的分组卡；不要在白卡里再套白卡',
  component: defineVueComponent({
    props: componentRenderProps,
    setup: (p: ComponentRenderProps<typeof CardSchema>) => {
      const depth = inject(CARD_DEPTH, 0)
      provide(CARD_DEPTH, depth + 1)
      return () =>
        h('section', { class: ['agent-genui__card', { 'is-nested': depth > 0 }] }, [
          p.props.title ? h('div', { class: 'agent-genui__card-title' }, p.props.title) : null,
          h('div', { class: 'agent-genui__card-body' }, [p.renderNode(p.props.children)])
        ])
    }
  })
})
