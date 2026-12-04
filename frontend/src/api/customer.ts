import request from '@/utils/request'
import type {
  CustomerCredit,
  CustomerMatch,
  CustomerPage,
  CustomerRecord,
  CustomerSalespersonResolve,
  CustomerSavePayload,
  RouteOption
} from '@/types/customer'

/** 列表查询：除分页/排序外，字段筛选统一使用 f_ 前缀（creditLimit 等区间用 ~ 分隔） */
export function getCustomerPage(query: Record<string, unknown>): Promise<CustomerPage> {
  return request({ url: '/v1/customer/archives/page', method: 'get', params: query })
}

export function getCustomerDetail(id: number): Promise<CustomerRecord> {
  return request({ url: `/v1/customer/archives/${id}`, method: 'get' })
}

export function getCustomerCredit(id: number): Promise<CustomerCredit> {
  return request({ url: `/v1/customer/archives/${id}/credit`, method: 'get' })
}

export function createCustomer(payload: CustomerSavePayload): Promise<number> {
  return request({ url: '/v1/customer/archives', method: 'post', data: payload })
}

export function updateCustomer(id: number, payload: CustomerSavePayload): Promise<void> {
  return request({ url: `/v1/customer/archives/${id}`, method: 'put', data: payload })
}

export function updateCustomerStatus(id: number, status: number): Promise<void> {
  return request({ url: `/v1/customer/archives/${id}/status`, method: 'put', data: { status } })
}

export function deleteCustomer(id: number): Promise<void> {
  return request({ url: `/v1/customer/archives/${id}`, method: 'delete' })
}

/** 开单页反查：按发货人或电话，返回全部可用客户 */
export function matchCustomer(params: { senderName?: string; senderPhone?: string }): Promise<CustomerMatch> {
  return request({ url: '/v1/customer/archives/match', method: 'get', params })
}

/** 按客户 + 线路链路解析业务员 */
export function resolveCustomerSalesperson(
  id: number,
  routeKeys: string[]
): Promise<CustomerSalespersonResolve | null> {
  return request({
    url: `/v1/customer/archives/${id}/salesperson`,
    method: 'get',
    params: { routeKeys: routeKeys.join(',') || undefined }
  })
}

export function getRouteOptions(keyword?: string): Promise<RouteOption[]> {
  return request({ url: '/v1/customer/archives/route-options', method: 'get', params: { keyword } })
}

export function uploadCustomerContract(id: number, file: File) {
  const data = new FormData()
  data.append('file', file)
  return request({
    url: `/v1/customer/archives/${id}/contracts`,
    method: 'post',
    data,
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

export function deleteCustomerContract(fileId: number): Promise<void> {
  return request({ url: `/v1/customer/archives/contracts/${fileId}`, method: 'delete' })
}

/** 合同是鉴权接口，必须带 token 取 blob 再打开，不能直接 window.open */
export function downloadCustomerContract(fileId: number): Promise<Blob> {
  return request({
    url: `/v1/customer/archives/contracts/${fileId}`,
    method: 'get',
    responseType: 'blob'
  }) as unknown as Promise<Blob>
}
