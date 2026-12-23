export interface DeptOption {
  id: number
  deptName: string
  deptCode: string
  deptType: number
}

export interface RouteNode {
  seq: number
  routeScope: number
  routeId: number
  routeCode: string
  routeCategory?: number
  transferType?: number
  fromDeptId?: number
  fromDeptName?: string
  toDeptId?: number
  toDeptName?: string
  destRegionCode?: string
  destRegionName?: string
  carrierId?: number
  carrierName?: string
  warehouseArea?: string
  mileage?: number
  transitHours?: number
}

export interface RouteCandidate {
  chainText: string
  nodeCount?: number
  endType?: number
  matchLevel?: number
  totalHours?: number
  totalMileage?: number
  recommended?: boolean
  noRoute?: boolean
  routeKeys: string[]
  provinceCode?: string
  provinceName?: string
  cityCode?: string
  cityName?: string
  districtCode?: string
  districtName?: string
  destName?: string
  /** 目的地别名（默认为区划全称），候选列表与输入框展示用 */
  destAlias?: string
  destHubId?: number
  destHubName?: string
  /** 提供服务展示文案：自提 / 送货 / 自提+送货 */
  provideServices?: string
  /** 该链路是否可自提 */
  pickupEnabled?: boolean
  /** 该链路是否可送货（含大车直送） */
  deliveryEnabled?: boolean
  nodes: RouteNode[]
}

export interface CustomerMatchItem {
  id: number
  customerCode?: string
  customerName: string
  contactPhone?: string
  address?: string
  customerNature?: number
  monthlyAllowed?: number
  signed?: number
  creditLimit?: number
  creditUsed?: number
  creditUnlimited?: boolean
  primarySenderName?: string
  primarySenderPhone?: string
}

export interface CustomerMatch {
  matched: boolean
  candidates: CustomerMatchItem[]
}

export interface GoodsItemPayload {
  goodsName: string
  goodsType?: string
  packageType?: string
  quantity: number
  weight: number
  volume: number
  goodsRemark?: string
}

export interface WaybillSavePayload {
  originDeptId?: number
  relatedNo?: string
  salesId?: number
  salesName?: string
  salespersonId?: number
  customerId?: number
  customerName?: string
  bizType: number
  destDistrictCode: string
  routeKeys: string[]
  senderName: string
  senderPhone: string
  senderCompany?: string
  senderAddress: string
  receiverName: string
  receiverPhone: string
  receiverCompany?: string
  receiverProvinceCode?: string
  receiverCityCode?: string
  receiverDistrictCode?: string
  receiverTownCode?: string
  receiverAddress: string
  goodsList: GoodsItemPayload[]
  payMethod?: number
  freightFee?: number
  deliveryFee?: number
  pickupFee: number
  otherFee: number
  receiptFee: number
  makeBillFee: number
  insuranceFee: number
  declaredValue: number
  cashBack: number
  oweBack: number
  prepaidFee?: number
  collectFee?: number
  monthlyFee?: number
  returnFee?: number
  /** 1=送货，2=自提，3=大车直送（不受线路服务能力限制） */
  deliveryMethod?: number
  codAmount: number
  payeeName?: string
  bankName?: string
  bankCardNo?: string
  needReceipt: number
  receiptCount?: number
  waitNotice: number
  remark?: string
}

export interface WaybillSaveResult {
  id: number
  waybillNo: string
  status: number
  payMethod: number
  totalFee: number
  rebateTotal: number
  validFreight: number
  prepaidFee: number
  collectFee: number
  monthlyFee: number
  returnFee: number
  customerId?: number
  customerName?: string
  originHubId?: number
  originHubName?: string
  destHubId?: number
  destHubName?: string
  routeName?: string
  routeNodeCount?: number
  routeEndType?: number
  destName?: string
  createTime?: string
}

export interface PreOrder {
  id: number
  preOrderNo: string
  status: number
  customerName: string
  customerPhone?: string
  destName: string
  goodsName: string
  quantity: number
  weight: number
  volume: number
  expectPickupTime?: string
  submitTime: string
  senderName?: string
  receiverName?: string
}

export interface PreOrderPage {
  data: PreOrder[]
  total: number
  page: number
  pageSize: number
  summary: Record<string, number>
}

/* ------------------------------ 运单管理 ------------------------------ */

