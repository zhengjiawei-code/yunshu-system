/** 财务管理：核销 / 账单 / 收支方式 类型定义 */

export interface FinancePage<T> {
  records: T[]
  total: number
  page: number
  pageSize: number
  summary?: Record<string, number>
}

export interface FeeAmount {
  code: string
  name: string
  amount: number
}

export interface VerificationRow {
  id: number
  sourceType: number
  sourceNo: string
  relatedNo?: string | null
  sourceName?: string | null
  /** 发货人：仅运单来源返回 */
  senderName?: string | null
  statusCode?: number | null
  /** 来源单据归属机构：与账单机构一致，用于跨机构勾选锁定 */
  deptId?: number | null
  deptName?: string | null
  /** 运达网点：仅运单来源返回 */
  destHubName?: string | null
  /** 始发网点：仅车次来源返回 */
  originDeptName?: string | null
  /** 目的网点：仅车次来源返回，多个子车次以「、」拼接 */
  destNames?: string | null
  createTime?: string | null
  fees: FeeAmount[]
  amount: number
  verified: number
  pending: number
  remaining: number
  rawAmount: number
  verifyStatus: number
  selectable: boolean
}

export interface VerificationTabFeeColumn {
  code: string
  name: string
  sign: number
}

export interface VerificationTab {
  key: string
  label: string
  group: string
  entity: string
  billType: number
  businessType: number
  direction: number
  columns: VerificationTabFeeColumn[]
}

export interface StartVerificationItem {
  sourceType: number
  sourceId: number
  sourceNo: string
  tripDestId?: number | null
  destDeptId?: number | null
  destDeptName?: string | null
  customerId?: number | null
  customerName?: string | null
  sourceStatus?: number | null
  sourceStatusName?: string | null
  feeCode: string
  feeAmount: number
  actualAmount: number
  sign: number
}

export interface StartVerificationPayload {
  tab: string
  summary: string
  payChannelId?: number | null
  counterpartyName: string
  counterpartyPhone?: string | null
  counterpartyRole?: number | null
  agentName?: string | null
  items: StartVerificationItem[]
}

export interface BillRecord {
  id: number
  billNo: string
  deptId: number
  billType: number
  businessType: number
  payDirection: number
  totalAmount: number
  netAmount: number
  grossReceivable: number
  grossPayable: number
  /** 对账区间：仅对账账单有值 */
  periodStart?: string | null
  periodEnd?: string | null
  counterpartyName?: string | null
  counterpartyPhone?: string | null
  counterpartyRole?: number | null
  agentName?: string | null
  auditStatus: number
  settleStatus: number
  payChannelId?: number | null
  payChannelType?: number | null
  payChannelName?: string | null
  accountName?: string | null
  bankName?: string | null
  accountNo?: string | null
  summary: string
  itemCount: number
  /** 核销方式：1人工核销 2自动核销 */
  verifyMode?: number | null
  verifyTime?: string | null
  verifyByName?: string | null
  auditTime?: string | null
  auditByName?: string | null
  auditRemark?: string | null
  cancelAuditReason?: string | null
  settleNo?: string | null
  settleTime?: string | null
  settleByName?: string | null
  settleRemark?: string | null
  cancelSettleReason?: string | null
  createTime?: string | null
}

export interface BillItem {
  id: number
  billId: number
  feeId?: number | null
  sourceType: number
  sourceId: number
  sourceNo: string
  tripDestId?: number | null
  destDeptId?: number | null
  destDeptName?: string | null
  deptId?: number | null
  customerName?: string | null
  sourceStatus?: number | null
  sourceStatusName?: string | null
  sourceRelateNo?: string | null
  sourceDestName?: string | null
  feeCode: string
  feeName: string
  feeCategory: number
  sign: number
  feeAmount: number
  verifiedBefore: number
  pendingBefore: number
  actualAmount: number
  verifyTime?: string | null
  settleTime?: string | null
  verifyByName?: string | null
  auditByName?: string | null
  settleByName?: string | null
}

export interface BillOplog {
  id: number
  billNo: string
  billId?: number | null
  action: number
  operatorName: string
  opTime: string
  amount: number
  billTotal?: number | null
  remark?: string | null
}

