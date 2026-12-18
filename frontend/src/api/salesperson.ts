import request from '@/utils/request'
import type {
  SalespersonPage,
  SalespersonRecord,
  SalespersonSavePayload
} from '@/types/customer'

/** 列表查询：入参为列表页拼好的列筛选参数（f_ 前缀），统一按 Record 透传 */
export function getSalespersonPage(query: Record<string, unknown>): Promise<SalespersonPage> {
  return request({ url: '/v1/customer/salespersons/page', method: 'get', params: query })
}

/** 导出：后端按当前筛选全量导出；传 ids 时只导勾选记录 */
export function exportSalespersons(params: Record<string, unknown>): Promise<Blob> {
  return request({ url: '/v1/customer/salespersons/export', method: 'get', params, responseType: 'blob' })
}

export function getSalespersonOptions(): Promise<SalespersonRecord[]> {
  return request({ url: '/v1/customer/salespersons/options', method: 'get' })
}

export function getSalespersonDetail(id: number): Promise<SalespersonRecord> {
  return request({ url: `/v1/customer/salespersons/${id}`, method: 'get' })
}

export function createSalesperson(payload: SalespersonSavePayload): Promise<number> {
  return request({ url: '/v1/customer/salespersons', method: 'post', data: payload })
}

export function updateSalesperson(id: number, payload: SalespersonSavePayload): Promise<void> {
  return request({ url: `/v1/customer/salespersons/${id}`, method: 'put', data: payload })
}

export function updateSalespersonStatus(id: number, status: number): Promise<void> {
  return request({ url: `/v1/customer/salespersons/${id}/status`, method: 'put', data: { status } })
}

export function deleteSalesperson(id: number): Promise<void> {
  return request({ url: `/v1/customer/salespersons/${id}`, method: 'delete' })
}
