/** 公司级重泡比：线路未配置时按运单所属公司取值 */
export interface CompanyRatioRow {
  companyDeptId: number
  companyName: string
  /** 公司配置值；null 表示未配置 */
  volumeWeightRatio: number | null
  /** 生效值：公司值>0 用公司值，否则平台兜底 */
  effectiveRatio: number
  /** 当前账号是否可改该公司 */
  editable: boolean
}

export interface CompanyRatioInfo {
  /** 平台兜底值（sys_config.fee.volume_weight_ratio） */
  platformRatio: number
  /** HQ=总部视角；COMPANY=分公司视角 */
  scopeType: 'HQ' | 'COMPANY'
  companyId: number | null
  companies: CompanyRatioRow[]
}
