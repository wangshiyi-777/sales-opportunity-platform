import { defineComponent as defineVueComponent, h } from 'vue'
import {
  componentRenderProps,
  defineComponent,
  type ComponentRenderProps
} from '@openuidev/vue-lang'
import { StackSchema } from '../schemas'

/** 弹性容器：横排时子项等分宽度 */
export const Stack = defineComponent({
  name: 'Stack',
  props: StackSchema,
  description: '弹性容器，children 按顺序排；direction=row 时横排等分宽度',
  component: defineVueComponent({
    props: componentRenderProps,
    setup: (p: ComponentRenderProps<typeof StackSchema>) => () =>
      h(
        'div',
        {
          class: [
            'agent-genui__stack',
            `is-${p.props.direction ?? 'column'}`,
            `gap-${p.props.gap ?? 's'}`,
            { 'is-wrap': p.props.wrap === true }
          ]
        },
        [p.renderNode(p.props.children)]
      )
  })
})
