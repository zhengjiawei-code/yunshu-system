import request from '@/utils/request'
import type {
  DispatchDetail,
  DispatchPage,
  DispatchRemovePayload,
  DispatchSavePayload,
  DispatchSaveResult,
  DispatchSignPayload,
  DispatchSignResult
} from '@/types/delivery'

/** 派送运单列表：固定口径 送货 + 到站待送/已签收，支持列筛选/排序/合计 */
export function getDispatchWaybillPage(params: Record<string, unknown>) {
  return request<DispatchPage>({ url: '/v1/delivery/dispatch/waybills', method: 'get', params })
}

/** 派送运单列表 CSV 导出（当前筛选全量；ids 非空时只导勾选） */
export function exportDispatchList(params: Record<string, unknown>) {
  return request<Blob>({
    url: '/v1/delivery/dispatch/export',
    method: 'get',
    params,
    responseType: 'blob'
  })
}

/** 派送任务详情（修改抽屉回显） */
export function getDispatchDetail(dispatchId: number) {
  return request<DispatchDetail>({ url: `/v1/delivery/dispatch/${dispatchId}`, method: 'get' })
}

/** 新建派送 */
export function createDispatch(data: DispatchSavePayload) {
  return request<DispatchSaveResult>({ url: '/v1/delivery/dispatch/create', method: 'post', data })
}

/** 修改派送（不可增减运单） */
export function updateDispatch(dispatchId: number, data: DispatchSavePayload) {
  return request<DispatchSaveResult>({
    url: `/v1/delivery/dispatch/${dispatchId}/update`,
    method: 'post',
    data
  })
}

/** 取消派送（勾选运单移出任务） */
export function removeDispatchItems(dispatchId: number, data: DispatchRemovePayload) {
  return request<DispatchSaveResult>({
    url: `/v1/delivery/dispatch/${dispatchId}/remove-items`,
    method: 'post',
    data
  })
}

/** 派送签收（同一任务、同一收货人） */
export function signDispatch(data: DispatchSignPayload) {
  return request<DispatchSignResult>({ url: '/v1/delivery/dispatch/sign', method: 'post', data })
}
