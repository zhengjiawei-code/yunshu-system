/** 运输管理（装车配载）类型：与后端 TripPageVO / TripDetailVO / BizTrip 对齐 */

export interface TripRecord {
  id: number
  tripNo: string
  tripName: string
  /** 1=干线 2=短驳（本期恒为 1） */
  tripCategory?: number
  /** 10计划 20配载 30在途 40部分到站 50到站 60完成卸车 90关闭 */
  tripStatus: number
  originDeptId?: number
  originDeptName?: string
  planDepartTime?: string
  departTime?: string
  planArriveTime?: string
  actualArriveTime?: string
  vehicleId?: number
  plateNo?: string
  vehicleType?: string
  vehicleLoad?: number
  vehicleVolume?: number
  driverId?: number
  driverName?: string
  driverPhone?: string
  totalWaybillCount?: number
  totalQuantity?: number
  totalWeight?: number
  totalVolume?: number
  /** 重量装载率（百分比数值，如 0.11 表示 0.11%） */
  loadRateWeight?: number
  loadRateVolume?: number
  totalPrepaidFreight?: number
  totalCollectFreight?: number
  totalReturnFreight?: number
  totalMonthlyFreight?: number
  totalFreight?: number
  totalRebate?: number
  totalValidFreight?: number
  totalPickupCost?: number
  totalDeliveryFee?: number
  totalTransferFee?: number
  allocMethod?: number
  prepaidTransportFee?: number
  returnTransportFee?: number
  arrivalTransportFee?: number
  prepaidOilCardFee?: number
  wholeWeighingFee?: number
  wholeInsuranceFee?: number
  bulkLoadFee?: number
  bulkUnloadFee?: number
  bulkOtherFee?: number
  arrivalUnloadFee?: number
  arrivalOtherFee?: number
  totalCostFee?: number
  grossProfit?: number
  departByName?: string
  closeReason?: string
  closeTime?: string
  closeByName?: string
  remark?: string
  createByName?: string
  createTime?: string
  updateByName?: string
  updateTime?: string
}

export interface TripDest {
  id: number
  tripId: number
  subTripNo: string
  seq: number
  destDeptId: number
  destDeptName: string
  /** 10待发车 20在途 30已到站 40已卸车 */
  subStatus: number
  planArriveTime?: string
  arriveTime?: string
  unloadTime?: string
  totalWaybillCount?: number
  totalQuantity?: number
  totalWeight?: number
  totalVolume?: number
  arrivalUnloadFee?: number
  arrivalOtherFee?: number
  arrivalUnloadFeeValid?: boolean
  arrivalOtherFeeValid?: boolean
}

export interface TripPageSummary {
  tripCount: number
  waybillCount: number
  quantity: number
  weight: number
  volume: number
  totalFreight: number
  grossProfit: number
}

export interface TripPage {
  records: TripRecord[]
  total: number
  page: number
  pageSize: number
  summary: TripPageSummary
}

export interface TripDetail {
  trip: TripRecord
  dests: TripDest[]
  summary: TripPageSummary
}

export interface TripOption {
  id: number
  name: string
  type?: string
  load?: number
  volume?: number
  phone?: string
  leaf?: boolean
}

export interface TripSavePayload {
  tripName: string
  planDepartTime: string
  originDeptId?: number
  destDeptIds: number[]
  remark?: string
}

export interface TripUpdatePayload {
  tripName?: string
  planDepartTime?: string
  originDeptId?: number
  /** 传 null 表示不修改目的网点 */
  destDeptIds?: number[] | null
  remark?: string
}

export interface TripDestSavePayload {
  destDeptId?: number
  seq?: number
  planArriveTime?: string
}

export interface TripActionDone {
  id: number
  tripNo?: string
}

/* ------------------------------ 待配载池（左栏） ------------------------------ */

export interface PoolRow {
  waybillId: number
  waybillNo: string
  /** 1=整票 2=已拆母单余额 3=子单 */
  unitType: number
  parentNo?: string
  childCount?: number
  splitRatio?: number
  status?: number
  customerName?: string
  receiverName?: string
  receiverPhone?: string
  goodsName?: string
  destName?: string
  nextDeptId?: number
  nextDeptName?: string
  originalQuantity?: number
  originalWeight?: number
  originalVolume?: number
  remainingQuantity?: number
  remainingWeight?: number
  remainingVolume?: number
  totalFee?: number
  /** 运费余额：母单余额按剩余金额口径 */
  remainFee?: number
  rebateTotal?: number
  validFreight?: number
  inventoryTime?: string
  createTime?: string
}

export interface PoolSummary {
  unitCount: number
  quantity: number
  weight: number
  volume: number
}

export interface PoolPage {
  records: PoolRow[]
  total: number
  page: number
  pageSize: number
  summary: PoolSummary
}

