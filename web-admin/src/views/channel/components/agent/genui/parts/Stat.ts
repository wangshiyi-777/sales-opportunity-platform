import { defineComponent as defineVueComponent, h } from 'vue'
import {
  componentRenderProps,
  defineComponent,
  type ComponentRenderProps
} from '@openuidev/vue-lang'
import { StatSchema } from '../schemas'
import { countText, plainText, resolveUnit, yuanText } from '../formatValue'

/** 单个关键指标：unit=yuan 时按万元换算，value 为 null 显示 — */
export const Stat = defineComponent({
  name: 'Stat',
  props: StatSchema,
  description: '一个关键指标；unit=yuan 传原始元数，前端换算成万元',
  component: defineVueComponent({
    props: componentRenderProps,
    setup: (p: ComponentRenderProps<typeof StatSchema>) => () => {
      // 值不是数字（如「无权查看」文字）时不推断，原样显示
      const unit =
        typeof p.props.value === 'number'
          ? resolveUnit(p.props.unit, p.props.label)
          : p.props.unit
      const value =
        unit === 'yuan'
          ? yuanText(p.props.value)
          : unit === 'count'
            ? countText(p.props.value)
            : plainText(p.props.value)
      return h('div', { class: ['agent-genui__stat', `tone-${p.props.tone ?? 'default'}`] }, [
        h('div', { class: 'agent-genui__stat-label' }, p.props.label),
        h('div', { class: ['agent-genui__stat-value', { 'is-amount': unit === 'yuan' }] }, value),
        p.props.hint ? h('div', { class: 'agent-genui__stat-hint' }, p.props.hint) : null
      ])
    }
  })
})
