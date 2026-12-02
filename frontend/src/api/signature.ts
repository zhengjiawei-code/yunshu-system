import request from '@/utils/request'
import type {
  CancelApplyPage,
  CancelApplyPayload,
  CancelApplyResult,
  CancelApprovePayload,
  CancelApproveResult,
  SignaturePage,
  SignatureSignPayload,
  SignatureSignResult
} from '@/types/signature'

/** 待签收列表：到站待提/到站待送/到站待转 */
export function getPendingSignaturePage(params: Record<string, unknown>) {
  return request<SignaturePage>({ url: '/v1/signature/waybills/pending', method: 'get', params })
}

/** 已签收列表 */
export function getSignedSignaturePage(params: Record<string, unknown>) {
  return request<SignaturePage>({ url: '/v1/signature/waybills/signed', method: 'get', params })
}

/** 运单签收（批量） */
export function signWaybills(data: SignatureSignPayload) {
  return request<SignatureSignResult>({ url: '/v1/signature/sign', method: 'post', data })
}

/** 申请取消签收（批量） */
export function applyCancelSign(data: CancelApplyPayload) {
  return request<CancelApplyResult>({ url: '/v1/signature/cancel-applies', method: 'post', data })
}

/** 取消签收申请列表 */
export function getCancelApplyPage(params: Record<string, unknown>) {
  return request<CancelApplyPage>({ url: '/v1/signature/cancel-applies', method: 'get', params })
}

/** 审批取消签收申请 */
export function approveCancelApply(data: CancelApprovePayload) {
  return request<CancelApproveResult>({
    url: '/v1/signature/cancel-applies/approve',
    method: 'post',
    data
  })
}

/** 撤销待审批的取消申请 */
export function revokeCancelApply(applyId: number) {
  return request<{ applyNo: string; approveText: string }>({
    url: '/v1/signature/cancel-applies/revoke',
    method: 'post',
    data: { applyId }
  })
}
