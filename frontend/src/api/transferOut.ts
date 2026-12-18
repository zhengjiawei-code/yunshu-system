import request from '@/utils/request'
import type {
  TransferOutCancelPayload,
  TransferOutDetail,
  TransferOutPage,
  TransferOutResult,
  TransferOutSavePayload,
  TransferOutSignPayload
} from '@/types/transferOut'

/** 外转运单列表：固定口径 外转路由 + 到站待转/已签收 */
export function getTransferOutPage(params: Record<string, unknown>) {
  return request<TransferOutPage>({ url: '/v1/operation/transfer/page', method: 'get', params })
}

/** 外转运单列表 CSV 导出（当前筛选全量；ids 非空时只导勾选） */
export function exportTransferOutList(params: Record<string, unknown>) {
  return request<Blob>({
    url: '/v1/operation/transfer/export',
    method: 'get',
    params,
    responseType: 'blob'
  })
}

/** 外转详情（修改抽屉回显） */
export function getTransferOutDetail(waybillIds: number[]) {
  return request<TransferOutDetail>({
    url: '/v1/operation/transfer/detail',
    method: 'get',
    params: { waybillIds: waybillIds.join(',') }
  })
}

/** 新建转出（批量，原子） */
export function createTransferOut(data: TransferOutSavePayload) {
  return request<TransferOutResult>({ url: '/v1/operation/transfer', method: 'post', data })
}

/** 修改转出（不可增减运单） */
export function updateTransferOut(data: TransferOutSavePayload) {
  return request<TransferOutResult>({ url: '/v1/operation/transfer', method: 'put', data })
}

/** 取消转出（批量，原子） */
export function cancelTransferOut(data: TransferOutCancelPayload) {
  return request<TransferOutResult>({ url: '/v1/operation/transfer/cancel', method: 'post', data })
}

/** 外转签收（批量，同一收货人） */
export function signTransferOut(data: TransferOutSignPayload) {
  return request<TransferOutResult>({ url: '/v1/operation/transfer/sign', method: 'post', data })
}