/* ------------------------------ 已配载（右栏） ------------------------------ */

export interface LoadedRow {
  tripWaybillId: number
  tripDestId?: number
  subTripNo?: string
  destDeptId?: number
  destDeptName?: string
  waybillId: number
  waybillNo: string
  parentNo?: string
  isChild?: number
  unitType?: number
  splitRatio?: number
  status?: number
  payMethod?: number
  /** 0=未结算 1=已结算 2=部分结算 3=无需结算 */
  settleStatus?: number
  loadStatus?: number
  customerName?: string
  senderName?: string
  receiverName?: string
  destName?: string
  goodsName?: string
  quantity?: number
  weight?: number
  volume?: number
  prepaidFee?: number
  collectFee?: number
  returnFee?: number
  monthlyFee?: number
  totalFee?: number
  rebateTotal?: number
  /** 装车运费：配载快照金额 */
  loadFee?: number
  /** 装车返款：配载快照返款 */
  loadRebate?: number
  validFreight?: number
  allocatedFee?: number
  profitCost?: number
  grossProfit?: number
  loadTime?: string
}

export interface LoadedSummary {
  unitCount: number
  quantity: number
  weight: number
  volume: number
  totalFee: number
  rebateTotal: number
  grossProfit: number
}

export interface LoadedPage {
  records: LoadedRow[]
  total: number
  page: number
  pageSize: number
  summary: LoadedSummary
}

/* ------------------------------ 配载/移出结果 ------------------------------ */

export interface LoadFailure {
  waybillId: number
  waybillNo?: string
  reason: string
}

export interface LoadResult {
  successCount: number
  failures: LoadFailure[]
  warnings: string[]
}

/* ------------------------------ 拆单预览/拆单装车 ------------------------------ */

export interface SplitAmounts {
  quantity: number
  weight: number
  volume: number
  prepaidFee: number
  collectFee: number
  returnFee: number
  monthlyFee: number
  deliveryFee: number
  totalFee: number
  cashBack: number
  oweBack: number
  rebateTotal: number
  validFreight: number
}

export interface SplitResult {
  parentWaybillId: number
  parentWaybillNo: string
  originalQuantity: number
  originalWeight: number
  originalVolume: number
  remainingQuantityBefore: number
  remainingWeightBefore: number
  remainingVolumeBefore: number
  splitQuantity: number
  splitRatio: number
  child: SplitAmounts
  parentRemaining: SplitAmounts
  childWaybillId?: number
  childWaybillNo?: string
  childSeq?: number
  childStatus?: number
  routeNodeCount?: number
}

/* ------------------------------ 费用分摊 ------------------------------ */

export interface FeeItemTotal {
  feeCode: string
  feeName: string
  amount: number
  profitEnabled?: boolean
}

export interface FeeUnit {
  tripWaybillId: number
  waybillId: number
  waybillNo: string
  parentNo?: string
  isChild?: number
  quantity?: number
  weight?: number
  volume?: number
  chargeWeight?: number
  volumeWeightRatio?: number
  basis: number
  ratio: number
  fees: Record<string, number>
  allocatedFee: number
  profitCost: number
}

export interface FeeSummary {
  unitCount: number
  incomeTotal: number
  rebateTotal: number
  costTotal: number
  grossProfit: number
}

export interface FeePreview {
  tripId: number
  allocMethod: number
  allocMethodName?: string
  basisTotal: number
  items: FeeItemTotal[]
  units: FeeUnit[]
  summary: FeeSummary
  /** 到站付运输费：按目的网点的录入明细 */
  destTransportFees?: FeeDestTransport[]
}

export interface FeeDestTransport {
  tripDestId: number
  destDeptName: string
  feeCode?: string | null
  feeName?: string
  amount: number
}

export interface FeeTypeRow {
  id: number | null
  feeCode: string
  feeName: string
  /** 1=收入 2=成本 3=代收 4=代付 */
  feeCategory: number
  feeCategoryName: string
  enabled: boolean
  profitEnabled: boolean
  /** 1=收入 2=成本；代收/代付为空 */
  profitDirection?: number | null
  /** 是否系统内置：内置项不可启停/删除 */
  isBuiltin: boolean
  sourceField?: string | null
  sortOrder: number
  remark?: string | null
  /** 内置收入四项：不可编辑/启停 */
  readonly: boolean
}

export interface FeeTypeCounts {
  income: number
  cost: number
  collect: number
  payable: number
}

export interface FeeTypePage {
  rows: FeeTypeRow[]
  total: number
  page: number
  pageSize: number
  counts: FeeTypeCounts
}

/* ------------------------------ 车辆/费用/日志/打印 ------------------------------ */

export interface TripVehiclePayload {
  vehicleId?: number | null
  plateNo?: string
  vehicleType?: string
  vehicleLoad?: number | null
  vehicleVolume?: number | null
  driverId?: number | null
  driverName?: string
  driverPhone?: string
}

