/**
 * 重泡比 1:N 展示与录入。
 * 库内统一存系数（kg/m³）：计费重量 = max(重量kg, 体积m³ × 系数)。
 * 1:N 表示「1 吨（1000kg）占 N 立方」，系数 = 1000 ÷ N，N = 1000 ÷ 系数。
 * 例：1:4 → 250.00 kg/m³；1:3 → 333.33；333 → 1:3.00。
 */
export const RATIO_KG_PER_TON = 1000

/** 系数 → N（保留 2 位）；非法或非正数返回 null */
export function ratioToN(ratio: number | string | null | undefined): number | null {
  if (ratio === null || ratio === undefined || ratio === '') return null
  const num = Number(ratio)
  if (!Number.isFinite(num) || num <= 0) return null
  return Number((RATIO_KG_PER_TON / num).toFixed(2))
}

/** N → 系数（保留 2 位）；非法或非正数返回 null */
export function nToRatio(n: number | string | null | undefined): number | null {
  if (n === null || n === undefined || n === '') return null
  const num = Number(n)
  if (!Number.isFinite(num) || num <= 0) return null
  return Number((RATIO_KG_PER_TON / num).toFixed(2))
}

/** 展示为「1:3.00」；空/0/非法显示占位 */
export function formatRatioN(ratio: number | string | null | undefined, placeholder = '—'): string {
  const n = ratioToN(ratio)
  return n === null ? placeholder : `1:${n.toFixed(2)}`
}

/** N 的录入校验：>0、最多 3 位小数；返回错误文案，通过返回空串 */
export function validateRatioN(raw: string | number | null | undefined): string {
  if (raw === null || raw === undefined || String(raw).trim() === '') return ''
  const text = String(raw).trim()
  if (!/^\d+(\.\d{1,3})?$/.test(text)) return '请输入大于 0 的数字，最多 3 位小数'
  if (Number(text) <= 0) return '立方数必须大于 0'
  if (Number(text) > 1000) return '立方数不能超过 1000'
  return ''
}