/** 运单列表/详情主表：字段与后端 biz_waybill 对齐，列表按需取用 */
export interface WaybillRecord {
  id: number
  waybillNo: string
  relatedNo?: string
  status: number
  isChild: number
  parentId?: number
  parentNo?: string
  childSeq?: number
  childCount?: number
  hasChildren?: boolean
  /** 读取时聚合的展示状态：已拆母单取子单最落后进度，母单作废时子单跟随 900 */
  displayStatus?: number
  bizType?: number
  deptId?: number
  deptName?: string
  /** 所属分公司ID：开单时按始发网点上溯，历史快照 */
  companyDeptId?: number
  /** 所属分公司名称快照 */
  companyName?: string
  salesId?: number
  salesName?: string
  originHubId?: number
  originHubName?: string
  destHubId?: number
  destHubName?: string
  destProvinceCode?: string
  destProvinceName?: string
  destCityCode?: string
  destCityName?: string
  destDistrictCode?: string
  destDistrictName?: string
  destName?: string
  routeName?: string
  routeNodeCount?: number
  routeEndType?: number
  customerId?: number
  customerName?: string
  customerPhone?: string
  senderName?: string
  senderPhone?: string
  senderCompany?: string
  senderAddress?: string
  receiverName?: string
  receiverPhone?: string
  receiverCompany?: string
  receiverProvinceCode?: string
  receiverProvinceName?: string
  receiverCityCode?: string
  receiverCityName?: string
  receiverDistrictCode?: string
  receiverDistrictName?: string
  receiverTownCode?: string
  receiverTownName?: string
  receiverAddress?: string
  goodsName?: string
  goodsType?: string
  packageType?: string
  quantity?: number
  weight?: number
  volume?: number
  goodsRemark?: string
  payMethod?: number
  freightFee?: number
  deliveryFee?: number
  pickupFee?: number
  otherFee?: number
  receiptFee?: number
  makeBillFee?: number
  insuranceFee?: number
  declaredValue?: number
  totalFee?: number
  prepaidFee?: number
  collectFee?: number
  monthlyFee?: number
  returnFee?: number
  tripPrepaidTransportFee?: number
  tripReturnTransportFee?: number
  tripArrivalTransportFee?: number
  tripPrepaidOilCardFee?: number
  tripWholeInsuranceFee?: number
  tripWholeWeighingFee?: number
  tripBulkLoadFee?: number
  tripBulkUnloadFee?: number
  tripArrivalUnloadFee?: number
  tripArrivalOtherFee?: number
  dispatchFee?: number
  dispatchOtherFee?: number
  transferFee?: number
  transferDeliveryFee?: number
  cashBack?: number
  oweBack?: number
  rebateTotal?: number
  validFreight?: number
  /** 落货分成合计（元）：各车次该票分成之和，发车时计算；仅展示/筛选，不参与毛利与核销 */
  landingShareTotal?: number
  /** 已计算落货分成的车次数：0=未计算/未发车，>1=一票多车 */
  landingShareCalcCnt?: number
  deliveryMethod?: number
  codAmount?: number
  payeeName?: string
  bankName?: string
  bankCardNo?: string
  needReceipt?: number
  receiptCount?: number
  waitNotice?: number
  remark?: string
  preOrderNo?: string
  createByName?: string
  createTime?: string
  updateTime?: string
}

export interface WaybillRouteNodeRecord {
  id: number
  waybillId: number
  seq: number
  routeScope?: number
  routeId?: number
  routeCode?: string
  routeCategory?: number
  transferType?: number
  fromDeptId?: number
  fromDeptName?: string
  toDeptId?: number
  toDeptName?: string
  destRegionCode?: string
  destRegionName?: string
  carrierId?: number
  carrierName?: string
  warehouseArea?: string
  mileage?: number
  transitHours?: number
}

export interface WaybillGoodsRecord {
  id: number
  waybillId: number
  seq: number
  goodsName: string
  goodsType?: string
  packageType?: string
  quantity: number
  weight: number
  volume: number
  goodsRemark?: string
}

export interface WaybillLogRecord {
  id: number
  waybillId: number
  waybillNo?: string
  actionType: number
  beforeSnapshot?: string
  afterSnapshot?: string
  reason?: string
  auditStatus?: number
  auditorId?: number
  auditTime?: string
  operatorId?: number
  operatorName?: string
  deptId?: number
  createTime?: string
}

export interface WaybillDetail {
  waybill: WaybillRecord
  nodes: WaybillRouteNodeRecord[]
  goods: WaybillGoodsRecord[]
  logs: WaybillLogRecord[]
  amendLogs: WaybillAmendLogRecord[]
  childCount: number
}

export interface WaybillPage {
  data: WaybillRecord[]
  total: number
  page: number
  pageSize: number
  summary: Record<string, number>
}

