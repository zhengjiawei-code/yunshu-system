/** 财务管理字典：核销 Tab、账单/状态文案（仅展示名，枚举值与后端一致） */

import { WAYBILL_STATUS_OPTIONS } from './operationDict'

export interface FeeColumnDef {
  code: string
  name: string
  /** 1加项 2减项（仅“全部”Tab 的现返/欠返为 2） */
  sign?: number
}

export interface VerifyTabDef {
  key: string
  label: string
  group: 'income' | 'expense' | 'cod'
  entity: 'waybill' | 'trip' | 'dest'
  billType: number
  businessType: number
  direction: number
  columns: FeeColumnDef[]
}

export const VERIFY_TABS: VerifyTabDef[] = [
  {
    key: 'ALL', label: '全部', group: 'income', entity: 'waybill', billType: 1, businessType: 1, direction: 1,
    columns: [
      { code: 'INC01', name: '现付运费' }, { code: 'INC02', name: '到付运费' },
      { code: 'INC03', name: '回付运费' }, { code: 'INC04', name: '月结运费' },
      { code: 'FEE0024', name: '现返', sign: 2 }, { code: 'FEE0025', name: '欠返', sign: 2 }
    ]
  },
  { key: 'PREPAID', label: '现付', group: 'income', entity: 'waybill', billType: 1, businessType: 1, direction: 1, columns: [{ code: 'INC01', name: '现付运费' }] },
  { key: 'COLLECT', label: '到付', group: 'income', entity: 'waybill', billType: 1, businessType: 1, direction: 1, columns: [{ code: 'INC02', name: '到付运费' }] },
  { key: 'RETURN', label: '回付', group: 'income', entity: 'waybill', billType: 1, businessType: 1, direction: 1, columns: [{ code: 'INC03', name: '回付运费' }] },
  { key: 'MONTHLY', label: '月结', group: 'income', entity: 'waybill', billType: 1, businessType: 1, direction: 1, columns: [{ code: 'INC04', name: '月结运费' }] },
  {
    key: 'REBATE', label: '返款', group: 'expense', entity: 'waybill', billType: 1, businessType: 2, direction: 2,
    columns: [{ code: 'FEE0024', name: '现返' }, { code: 'FEE0025', name: '欠返' }]
  },
  {
    key: 'TRANSPORT', label: '运输费', group: 'expense', entity: 'trip', billType: 2, businessType: 3, direction: 2,
    columns: [
      { code: 'FEE0010', name: '现付运输费' }, { code: 'FEE0011', name: '回付运输费' }, { code: 'FEE0013', name: '现付油卡费' }
    ]
  },
  {
    key: 'LANDING', label: '落货费', group: 'expense', entity: 'dest', billType: 2, businessType: 4, direction: 2,
    columns: [
      { code: 'FEE0012', name: '到站运输费' }, { code: 'FEE0019', name: '到站卸车费' }, { code: 'FEE0020', name: '到站其他费' }
    ]
  },
  {
    key: 'TRANSFER', label: '外转费', group: 'expense', entity: 'waybill', billType: 1, businessType: 5, direction: 2,
    columns: [{ code: 'FEE0023', name: '外转费' }, { code: 'FEE0027', name: '外转送货费' }]
  },
  {
    key: 'DISPATCH', label: '派送费', group: 'expense', entity: 'waybill', billType: 1, businessType: 6, direction: 2,
    columns: [{ code: 'FEE0022', name: '派送费' }, { code: 'FEE0026', name: '派送其他费' }]
  },
  { key: 'COD', label: '代收款', group: 'cod', entity: 'waybill', billType: 1, businessType: 7, direction: 1, columns: [{ code: 'FEE0029', name: '代收货款' }] }
]

export const VERIFY_GROUPS: Array<{ label: string; keys: string[] }> = [
  { label: '收入', keys: ['ALL', 'PREPAID', 'COLLECT', 'RETURN', 'MONTHLY'] },
  { label: '支出', keys: ['REBATE', 'TRANSPORT', 'LANDING', 'TRANSFER', 'DISPATCH'] },
  { label: '代收代付', keys: ['COD'] }
]