export interface BillDetail {
  bill: BillRecord
  items: BillItem[]
  oplogs: BillOplog[]
}

export interface PayChannel {
  id: number
  channelType: number
  channelName: string
  usageType: number
  accountName?: string | null
  bankName?: string | null
  accountNo?: string | null
  deptId: number
  status: number
  remark?: string | null
  createTime?: string | null
  /** 使用范围：1全部机构 2本机构 3本机构及下级 4指定机构 */
  scopeType?: number | null
  scopeDeptIds?: number[]
  scopeDeptNames?: string[]
}

/** 运单详情 · 核销信息：一行 = 一个费用项 */
export interface WaybillVerifyRow {
  feeCode: string
  feeName: string
  billNos: string[]
  amount: number
  settledAmount: number
  unsettledAmount: number
  verifyStatus: number
  auditStatus?: number | null
  settleStatus?: number | null
  /** 核销方式：1人工核销 2自动核销；未发起为空 */
  verifyMode?: number | null
  verifyTime?: string | null
  verifyByName?: string | null
  auditTime?: string | null
  auditByName?: string | null
  settleTime?: string | null
  settleByName?: string | null
  summary?: string | null
}

export interface WaybillVerifyInfo {
  waybillId: number
  waybillNo: string
  customerName?: string | null
  status?: number | null
  records: WaybillVerifyRow[]
  total: number
  allTotal: number
  rejectedCount: number
  unstartedCount: number
  summary: Record<string, number>
}

export interface PayChannelPayload {
  channelType: number | null
  channelName: string
  usageType: number | null
  accountName?: string | null
  bankName?: string | null
  accountNo?: string | null
  remark?: string | null
  /** 使用范围四档，默认 3=本机构及下级 */
  scopeType?: number | null
  scopeDeptIds?: number[]
}

/* ------------------------------ 收支交易明细 ------------------------------ */

export interface FinanceTradeRecord {
  id: number
  tradeNo: string
  /** 1收入 2支出 */
  tradeType: number
  /** 1正常 2退款 */
  tradeMode: number
  /** 1待确认 2已确认 3已冲销 */
  tradeStatus: number
  tradeTime: string
  /** 带符号金额：收入正、支出负 */
  amount: number
  currency?: string | null
  billId: number
  billNo: string
  billType: number
  businessType: number
  billItemId: number
  settleId: number
  settleNo: string
  sourceType: number
  sourceId: number
  sourceNo: string
  feeId?: number | null
  feeCode?: string | null
  feeName?: string | null
  feeCategory?: number | null
  counterpartyType?: number | null
  counterpartyId?: number | null
  counterpartyName?: string | null
  counterpartyRole?: number | null
  /** 1平台线下 2平台线上 3平台账户 */
  channelScene: number
  thirdTradeNo?: string | null
  thirdPayTime?: string | null
  payChannelId?: number | null
  payChannelType?: number | null
  payChannelName?: string | null
  accountId: number
  accountName: string
  accountBank?: string | null
  accountNo?: string | null
  balanceBefore: number
  balanceAfter: number
  deptId: number
  bizDeptId: number
  bizDeptName?: string | null
  customerId?: number | null
  customerName?: string | null
  businessDate: string
  accountingDate: string
  period: string
  reverseOfId?: number | null
  reversedById?: number | null
  settleBy?: number | null
  settleByName?: string | null
  remark?: string | null
  createTime?: string | null
}

export interface FinanceTradeSettle {
  id: number
  billId: number
  billNo: string
  settleNo: string
  settleAmount: number
  /** 1有效 2已作废 */
  status: number
  settleByName?: string | null
  settleTime?: string | null
  cancelByName?: string | null
  cancelTime?: string | null
  cancelReason?: string | null
}

export interface FinanceTradeDetail {
  trade: FinanceTradeRecord
  bill: BillRecord | null
  settle: FinanceTradeSettle | null
  item: BillItem | null
  /** 费用行未核金额：后端按来源单据三态冗余列计算 */
  itemRemaining?: number | string | null
  originalTrade?: FinanceTradeRecord | null
  refundTrade?: FinanceTradeRecord | null
  oplogs: BillOplog[]
}
