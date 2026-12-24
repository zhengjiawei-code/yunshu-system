import { formatMoney, formatQuantity } from '@/utils/operationDict'

/** 列表合计行统一格式：标签落序号列，数值按金额/数量格式，其余数据列显示占位符 */
export const SUMMARY_EMPTY = '—'

export function summaryLabel(total: number): string {
  return `合计（共 ${Number(total) || 0} 条）`
}

export function summaryMoney(value?: number | string | null): string {
  if (value === null || value === undefined || value === '') return SUMMARY_EMPTY
  return formatMoney(value)
}

export function summaryQuantity(value?: number | string | null): string {
  if (value === null || value === undefined || value === '') return SUMMARY_EMPTY
  return formatQuantity(value)
}

export function summaryLabelIndex(columns: Array<{ label?: string; property?: string }>): number {
  const index = columns.findIndex((column) => column.label === '序号')
  return index >= 0 ? index : columns.findIndex((column) => !!column.property)
}