export function tabOf(key: string): VerifyTabDef {
  return VERIFY_TABS.find((item) => item.key === key) || VERIFY_TABS[0]
}

export const VERIFY_STATUS_TEXT: Record<number, string> = {
  1: '无需核销', 2: '未核销', 3: '核销中', 4: '部分核销', 5: '已核销'
}

export const VERIFY_STATUS_OPTIONS = Object.entries(VERIFY_STATUS_TEXT).map(([value, label]) => ({
  label, value: Number(value)
}))

export const BILL_TYPE_TEXT: Record<number, string> = {
  1: '运单收付款', 2: '车次收付款', 3: '手工单据', 4: '承运商对账', 5: '网点对账'
}

export const BUSINESS_TEXT: Record<number, string> = {
  1: '运费', 2: '返款', 3: '运输费', 4: '落货费', 5: '外转费',
  6: '派送费', 7: '代收款', 8: '承运商往来', 9: '网点往来'
}

export const DIRECTION_TEXT: Record<number, string> = { 1: '收款', 2: '付款', 3: '无需收付' }

export const AUDIT_TEXT: Record<number, string> = { 0: '待审核', 1: '已审核', 2: '已驳回' }

export const SETTLE_TEXT: Record<number, string> = { 0: '未结算', 1: '已结算' }

/** 核销方式：1人工核销 2自动核销（在线支付回写） */
export const VERIFY_MODE_TEXT: Record<number, string> = { 1: '人工核销', 2: '自动核销' }

export const PAY_CHANNEL_TYPE_TEXT: Record<number, string> = {
  1: '微信', 2: '支付宝', 3: '银行卡', 4: '其他', 5: '现金'
}

export const PAY_USAGE_TEXT: Record<number, string> = { 1: '仅收款', 2: '仅付款', 3: '收付款' }

export const OPLOG_ACTION_TEXT: Record<number, string> = {
  1: '发起', 2: '审核通过', 3: '驳回', 4: '取消审核', 5: '结算', 6: '取消结算', 7: '撤销'
}

/** 收支交易明细字典（与后端枚举一一对应） */
export const TRADE_TYPE_TEXT: Record<number, string> = { 1: '收入', 2: '支出' }

export const TRADE_MODE_TEXT: Record<number, string> = { 1: '正常', 2: '退款' }

export const TRADE_STATUS_TEXT: Record<number, string> = { 1: '待确认', 2: '已确认', 3: '已冲销' }

export const CHANNEL_SCENE_TEXT: Record<number, string> = { 1: '平台线下', 2: '平台线上', 3: '平台账户' }

export const COUNTERPARTY_TYPE_TEXT: Record<number, string> = {
  1: '客户', 2: '网点', 3: '承运商', 4: '司机', 5: '其他'
}

export const COUNTERPARTY_ROLE_TEXT: Record<number, string> = { 1: '付款人', 2: '收款人' }

const TRIP_STATUS_TEXT: Record<number, string> = {
  10: '车次计划', 20: '装车配载', 30: '车辆在途', 40: '车辆部分到站', 50: '车辆到站', 60: '完成卸车', 90: '已关闭'
}

const DEST_STATUS_TEXT: Record<number, string> = { 10: '待发车', 20: '在途', 30: '已到站', 40: '完成卸车' }

export function docStatusText(entity: string, code?: number | null): string {
  if (code === undefined || code === null) return '—'
  if (entity === 'trip') return TRIP_STATUS_TEXT[code] || String(code)
  if (entity === 'dest') return DEST_STATUS_TEXT[code] || String(code)
  // 运单状态统一取自运单模块全量字典（10–130 与 900），此处不再维护重复副本
  return WAYBILL_STATUS_OPTIONS.find((item) => item.value === code)?.label || String(code)
}

export function optionsOf(map: Record<number, string>) {
  return Object.entries(map).map(([value, label]) => ({ label, value: Number(value) }))
}

/** 触发浏览器下载 CSV */
export function downloadCsv(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  link.click()
  URL.revokeObjectURL(url)
}
