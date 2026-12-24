import request from '@/utils/request'
import type {
  BillDetail,
  BillOplog,
  BillRecord,
  BranchReconCellKey,
  BranchReconColumn,
  BranchReconDestDept,
  BranchReconPage,
  BranchReconPreview,
  BranchReconStartPayload,
  BranchReconWaybillRow,
  FinancePage,
  FinanceTradeDetail,
  FinanceTradeRecord,
  PayChannel,
  PayChannelPayload,
  StartVerificationPayload,
  VerificationRow,
  VerificationTab,
  WaybillVerifyInfo
} from '@/types/finance'

/* ------------------------------ 核销管理 ------------------------------ */

export function getVerificationPage(params: Record<string, unknown>) {
  return request<FinancePage<VerificationRow>>({ url: '/v1/finance/verification/page', method: 'get', params })
}

export function getVerificationTab(tab: string) {
  return request<VerificationTab>({ url: `/v1/finance/verification/options/${tab}`, method: 'get' })
}

/** 发起核销。失败由发起核销弹窗就地提示 */
export function startVerification(data: StartVerificationPayload, idemKey: string) {
  return request<BillDetail>({
    url: '/v1/finance/verification/start',
    method: 'post',
    data,
    headers: { 'Idempotency-Key': idemKey },
    silent: true
  })
}

export function exportVerification(params: Record<string, unknown>) {
  return request<Blob>({ url: '/v1/finance/verification/export', method: 'get', params, responseType: 'blob' })
}

/** 运单详情 · 核销信息（一个费用项一行）。失败由核销面板就地提示 */
export function getWaybillVerifyInfo(waybillId: number, params: Record<string, unknown> = {}) {
  return request<WaybillVerifyInfo>({
    url: `/v1/finance/verification/waybill/${waybillId}/verify-info`,
    method: 'get',
    params,
    silent: true
  })
}

export function exportWaybillVerifyInfo(waybillId: number, params: Record<string, unknown> = {}) {
  return request<Blob>({
    url: `/v1/finance/verification/waybill/${waybillId}/verify-info/export`,
    method: 'get',
    params,
    responseType: 'blob'
  })
}

/* ------------------------------ 账单中心 ------------------------------ */

export function getBillPage(params: Record<string, unknown>) {
  return request<FinancePage<BillRecord>>({ url: '/v1/finance/bills/page', method: 'get', params })
}

export function getBillDetail(id: number) {
  return request<BillDetail>({ url: `/v1/finance/bills/${id}`, method: 'get' })
}

export function auditBill(id: number, data: { result: number; remark?: string }) {
  return request<BillDetail>({ url: `/v1/finance/bills/${id}/audit`, method: 'post', data })
}

export function cancelAuditBill(id: number, data: { reason: string }) {
  return request<BillDetail>({ url: `/v1/finance/bills/${id}/cancel-audit`, method: 'post', data })
}

export function settleBill(id: number, data: { remark?: string }) {
  return request<BillDetail>({ url: `/v1/finance/bills/${id}/settle`, method: 'post', data })
}

export function cancelSettleBill(id: number, data: { reason: string }) {
  return request<BillDetail>({ url: `/v1/finance/bills/${id}/cancel-settle`, method: 'post', data })
}

export function revokeBill(id: number, data: { reason: string }) {
  return request<void>({ url: `/v1/finance/bills/${id}/revoke`, method: 'post', data })
}

export function getBillOplogs(billNo: string) {
  return request<BillOplog[]>({ url: '/v1/finance/bills/oplogs', method: 'get', params: { billNo } })
}

export function exportBills(params: Record<string, unknown>) {
  return request<Blob>({ url: '/v1/finance/bills/export', method: 'get', params, responseType: 'blob' })
}

/* ------------------------------ 网点对账 ------------------------------ */

export function getBranchReconPage(params: Record<string, unknown>) {
  return request<BranchReconPage>({ url: '/v1/finance/branch-recon/page', method: 'get', params })
}

export function getBranchReconWaybills(tripDestId: number) {
  return request<BranchReconWaybillRow[]>({
    url: '/v1/finance/branch-recon/waybills',
    method: 'get',
    params: { tripDestId }
  })
}

export function getBranchReconColumns() {
  return request<BranchReconColumn[]>({ url: '/v1/finance/branch-recon/columns', method: 'get' })
}

export function getBranchReconDestDepts() {
  return request<BranchReconDestDept[]>({ url: '/v1/finance/branch-recon/dest-depts', method: 'get' })
}

export function getBranchReconReadMode() {
  return request<{ readOnly: boolean; deptId: number | null }>({
    url: '/v1/finance/branch-recon/read-mode',
    method: 'get'
  })
}

/** 网点对账试算。失败由发起对账抽屉就地提示 */
export function previewBranchRecon(data: { tripDestIds: number[]; items: BranchReconCellKey[] }) {
  return request<BranchReconPreview>({
    url: '/v1/finance/branch-recon/preview',
    method: 'post',
    data,
    silent: true
  })
}

/** 发起网点对账。失败由发起对账抽屉就地提示 */
export function startBranchRecon(data: BranchReconStartPayload, idemKey: string) {
  return request<BillDetail>({
    url: '/v1/finance/branch-recon/start',
    method: 'post',
    data,
    headers: { 'Idempotency-Key': idemKey },
    silent: true
  })
}

export function getBranchReconDetail(billId: number) {
  return request<BillDetail>({ url: `/v1/finance/branch-recon/detail/${billId}`, method: 'get' })
}

/* ------------------------------ 收支交易明细 ------------------------------ */

export function getTradePage(params: Record<string, unknown>) {
  return request<FinancePage<FinanceTradeRecord>>({ url: '/v1/finance/trades/page', method: 'get', params })
}

export function getTradeDetail(id: number) {
  return request<FinanceTradeDetail>({ url: `/v1/finance/trades/${id}`, method: 'get' })
}

export function exportTrades(params: Record<string, unknown>) {
  return request<Blob>({ url: '/v1/finance/trades/export', method: 'get', params, responseType: 'blob' })
}

/* ------------------------------ 收支方式 ------------------------------ */

export function getPayChannelPage(params: Record<string, unknown>) {
  return request<FinancePage<PayChannel>>({ url: '/v1/finance/pay-channels/page', method: 'get', params })
}

export function getPayChannelOptions(payDirection?: number, deptId?: number | null) {
  return request<PayChannel[]>({
    url: '/v1/finance/pay-channels/options',
    method: 'get',
    params: { payDirection, deptId: deptId ?? undefined }
  })
}

export function createPayChannel(data: PayChannelPayload) {
  return request<PayChannel>({ url: '/v1/finance/pay-channels', method: 'post', data })
}

export function updatePayChannel(id: number, data: PayChannelPayload) {
  return request<PayChannel>({ url: `/v1/finance/pay-channels/${id}`, method: 'put', data })
}

export function togglePayChannel(id: number, status: number) {
  return request<PayChannel>({ url: `/v1/finance/pay-channels/${id}/status`, method: 'put', params: { status } })
}

export function exportPayChannels(params: Record<string, unknown>) {
  return request<Blob>({ url: '/v1/finance/pay-channels/export', method: 'get', params, responseType: 'blob' })
}
