/** 签收管理：运单签收 + 取消签收审批 */

export interface SignatureWaybillRecord {
  id: number
  waybillNo: string
  status: number
  routeEndType?: number
  deliveryMethod?: number
  customerName?: string
  receiverName?: string
  receiverPhone?: string
  receiverAddress?: string
  goodsName?: string
  quantity?: number
  weight?: number
  volume?: number
  collectFee?: number
  codAmount?: number
  signName?: string
  signTime?: string
  signBeforeStatus?: number
  arriveTime?: string
  dispatchFee?: number
  transferFee?: number
  transferDeliveryFee?: number
  approveStatus?: number
  approveText?: string
  approveTip?: string
  beforeStatus?: number
  beforeStatusText?: string
  createTime?: string
  updateTime?: string
}

export interface SignaturePage {
  data: SignatureWaybillRecord[]
  total: number
  page: number
  pageSize: number
  summary: Record<string, number>
}

export interface SignatureSignPayload {
  waybillIds: number[]
  signName: string
  signIdCard?: string
  signRemark?: string
}

export interface SignatureSignResult {
  signName: string
  signTime: string
  waybillCount: number
  receiverName?: string
  waybillNos: string[]
}

export interface CancelApplyPayload {
  waybillIds: number[]
  applyReason: string
}

export interface CancelApplyResult {
  count: number
  applyNos: string[]
}

export interface CancelApplyRecord {
  id: number
  applyNo: string
  waybillId: number
  waybillNo: string
  beforeStatus?: number
  beforeStatusText?: string
  applyReason: string
  applyUserId?: number
  applyUserName?: string
  applyTime: string
  approveStatus: number
  approveStatusText?: string
  approveUserId?: number
  approveUserName?: string
  approveTime?: string
  approveRemark?: string
  approveTip?: string
  status?: number
  statusText?: string
  updateTime?: string
}

export interface CancelApplyPage {
  data: CancelApplyRecord[]
  total: number
  page: number
  pageSize: number
}

export interface CancelApprovePayload {
  applyIds: number[]
  approveResult: 1 | 2
  approveRemark?: string
}

export interface CancelApproveResult {
  successCount: number
  items: Array<{
    applyNo: string
    approveResult: number
    approveText: string
    approveTip?: string
  }>
}
