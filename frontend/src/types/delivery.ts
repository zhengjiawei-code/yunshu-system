/** 送货管理·货物派送：前后端字段与接口返回结构 */

/** 派送列表运单（biz_waybill + 派送派生字段） */
export interface DispatchWaybillRecord {
  id: number
  waybillNo: string
  /** 运单状态：110 到站待送 / 130 已签收 */
  status: number
  relatedNo?: string
  customerName?: string
  /** 到站时间：取运单最近一段车次目的网点的实际到站时间 */
  arriveTime?: string
  payMethod?: number
  /** 送货类型：1 专车配送 / 2 拼车配送 */
  deliveryType?: number
  deliveryVehicleType?: string
  receiverName?: string
  receiverPhone?: string
  receiverAddress?: string
  goodsName?: string
  quantity?: number
  weight?: number
  volume?: number
  /** 到付运费 */
  collectFee?: number
  codAmount?: number
  /** 派送费：取自运单费用明细 FEE0022 */
  dispatchFee?: number
  /** 派送其他费：取自运单费用明细 FEE0026 */
  dispatchOtherFee?: number
  needReceipt?: number
  waitNotice?: number
  /** 派送状态：0 待派送 / 2 派送中 / 3 派送完成 */
  dispatchStatus?: number
  /** 派生：所属派送任务 */
  dispatchId?: number
  /** 派生：任务状态 2 派送中 / 3 派送完成 / 9 已取消 */
  taskStatus?: number
  /** 派生：配送车辆/司机/电话 */
  vehicleNo?: string
  driverName?: string
  driverPhone?: string
  /** 派生：派送明细状态与签收信息 */
  itemStatus?: number
  signName?: string
  signTime?: string
  freightFee?: number
  deliveryFee?: number
  pickupFee?: number
  otherFee?: number
  destName?: string
  deliveryRemark?: string
  createTime?: string
  updateTime?: string
}

export interface DispatchPage {
  data: DispatchWaybillRecord[]
  total: number
  page: number
  pageSize: number
  summary: Record<string, number>
}

export interface DispatchItemPayload {
  waybillId: number
  dispatchFee: number
  dispatchOtherFee?: number
  deliveryRemark?: string | null
}

export interface DispatchSavePayload {
  deliveryType: number
  deliveryVehicleType: string
  vehicleNo?: string | null
  vehicleId?: number | null
  driverName?: string | null
  driverPhone?: string | null
  items: DispatchItemPayload[]
}

export interface DispatchSaveResult {
  dispatchId: number
  waybillCount: number
  totalDispatchFee: number
  totalDispatchOtherFee: number
  taskStatus: number
}

export interface DispatchItemDetail {
  id: number
  waybillId: number
  waybillNo: string
  dispatchFee: number
  dispatchOtherFee: number
  deliveryRemark?: string
  receiverName?: string
  receiverPhone?: string
  receiverAddress?: string
  quantity?: number
  weight?: number
  volume?: number
  itemStatus: number
  itemStatusText?: string
  signTime?: string
  signName?: string
}

export interface DispatchDetail {
  id: number
  deliveryType: number
  deliveryTypeText?: string
  deliveryVehicleType?: string
  vehicleNo?: string
  vehicleId?: number | null
  driverName?: string
  driverPhone?: string
  taskStatus: number
  taskStatusText?: string
  waybillCount: number
  totalDispatchFee: number
  totalDispatchOtherFee: number
  dispatchTime?: string
  finishTime?: string
  remark?: string
  items: DispatchItemDetail[]
}

export interface DispatchRemovePayload {
  waybillIds: number[]
  reason?: string | null
}

export interface DispatchSignPayload {
  waybillIds: number[]
  signName: string
  signIdCard?: string | null
  signRemark?: string | null
}

export interface DispatchSignResult {
  signName: string
  signTime: string
  waybillCount: number
  receiverName: string
  waybillNos: string[]
}
