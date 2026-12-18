/**
 * OpenUI Lang 一期白名单组件的 props 结构（zod v4）。
 *
 * 只放不依赖其它组件的 schema：Chart 的 series 需要用 Series.ref，
 * 所以 ChartSchema 留在 library.ts 里按「先定义 Series、再定义 Chart」的顺序拼。
 */
import { action } from '@openuidev/vue-lang'
import { z } from 'zod'

export const StackSchema = z.object({
  children: z.array(z.unknown()),
  direction: z.enum(['row', 'column']).optional(),
  gap: z.enum(['none', 's', 'm', 'l']).optional(),
  wrap: z.boolean().optional()
})

export const CardSchema = z.object({
  children: z.array(z.unknown()),
  title: z.string().optional()
})

export const TextSchema = z.object({
  text: z.string(),
  variant: z.enum(['body', 'title', 'hint']).optional()
})

export const StatSchema = z.object({
  label: z.string(),
  /** 必须 optional + nullable：parser 把「required 且为 null」当成缺字段直接报错 */
  value: z.union([z.string(), z.number(), z.null()]).optional(),
  hint: z.string().optional(),
  tone: z.enum(['default', 'danger', 'success']).optional(),
  unit: z.enum(['yuan', 'count']).optional()
})

export const SeriesSchema = z.object({
  name: z.string(),
  values: z.array(z.union([z.number(), z.null()]))
})

export const TableColumnSchema = z.object({
  title: z.string(),
  unit: z.enum(['yuan', 'count', 'text']).optional()
})

export const TableSchema = z.object({
  columns: z.array(TableColumnSchema),
  rows: z.array(z.array(z.union([z.string(), z.number(), z.null()])))
})

export const ButtonSchema = z.object({
  label: z.string(),
  action: action().optional(),
  variant: z.enum(['primary', 'secondary']).optional()
})
