/** 提货管理·客户提货：前后端字段与接口返回结构 */

export interface PickupWaybillRecord {
  id: number
  waybillNo: string
  /** 运单状态：固定为 100 到站待提 */
  status: number
  deliveryMethod?: number
  routeEndType?: number
  receiverName?: string
  receiverPhone?: string
  receiverAddress?: string
  routeName?: string
  destProvinceName?: string
  destCityName?: string
  destName?: string
  customerName?: string
  senderName?: string
  senderPhone?: string
  goodsName?: string
  quantity?: number
  weight?: number
  volume?: number
  payMethod?: number
  /** 到付运费（yunshu 无代收运费，页面口径为到付运费） */
  collectFee?: number
  /** 代收货款 */
  codAmount?: number
  /** 应收合计 = 到付运费 + 代收货款（服务端计算） */
  totalReceivable?: number
  receiptCount?: number
  deptId?: number
  deptName?: string
  createTime?: string
  /** 到站时间：取运单最近一段车次目的网点的实际到站时间 */
  arriveTime?: string
  updateTime?: string
}

export interface PickupPage {
  data: PickupWaybillRecord[]
  total: number
  page: number
  pageSize: number
  summary: Record<string, number>
}

export interface PickupConfirmPayload {
  waybillIds: number[]
  pickupName: string
  pickupIdCard?: string | null
  pickupRemark?: string | null
}

export interface PickupConfirmResult {
  recordId: number
  pickupTime: string
  waybillCount: number
  receiverName: string
}

export interface PickupToDispatchPayload {
  waybillIds: number[]
  reason?: string
}

export interface PickupToDispatchItem {
  waybillId: number
  waybillNo?: string
  success: boolean
  message: string
}

export interface PickupToDispatchResult {
  successCount: number
  failCount: number
  items: PickupToDispatchItem[]
}

export interface PickupRecord {
  id: number
  waybillIds: string
  receiverName: string
  receiverPhone?: string
  pickupName: string
  pickupIdCard?: string
  pickupRemark?: string
  pickupTime: string
  operatorId?: number
  operatorName?: string
  deptId: number
  createTime?: string
}

export interface PickupRecordPage {
  data: PickupRecord[]
  total: number
  page: number
  pageSize: number
}
