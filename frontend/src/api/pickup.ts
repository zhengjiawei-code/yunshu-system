import request from '@/utils/request'
import type {
  PickupConfirmPayload,
  PickupConfirmResult,
  PickupPage,
  PickupRecordPage,
  PickupToDispatchPayload,
  PickupToDispatchResult
} from '@/types/pickup'

/** 可提货运单列表：到站待提 + 自提 + 直达 */
export function getPickupWaybillPage(params: Record<string, unknown>) {
  return request<PickupPage>({ url: '/v1/pickup/waybills', method: 'get', params })
}

/** 确认提货（批量，同一收货人） */
export function confirmPickup(data: PickupConfirmPayload) {
  return request<PickupConfirmResult>({ url: '/v1/pickup/confirm', method: 'post', data })
}

/** 自提改送货（批量，逐票返回成功/失败） */
export function pickupToDispatch(data: PickupToDispatchPayload) {
  return request<PickupToDispatchResult>({ url: '/v1/pickup/to-dispatch', method: 'post', data })
}

/** 提货记录列表（追溯） */
export function getPickupRecords(params: Record<string, unknown>) {
  return request<PickupRecordPage>({ url: '/v1/pickup/records', method: 'get', params })
}
