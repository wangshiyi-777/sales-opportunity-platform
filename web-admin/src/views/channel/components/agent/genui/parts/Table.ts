import { defineComponent as defineVueComponent, h } from 'vue'
import {
  componentRenderProps,
  defineComponent,
  type ComponentRenderProps
} from '@openuidev/vue-lang'
import { TableSchema } from '../schemas'
import { cellText, resolveUnit } from '../formatValue'

interface Column {
  title: string
  unit?: string
}

/** 原生表格：横向可滚动；yuan 列右对齐等宽数字，null 显示 — */
export const Table = defineComponent({
  name: 'Table',
  props: TableSchema,
  description: '原生表格，最多 10 行；金额列 unit=yuan 传原始元数',
  component: defineVueComponent({
    props: componentRenderProps,
    setup: (p: ComponentRenderProps<typeof TableSchema>) => () => {
      const columns = (p.props.columns ?? []) as Column[]
      const rows = (p.props.rows ?? []) as unknown[][]
      return h('div', { class: 'agent-genui__table' }, [
        h('table', null, [
          h(
            'thead',
            null,
            h(
              'tr',
              null,
              columns.map((column, index) =>
                h(
                  'th',
                  { key: index, class: { 'is-amount': resolveUnit(column.unit, column.title) === 'yuan' } },
                  column.title
                )
              )
            )
          ),
          h(
            'tbody',
            null,
            rows.map((row, rowIndex) =>
              h(
                'tr',
                { key: rowIndex },
                columns.map((column, columnIndex) =>
                  h(
                    'td',
                    {
                      key: columnIndex,
                      class: { 'is-amount': resolveUnit(column.unit, column.title) === 'yuan' }
                    },
                    cellText(resolveUnit(column.unit, column.title), row?.[columnIndex])
                  )
                )
              )
            )
          )
        ])
      ])
    }
  })
})
