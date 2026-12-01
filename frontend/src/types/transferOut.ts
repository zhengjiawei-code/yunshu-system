/** 外转管理·货物转出：前后端字段与接口返回结构 */

/** 转出列表运单（biz_waybill + 外转记录/台账派生字段） */
export interface TransferOutWaybillRecord {
  id: number
  waybillNo: string
  /** 运单状态：120 到站待转 / 130 已签收 */
  status: number
  /** 外转状态：0 待转出 / 2 已转出 / 3 已签收 */
  transferStatus?: number
  /** 外转记录状态：0 已转出 / 1 已签收 */
  recordStatus?: number
  relatedNo?: string
  customerName?: string
  receiverName?: string
  receiverPhone?: string
  receiverAddress?: string
  routeName?: string
  destName?: string
  goodsName?: string
  quantity?: number
  weight?: number
  volume?: number
  /** 运单送货方式：1 送货 / 2 自提 / 3 大车直送 */
  deliveryMethod?: number
  carrierName?: string
  carrierContact?: string
  carrierPhone?: string
  transferNo?: string
  /** 外转费：取自 biz_waybill_fee FEE0023 */
  transferFee?: number
  /** 外转送货费：取自 biz_waybill_fee FEE0027 */
  transferDeliveryFee?: number
  transferTime?: string
  transferRemark?: string
  signName?: string
  signTime?: string
  /** 到站时间：取运单最近一段车次目的网点实际到站时间 */
  arriveTime?: string
  createTime?: string
  updateTime?: string
}

export interface TransferOutPage {
  data: TransferOutWaybillRecord[]
  total: number
  page: number
  pageSize: number
  summary: Record<string, number>
}

export interface TransferOutItemPayload {
  waybillId: number
  transferFee: number
  transferDeliveryFee?: number
  transferNo?: string | null
  transferRemark?: string | null
}

export interface TransferOutSavePayload {
  /** 选中的全部运单（含将被跳过的票） */
  waybillIds: number[]
  carrierId: number
  carrierContact?: string | null
  carrierPhone?: string | null
  transferTime?: string | null
  items: TransferOutItemPayload[]
}

export interface TransferOutSkipped {
  waybillId: number
  waybillNo: string
  reason: string
}

export interface TransferOutResult {
  successCount: number
  skipped: TransferOutSkipped[]
  failed: TransferOutSkipped[]
}

export interface TransferOutItemDetail {
  recordId?: number
  waybillId: number
  waybillNo: string
  transferFee: number
  transferDeliveryFee: number
  transferNo?: string
  transferRemark?: string
  receiverName?: string
  receiverPhone?: string
  receiverAddress?: string
  goodsName?: string
  quantity?: number
  weight?: number
  volume?: number
  deliveryMethod?: number
  recordStatus?: number
  recordStatusText?: string
  transferTime?: string
  signName?: string
  signTime?: string
}

export interface TransferOutDetail {
  carrierId?: number
  carrierName?: string
  carrierContact?: string
  carrierPhone?: string
  transferTime?: string
  items: TransferOutItemDetail[]
}

export interface TransferOutCancelPayload {
  waybillIds: number[]
  reason?: string | null
}

export interface TransferOutSignPayload {
  waybillIds: number[]
  signName: string
  signIdCard?: string | null
  signRemark?: string | null
  signTime?: string | null
}