export interface TripFeeItemPayload {
  feeCode: string
  amount: number
}

export interface TripFeeSavePayload {
  allocMethod: number
  items: TripFeeItemPayload[]
  /** 到站付运输费：按目的网点录入 */
  destItems: TripFeeDestItemPayload[]
}

export interface TripFeeDestItemPayload {
  tripDestId: number
  feeCode: string
  amount: number
}

export interface TripLog {
  id: number
  actionType: number
  actionName?: string
  destId?: number
  reason?: string
  operatorName?: string
  beforeSnapshot?: string
  afterSnapshot?: string
  createTime?: string
}

export interface TripPrintRow {
  tripWaybillId: number
  waybillNo: string
  parentNo?: string
  isChild?: number
  subTripNo?: string
  destHubName?: string
  destName?: string
  customerName?: string
  receiverName?: string
  receiverPhone?: string
  goodsName?: string
  quantity?: number
  weight?: number
  volume?: number
  prepaidFee?: number
  collectFee?: number
  returnFee?: number
  monthlyFee?: number
  totalFee?: number
  rebateTotal?: number
  validFreight?: number
}

export interface TripPrintData {
  header: {
    tripId: number
    tripNo: string
    tripName?: string
    tripStatus?: number
    originDeptName?: string
    destNames?: string
    plateNo?: string
    vehicleType?: string
    vehicleLoad?: number
    vehicleVolume?: number
    driverName?: string
    driverPhone?: string
    planDepartTime?: string
    departTime?: string
    planArriveTime?: string
    allocMethodName?: string
  }
  rows: TripPrintRow[]
  totals: {
    unitCount?: number
    quantity?: number
    weight?: number
    volume?: number
    totalFee?: number
    rebateTotal?: number
    validFreight?: number
  }
}

/* ------------------------------ 到货卸车列表（P3） ------------------------------ */

export interface UnloadListRow {
  tripId: number
  tripNo: string
  tripName?: string
  tripStatus: number
  tripStatusName?: string
  destId: number
  subTripNo: string
  destDeptId?: number
  destDeptName?: string
  /** 10待发车 20在途 30已到站 40完成卸车 */
  subStatus: number
  subStatusName?: string
  /** 父车次：始发网点 */
  originDeptId?: number
  originDeptName?: string
  /** 父车次：计划/实际发车 */
  planDepartTime?: string
  departTime?: string
  /** 子车次：计划到站 */
  planArriveTime?: string
  arriveTime?: string
  unloadTime?: string
  /** 父车次：车辆与司机 */
  plateNo?: string
  driverName?: string
  driverPhone?: string
  vehicleType?: string
  /** 子车次汇总（排除大车直送、排除作废运单） */
  unitCount?: number
  quantity?: number
  weight?: number
  volume?: number
  /** 代收款合计：运单 cod_amount 合计 */
  codAmount?: number
  /** 到付运费：运单 collect_fee 合计 */
  totalCollectFreight?: number
  /** 子车次：到站付运输费(FEE0012)、到站卸车费(FEE0019)、到站其他费(FEE0020) */
  arrivalTransportFee?: number
  arrivalUnloadFee?: number
  arrivalUnloadFeeValid?: boolean
  arrivalOtherFee?: number
  arrivalOtherFeeValid?: boolean
  arriveByName?: string
  unloadByName?: string
  /** 父车次：关闭信息与备注 */
  closeReason?: string
  closeTime?: string
  closeByName?: string
  remark?: string
  createTime?: string
  updateTime?: string
  unloadedCount?: number
  readonly?: boolean
  canArrive?: boolean
  canUnload?: boolean
  canCancelArrive?: boolean
}

export interface UnloadListSummary {
  rowCount: number
  quantity: number
  weight: number
  volume: number
  codAmount: number
  totalCollectFreight: number
  arrivalTransportFee: number
  arrivalUnloadFee: number
  arrivalOtherFee: number
}

export interface UnloadListPage {
  records: UnloadListRow[]
  total: number
  page: number
  pageSize: number
  summary: UnloadListSummary
}

/* ------------------------------ 到站卸车作业页（P4） ------------------------------ */

export interface UnloadTripInfo {
  tripId: number
  tripNo: string
  tripName?: string
  tripStatus: number
  tripStatusName?: string
  tripCategory?: number
  plateNo?: string
  driverName?: string
  originDeptName?: string
}

export interface UnloadDestInfo {
  destId: number
  subTripNo: string
  destDeptId?: number
  destDeptName?: string
  subStatus: number
  arriveTime?: string
  unloadTime?: string
}

export interface UnloadCounts {
  all: number
  pending: number
  done: number
}

export interface UnloadSummary {
  unitCount: number
  quantity: number
  weight: number
  volume: number
}

