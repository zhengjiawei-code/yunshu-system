import request from '@/utils/request'
import type {
  FeeTypeCatalogItem,
  FeeTypeCreatePayload,
  FeeTypePage,
  FeeTypeUpdatePayload
} from '@/types/transport'

/** 费用类型统一列表（#26）：收入 4 项只读虚拟行 + sys_fee_type 配置行 */
export function getFeeTypePage(params: Record<string, unknown>) {
  return request<FeeTypePage>({ url: '/v1/system/fee-type/page', method: 'get', params })
}

/** 未配置的费用项目录（#27） */
export function getFeeTypeCatalog(feeCategory?: number) {
  return request<FeeTypeCatalogItem[]>({
    url: '/v1/system/fee-type/catalog',
    method: 'get',
    params: { feeCategory }
  })
}

/** 新增费用类型（#28）：编码服务端生成 */
export function createFeeType(data: FeeTypeCreatePayload) {
  return request<{ id: number; feeCode: string }>({
    url: '/v1/system/fee-type',
    method: 'post',
    data
  })
}

/** 编辑费用类型（#29）：名称/编码/类型不可改 */
export function updateFeeType(id: number, data: FeeTypeUpdatePayload) {
  return request<void>({ url: `/v1/system/fee-type/${id}`, method: 'put', data })
}

/** 启用/停用（#30，仅自定义项） */
export function changeFeeTypeStatus(id: number, enabled: boolean) {
  return request<void>({
    url: `/v1/system/fee-type/${id}/status`,
    method: 'put',
    data: { enabled }
  })
}

/** 删除费用类型（仅自定义项） */
export function deleteFeeType(id: number) {
  return request<void>({ url: `/v1/system/fee-type/${id}`, method: 'delete' })
}
