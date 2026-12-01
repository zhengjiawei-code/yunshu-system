import request from '@/utils/request'
import type { CompanyRatioInfo } from '@/types/volumeRatio'

/** 公司级重泡比列表：总部看全部公司，分公司仅本公司 */
export function getCompanyRatios() {
  return request<CompanyRatioInfo>({
    url: '/v1/system/config/volume-weight-ratio/companies',
    method: 'get'
  })
}

/** 保存单个公司重泡比（分公司只能改本公司） */
export function saveCompanyRatio(data: { companyDeptId: number; volumeWeightRatio: number }) {
  return request<CompanyRatioInfo>({
    url: '/v1/system/config/volume-weight-ratio/company',
    method: 'put',
    data
  })
}

/** 总部批量保存公司重泡比 */
export function saveCompanyRatios(rows: Array<{ companyDeptId: number; volumeWeightRatio: number }>) {
  return request<CompanyRatioInfo>({
    url: '/v1/system/config/volume-weight-ratio/companies',
    method: 'put',
    data: { rows }
  })
}