export interface UnloadRecord {
  tripWaybillId: number
  waybillId: number
  waybillNo: string
  parentNo?: string
  isChild?: number
  status: number
  statusName?: string
  deliveryMethod?: number
  deliveryMethodName?: string
  routeEndType?: number
  routeEndTypeName?: string
  destName?: string
  goodsName?: string
  quantity?: number
  weight?: number
  volume?: number
  freightFee?: number
  deliveryFee?: number
  collectFee?: number
  receiverName?: string
  receiverPhone?: string
  createTime?: string
  remark?: string
  loadStatus?: number
  unloaded?: boolean
}

export interface UnloadPage {
  trip: UnloadTripInfo
  dest: UnloadDestInfo
  counts: UnloadCounts
  summary: UnloadSummary
  records: UnloadRecord[]
  total: number
  page: number
  pageSize: number
  feeVisible?: boolean
  feeEditable?: boolean
  unloadFeeValid?: boolean
  otherFeeValid?: boolean
  arrivalUnloadFee?: number
  arrivalOtherFee?: number
  arrivalTransportFee?: number
  allocMethod?: number
  allocMethodName?: string
  canCancelArrive?: boolean
  canCancelUnload?: boolean
  readonly?: boolean
}

/* ------------------------------ 到站费用（#36/#36a） ------------------------------ */

export interface ArrivalFeeUnit {
  tripWaybillId: number
  waybillNo: string
  quantity?: number
  weight?: number
  volume?: number
  chargeWeight?: number
  basis: number
  ratio: number
  /** feeCode → 本票分摊金额 */
  fees: Record<string, number>
  allocatedFee: number
}

export interface ArrivalFeeResult {
  tripId: number
  destId: number
  unloadFee: number
  otherFee: number
  total: number
  unloadFeeValid: boolean
  otherFeeValid: boolean
  allocMethod: number
  allocMethodName?: string
  units: ArrivalFeeUnit[]
}

export interface DestActionResult {
  tripId: number
  destId: number
  tripStatus?: number
  tripStatusName?: string
  destStatus?: number
  affectedWaybills?: number
  affectedUnits?: number
  invalidFeeCount?: number
}

/* ------------------------------ 费用类型配置（#26-#30） ------------------------------ */

/** 未配置的费用项目录（新增下拉） */
export interface FeeTypeCatalogItem {
  feeCode: string
  feeName: string
  feeCategory: number
  defaultDirection?: number | null
  configured: boolean
}

export interface FeeTypeCreatePayload {
  feeCategory: number
  feeName: string
  enabled?: boolean
  profitEnabled?: boolean
  sortOrder?: number
  remark?: string
}

export interface FeeTypeUpdatePayload {
  enabled?: boolean
  profitEnabled?: boolean
  sortOrder?: number
  remark?: string
}

/* ------------------------------ 运单毛利公式（#38-#40） ------------------------------ */

export interface GrossFormulaItem {
  feeCode: string
  name: string
  side: 'add' | 'sub'
}

export interface GrossFormulaHistory {
  version: number
  updatedBy: string
  updatedAt: string
  summary: string
  /** 该版本的公式快照；早期历史可能为空，空则不可回滚 */
  items?: GrossFormulaItem[] | null
  rebateDeduct?: boolean | null
}

export interface GrossFormulaCandidate {
  feeCode: string
  feeName: string
  side: 'add' | 'sub'
  sourceField?: string | null
  readonly: boolean
}

export interface GrossFormula {
  version: number
  rebateDeduct: boolean
  items: GrossFormulaItem[]
  updatedBy: string
  updatedAt: string
  formulaText: string
  history: GrossFormulaHistory[]
  incomeCandidates: GrossFormulaCandidate[]
  costCandidates: GrossFormulaCandidate[]
}

export interface GrossFormulaSavePayload {
  version?: number
  rebateDeduct: boolean
  items: GrossFormulaItem[]
  summary?: string
}

export interface GrossFormulaRollbackPayload {
  /** 当前版本，用于乐观锁 */
  version: number
  /** 目标历史版本 */
  targetVersion: number
}

export interface GrossFormulaTrialLine {
  feeCode: string
  name: string
  side: 'add' | 'sub'
  amount: number
}

export interface GrossFormulaTrialTripCheck {
  tripId: number
  tripGross: number
  sumTicketGross: number
  diff: number
  balanced: boolean
}

export interface GrossFormulaTrial {
  tripWaybillId?: number
  waybillId?: number
  waybillNo?: string
  incomeItems: GrossFormulaTrialLine[]
  rebate: number
  rebateDeduct: boolean
  costItems: GrossFormulaTrialLine[]
  incomeTotal: number
  rebateTotal: number
  costTotal: number
  gross: number
  formulaText: string
  tripCheck?: GrossFormulaTrialTripCheck | null
}