/** 运单落货分成：一票多车时逐车次列出（发车时计算落库，历史快照） */
export interface WaybillLandingShare {
  waybillId: number
  waybillNo: string
  total: number
  calcCnt: number
  details: Array<{
    tripId: number
    tripNo?: string
    tripStatus?: number
    amount?: number
    ratio?: number
    status?: number
    calcAt?: string
    calcSource?: number
  }>
}

/** 列表表尾合计：首屏后异步回填 */
export interface WaybillSummary {
  total: number
  summary: Record<string, number>
}

export interface WaybillAmountTotals {
  quantity: number
  weight: number
  volume: number
}

export interface WaybillChildren {
  parentId: number
  parentNo: string
  parentTotals: WaybillAmountTotals
  childTotals: WaybillAmountTotals
  children: WaybillRecord[]
}

export interface WaybillFieldChange {
  field: string
  label: string
  /** 清空为 null */
  before: string | null
  /** 清空为 null */
  after: string | null
}

/** 详情页「改单信息」tab 的改单记录：日志元信息 + 字段级明细 */
export interface WaybillAmendLogRecord {
  id: number
  waybillNo?: string
  operatorName?: string
  createTime?: string
  reason?: string
  changeCount: number
  changes: WaybillFieldChange[]
}

export interface WaybillAmendResult {
  waybill: WaybillRecord
  changes: WaybillFieldChange[]
}

export interface WaybillAmendPayload {
  reason: string
  version: string
  /** patch 语义：只出现实际改动过的字段；清空用 null 显式提交 */
  senderName?: string | null
  senderPhone?: string | null
  senderCompany?: string | null
  senderAddress?: string | null
  receiverName?: string | null
  receiverPhone?: string | null
  receiverCompany?: string | null
  receiverProvinceCode?: string | null
  receiverCityCode?: string | null
  receiverDistrictCode?: string | null
  receiverTownCode?: string | null
  receiverAddress?: string | null
  goodsList?: GoodsItemPayload[]
  payMethod?: number | null
  freightFee?: number | null
  deliveryFee?: number | null
  pickupFee?: number | null
  otherFee?: number | null
  receiptFee?: number | null
  makeBillFee?: number | null
  insuranceFee?: number | null
  cashBack?: number | null
  oweBack?: number | null
  prepaidFee?: number | null
  collectFee?: number | null
  monthlyFee?: number | null
  returnFee?: number | null
  deliveryMethod?: number | null
  codAmount?: number | null
  payeeName?: string | null
  bankName?: string | null
  bankCardNo?: string | null
  remark?: string | null
}

/** 异步导出任务（D8） */
export interface ExportTask {
  id: number
  taskType: string
  status: number
  totalRows?: number
  processedRows: number
  fileName?: string
  fileSize?: number
  failReason?: string
  expireTime?: string
  createTime?: string
  startTime?: string
  finishTime?: string
}

/* ------------------------------ 运单跟踪 ------------------------------ */

export interface WaybillTrackField {
  label: string
  value: string
  mono?: boolean
}

export interface WaybillTrackSegment {
  leg?: number | null
  time?: string | null
  operatorName?: string | null
  fields: WaybillTrackField[]
  remark?: string | null
}

export interface WaybillTrackNode {
  code: string
  name: string
  time?: string | null
  operatorName?: string | null
  voided?: boolean
  voidReason?: string | null
  segments: WaybillTrackSegment[]
}

export interface WaybillTrackWaybill {
  id: number
  waybillNo: string
  parentNo?: string | null
  isChild: number
  childSeq?: number | null
  tag: string
  quantity: number
  weight?: number | null
  volume?: number | null
  status: number
  statusText: string
  currentHubName?: string | null
  loadStatus?: number | null
  deliveryMethod?: number | null
  legCount: number
  signedQuantity: number
  nodes: WaybillTrackNode[]
  lastUpdateTime?: string | null
}

export interface WaybillTrackMetrics {
  totalQuantity: number
  totalWeight?: number | null
  totalVolume?: number | null
  loadedQuantity: number
  loadedWeight?: number | null
  loadedVolume?: number | null
  unallocatedQuantity: number
  unallocatedWeight?: number | null
  unallocatedVolume?: number | null
  signedQuantity: number
  signedWeight?: number | null
  signedVolume?: number | null
  undeliveredQuantity: number
  undeliveredWeight?: number | null
  undeliveredVolume?: number | null
}

export interface WaybillTrack {
  parentId: number
  parentNo: string
  currentWaybillId: number
  defaultWaybillId: number
  metrics: WaybillTrackMetrics
  waybills: WaybillTrackWaybill[]
  lastUpdateTime?: string | null
}
