import request from '@/utils/request'
import type {
  SalespersonPage,
  SalespersonQuery,
  SalespersonRecord,
  SalespersonSavePayload
} from '@/types/customer'

export function getSalespersonPage(query: SalespersonQuery): Promise<SalespersonPage> {
  return request({ url: '/v1/customer/salespersons/page', method: 'get', params: query })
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
