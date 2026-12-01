import request from '@/utils/request'
import type {
  CapacityPage,
  DeptOption,
  VehicleFormOptions,
  VehicleFileInfo,
  VehicleModelOption,
  VehicleModelQueryParams,
  VehicleModelSavePayload,
  VehicleModelVO,
  VehicleOptionVO,
  VehicleQueryParams,
  VehicleSavePayload,
  VehicleVO
} from '@/types/capacity'

/* ------------------------------ 车型 ------------------------------ */

export function getVehicleModelPage(params: VehicleModelQueryParams) {
  return request<CapacityPage<VehicleModelVO>>({
    url: '/v1/capacity/vehicle-models/page',
    method: 'get',
    params
  })
}

export function getVehicleModelOptions() {
  return request<VehicleModelOption[]>({ url: '/v1/capacity/vehicle-models/options', method: 'get' })
}

export function getVehicleModelDetail(id: number) {
  return request<VehicleModelVO>({ url: `/v1/capacity/vehicle-models/${id}`, method: 'get' })
}

export function createVehicleModel(data: VehicleModelSavePayload) {
  return request<number>({ url: '/v1/capacity/vehicle-models', method: 'post', data })
}

export function updateVehicleModel(id: number, data: VehicleModelSavePayload) {
  return request<void>({ url: `/v1/capacity/vehicle-models/${id}`, method: 'put', data })
}

export function updateVehicleModelStatus(id: number, status: boolean) {
  return request<void>({ url: `/v1/capacity/vehicle-models/${id}/status`, method: 'put', data: { status } })
}

export function deleteVehicleModel(id: number) {
  return request<void>({ url: `/v1/capacity/vehicle-models/${id}`, method: 'delete' })
}

/* ------------------------------ 车辆 ------------------------------ */

export function getVehiclePage(params: VehicleQueryParams) {
  return request<CapacityPage<VehicleVO>>({ url: '/v1/capacity/vehicles/page', method: 'get', params })
}

export function getVehicleFormOptions() {
  return request<VehicleFormOptions>({ url: '/v1/capacity/vehicles/form-options', method: 'get' })
}

export function getVehicleOptions(category?: number) {
  return request<VehicleOptionVO[]>({
    url: '/v1/capacity/vehicles/options',
    method: 'get',
    params: category == null ? {} : { category }
  })
}

export function getVehicleDetail(id: number) {
  return request<VehicleVO>({ url: `/v1/capacity/vehicles/${id}`, method: 'get' })
}

export function createVehicle(data: VehicleSavePayload) {
  return request<number>({ url: '/v1/capacity/vehicles', method: 'post', data })
}

export function updateVehicle(id: number, data: VehicleSavePayload) {
  return request<void>({ url: `/v1/capacity/vehicles/${id}`, method: 'put', data })
}

export function updateVehicleStatus(id: number, status: boolean) {
  return request<void>({ url: `/v1/capacity/vehicles/${id}/status`, method: 'put', data: { status } })
}

export function deleteVehicle(id: number) {
  return request<void>({ url: `/v1/capacity/vehicles/${id}`, method: 'delete' })
}

/* ------------------------------ 证件文件 ------------------------------ */

export function uploadVehicleFile(file: File, docType: string, side?: string) {
  const data = new FormData()
  data.append('file', file)
  data.append('docType', docType)
  if (side) data.append('side', side)
  return request<VehicleFileInfo>({
    url: '/v1/capacity/vehicle-files',
    method: 'post',
    data,
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

/** 鉴权下载：返回 Blob，由页面转成临时地址查看 */
export function downloadVehicleFile(id: number) {
  return request<Blob>({
    url: `/v1/capacity/vehicle-files/${id}`,
    method: 'get',
    responseType: 'blob'
  })
}

export function requestVehicleOcr(id: number) {
  return request<{ fileId: number; status: number; message: string; number?: string }>({
    url: `/v1/capacity/vehicle-files/${id}/ocr`,
    method: 'post'
  })
}

/** 车辆表单机构下拉复用车辆表单选项接口 */
export async function getCapacityDeptOptions(): Promise<DeptOption[]> {
  const options = await getVehicleFormOptions()
  return options.depts || []
}
