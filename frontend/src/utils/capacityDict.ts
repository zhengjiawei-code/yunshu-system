/** 运力管理字典与展示映射 */

export interface CapacityDictOption {
  value: number
  label: string
}

export const VEHICLE_CATEGORY_OPTIONS: CapacityDictOption[] = [
  { value: 1, label: '提货车' },
  { value: 2, label: '干线车' },
  { value: 3, label: '送货车' }
]

export const ENERGY_TYPE_OPTIONS: CapacityDictOption[] = [
  { value: 1, label: '燃油' },
  { value: 2, label: '新能源' }
]

export const FLEET_OWNERSHIP_OPTIONS: CapacityDictOption[] = [
  { value: 1, label: '自有车' },
  { value: 2, label: '外调车' }
]

export const USAGE_SCOPE_OPTIONS: CapacityDictOption[] = [
  { value: 1, label: '全部' },
  { value: 2, label: '本机构' },
  { value: 3, label: '本机构及下级' },
  { value: 4, label: '自定义机构' }
]

export function labelOf(options: CapacityDictOption[], value?: number | null) {
  if (value === null || value === undefined) return '—'
  return options.find((item) => item.value === value)?.label ?? String(value)
}

/** 司机使用范围：口径与车辆一致，文案按司机管理统一为「全部机构 / 指定机构」 */
export const DRIVER_USAGE_SCOPE_OPTIONS: CapacityDictOption[] = [
  { value: 1, label: '全部机构' },
  { value: 2, label: '本机构' },
  { value: 3, label: '本机构及下级' },
  { value: 4, label: '指定机构' }
]

/** 准驾车型：固定五档 */
export const VEHICLE_CLASS_OPTIONS: string[] = ['A1', 'A2', 'B1', 'B2', 'C1']

/** 车辆类型标签色：提货蓝、干线绿、送货橙 */
export type CapacityTagType = 'primary' | 'success' | 'warning' | 'info' | 'danger'

export function vehicleCategoryTagType(value?: number | null): CapacityTagType {
  if (value === 1) return 'primary'
  if (value === 2) return 'success'
  if (value === 3) return 'warning'
  return 'info'
}
