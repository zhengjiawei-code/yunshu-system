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
  driverId?: number | null
  driverName?: string
  driverPhone?: string
  status?: boolean
  remark?: string
  vehicleLicenseNo?: string
  transportPermitNo?: string
  frontPhotoFileId?: number | null
  rearPhotoFileId?: number | null
  wholePhotoFileId?: number | null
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
  driverId?: number | null
  driverName?: string
  driverPhone?: string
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
  driverId?: number | null
  status?: boolean
  remark?: string | null
  frontPhotoFileId?: number | null
  rearPhotoFileId?: number | null
  wholePhotoFileId?: number | null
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

/* ------------------------------ 司机 ------------------------------ */

export interface DriverVO {
  id: number
  driverName: string
  driverPhone: string
  deptId: number
  deptName?: string
  usageScope: number
  usageScopeText?: string
  scopeDeptIds?: number[]
  idCardNo?: string
  licenseExpiryDate?: string | null
  vehicleClass?: string
  idCardFrontFileId?: number | null
  idCardBackFileId?: number | null
  licenseFrontFileId?: number | null
  licenseBackFileId?: number | null
  status?: boolean
  createTime?: string
  updateByName?: string
  updateTime?: string
  files?: VehicleFileInfo[]
}

export interface DriverSavePayload {
  driverName: string
  driverPhone: string
  deptId: number
  usageScope: number
  scopeDeptIds?: number[]
  idCardNo?: string | null
  idCardFrontFileId?: number | null
  idCardBackFileId?: number | null
  licenseFrontFileId?: number | null
  licenseBackFileId?: number | null
  licenseExpiryDate?: string | null
  vehicleClass?: string | null
  status?: boolean
}

export interface DriverFormOptions {
  usageScopes: DictOption[]
  vehicleClasses: string[]
  depts: DeptOption[]
}

