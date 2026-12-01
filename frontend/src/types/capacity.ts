/** 运力管理：车型 / 车辆 / 证件 */

export interface CapacityPage<T> {
  records: T[]
  total: number
  page: number
  pageSize: number
}

export interface DictOption {
  value: number
  label: string
}

export interface DeptOption {
  id: number
  deptName: string
  parentId?: number
}

export interface VehicleModelOption {
  id: number
  modelName: string
  lengthM?: number
}

export interface VehicleModelVO {
  id: number
  modelName: string
  lengthM?: number
  deptId?: number | null
  deptName?: string
  usageScope: number
  usageScopeText?: string
  sortOrder?: number
  status?: boolean
  remark?: string
  createTime?: string
  updateByName?: string
  updateTime?: string
  scopeDeptIds?: number[]
}

export interface VehicleModelSavePayload {
  modelName: string
  lengthM: number
  usageScope: number
  scopeDeptIds?: number[]
  sortOrder?: number
  status?: boolean
  remark?: string | null
}

export interface VehicleFileInfo {
  id: number
  docType: string
  side?: string
  originalName: string
  contentType?: string
  fileSize?: number
  ocrStatus?: number
  createTime?: string
}

export interface VehicleVO {
  id: number
  plateNo: string
  vehicleCategory: number
  vehicleCategoryText?: string
  modelId?: number | null
  modelName?: string
  modelLengthM?: number
  vehicleType?: string
  vehicleLoad?: number
  vehicleVolume?: number
  energyType?: number | null
  energyTypeText?: string
  fleetOwnership: number
  fleetOwnershipText?: string
  usageScope: number
  usageScopeText?: string
  deptId: number
  deptName?: string
  driverName?: string
  driverPhone?: string
  status?: boolean
  remark?: string
  driverLicenseNo?: string
  vehicleLicenseNo?: string
  transportPermitNo?: string
  driverLicenseFrontFileId?: number | null
  driverLicenseBackFileId?: number | null
  vehicleLicenseFrontFileId?: number | null
  vehicleLicenseBackFileId?: number | null
  transportPermitFileId?: number | null
  updateByName?: string
  updateTime?: string
  scopeDeptIds?: number[]
  files?: VehicleFileInfo[]
}

export interface VehicleOptionVO {
  id: number
  plateNo: string
  vehicleCategory?: number
  modelId?: number | null
  modelName?: string
  vehicleType?: string
  vehicleLoad?: number
  vehicleVolume?: number
}

export interface VehicleFormOptions {
  categories: DictOption[]
  energyTypes: DictOption[]
  fleetOwnerships: DictOption[]
  usageScopes: DictOption[]
  models: VehicleModelOption[]
  depts: DeptOption[]
}

export interface VehicleSavePayload {
  plateNo: string
  vehicleCategory: number
  modelId?: number | null
  vehicleType?: string | null
  vehicleLoad?: number | null
  vehicleVolume?: number | null
  energyType?: number | null
  fleetOwnership: number
  usageScope: number
  scopeDeptIds?: number[]
  deptId: number
  driverName?: string | null
  driverPhone?: string | null
  status?: boolean
  remark?: string | null
  driverLicenseFrontFileId?: number | null
  driverLicenseBackFileId?: number | null
  driverLicenseNo?: string | null
  vehicleLicenseFrontFileId?: number | null
  vehicleLicenseBackFileId?: number | null
  vehicleLicenseNo?: string | null
  transportPermitFileId?: number | null
  transportPermitNo?: string | null
}

export interface VehicleQueryParams {
  keyword?: string
  vehicleCategory?: number | null
  status?: boolean | null
  fleetOwnership?: number | null
  usageScope?: number | null
  deptId?: number | null
  pageNum: number
  pageSize: number
  sortBy?: string
  sortOrder?: string
}

export interface VehicleModelQueryParams {
  keyword?: string
  usageScope?: number | null
  status?: boolean | null
  pageNum: number
  pageSize: number
  sortBy?: string
  sortOrder?: string
}
