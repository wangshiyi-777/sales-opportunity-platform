import { defineComponent as defineVueComponent, h } from 'vue'
import {
  componentRenderProps,
  defineComponent,
  type ComponentRenderProps,
  useIsStreaming,
  useTriggerAction
} from '@openuidev/vue-lang'
import { ButtonSchema } from '../schemas'

/** 追问按钮：点了发一条继续对话；输出中禁用 */
export const Button = defineComponent({
  name: 'Button',
  props: ButtonSchema,
  description: '一个追问按钮，点击后把 label（或 action）作为下一轮问题发给助手',
  component: defineVueComponent({
    props: componentRenderProps,
    setup: (p: ComponentRenderProps<typeof ButtonSchema>) => {
      const triggerAction = useTriggerAction()
      const isStreaming = useIsStreaming()
      return () =>
        h(
          'button',
          {
            type: 'button',
            class: [
              'agent-genui__btn',
              { 'is-primary': p.props.variant === 'primary', 'is-streaming': isStreaming.value }
            ],
            disabled: isStreaming.value,
            onClick: () => void triggerAction(p.props.label, undefined, p.props.action)
          },
          p.props.label
        )
    }
  })
})
