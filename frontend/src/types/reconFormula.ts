/** 对账公式：1=结算公式（系统内置只读） 2=落货分成公式（可配置） */
export type ReconFormulaType = 1 | 2

/** 变量适用范围：1=仅结算公式 2=仅落货分成公式 3=共用 */
export type ReconFormulaScope = 1 | 2 | 3

export interface ReconFormulaVariable {
  token: string
  label: string
  /** 展示编码：费用项为 fee_code（如 FEE0012 / RCP01），运单字段为 token 本身 */
  code: string
  /** 统一展示名：名称(编码)，如 到站付运输费(FEE0012) */
  display: string
  scope: ReconFormulaScope
  /** 是否金额类：可作为落货分成公式的基数变量 */
  amount: boolean
  /** 取数来源说明 */
  source: string
}

/** 公式行：两类公式共用；editable=false 表示内置只读 */
export interface ReconFormula {
  id: number
  formulaType: ReconFormulaType
  settleMode: number
  formulaName: string
  expression: string
  baseVar: string
  description?: string
  isBuiltin: boolean
  isDefault: boolean
  /** 1=启用 0=停用 */
  status: number
  version: number
  editable: boolean
  /** 被多少个网点引用（sys_dept.landing_share_formula_id） */
  referencedDeptCount: number
  /** 依赖该默认公式的按比例网点数（留空跟随默认的也算）；非默认公式为 null */
  dependentDeptCount?: number | null
  createByName?: string
  updateByName?: string
  createTime?: string
  updateTime?: string
}

/** 财务配置「对账公式」整页数据 */
export interface ReconFormulaCatalog {
  settleFormula: ReconFormula | null
  shareFormulas: ReconFormula[]
  variables: ReconFormulaVariable[]
  /** 结算公式可用变量：用于只读结算公式的可读化渲染 */
  settleVariables: ReconFormulaVariable[]
}

export interface ReconFormulaSavePayload {
  formulaName: string
  expression: string
  baseVar: string
  description?: string
  isDefault?: boolean
  /** 乐观锁：编辑时必传当前版本 */
  version?: number
}

export interface ReconFormulaTrialPayload {
  formulaType?: ReconFormulaType
  formulaId?: number
  expression?: string
  /** 结算比例(%)，落货分成公式里的 RATIO */
  ratio?: number
  waybillId?: number
  variables?: Record<string, number>
}

export interface ReconFormulaTrialLine {
  token: string
  label: string
  /** 展示编码：费用项为 fee_code，运单字段为 token 本身 */
  code: string
  /** 统一展示名：名称(编码) */
  display: string
  value: number
}

export interface ReconFormulaTrial {
  formulaType: ReconFormulaType
  expression: string
  baseVar?: string
  ratio?: number
  result: number
  waybillId?: number
  waybillNo?: string
  variables: ReconFormulaTrialLine[]
}

/** 变更类型：1新增 2编辑 3设为默认 4停用 5启用 6回滚 7删除 */
export type ReconFormulaChangeType = 1 | 2 | 3 | 4 | 5 | 6 | 7

export interface ReconFormulaHistory {
  id: number
  formulaId: number
  version: number
  formulaName: string
  expression: string
  baseVar: string
  description?: string
  isDefault: boolean
  status: number
  changeType: ReconFormulaChangeType
  changeTypeName: string
  changeByName?: string
  changeTime?: string
  changeRemark?: string
}
