import request from '@/utils/request'
import type {
  ReconFormula,
  ReconFormulaCatalog,
  ReconFormulaHistory,
  ReconFormulaSavePayload,
  ReconFormulaTrial,
  ReconFormulaTrialPayload,
  ReconFormulaVariable
} from '@/types/reconFormula'

/** 财务配置 · 对账公式整页：结算公式 + 落货分成列表 + 变量字典 */
export function getReconFormulaCatalog() {
  return request<ReconFormulaCatalog>({
    url: '/v1/system/config/recon-formula',
    method: 'get'
  })
}

/** 公式列表（formulaType=2 落货分成，1 结算公式） */
export function listReconFormulas(formulaType?: number) {
  return request<ReconFormula[]>({
    url: '/v1/system/config/recon-formula/list',
    method: 'get',
    params: { formulaType }
  })
}

/** 变量字典：默认 2（落货分成公式） */
export function getReconFormulaVariables(formulaType = 2) {
  return request<ReconFormulaVariable[]>({
    url: '/v1/system/config/recon-formula/variables',
    method: 'get',
    params: { formulaType }
  })
}

export function createReconFormula(data: ReconFormulaSavePayload) {
  return request<ReconFormula>({
    url: '/v1/system/config/recon-formula',
    method: 'post',
    data
  })
}

export function updateReconFormula(id: number, data: ReconFormulaSavePayload) {
  return request<ReconFormula>({
    url: `/v1/system/config/recon-formula/${id}`,
    method: 'put',
    data
  })
}

/** 设为默认：同 formula_type 全公司唯一 */
export function setDefaultReconFormula(id: number) {
  return request<ReconFormula>({
    url: `/v1/system/config/recon-formula/${id}/default`,
    method: 'post'
  })
}

export function updateReconFormulaStatus(id: number, status: number) {
  return request<ReconFormula>({
    url: `/v1/system/config/recon-formula/${id}/status`,
    method: 'post',
    data: { status }
  })
}

/** 删除：被网点引用时后端返回 409 */
export function deleteReconFormula(id: number) {
  return request<void>({
    url: `/v1/system/config/recon-formula/${id}`,
    method: 'delete'
  })
}

export function getReconFormulaHistory(id: number) {
  return request<ReconFormulaHistory[]>({
    url: `/v1/system/config/recon-formula/${id}/history`,
    method: 'get'
  })
}

/** 回滚到历史版本：以快照生成新版本，不覆盖历史 */
export function rollbackReconFormula(id: number, data: { targetVersion: number; version?: number }) {
  return request<ReconFormula>({
    url: `/v1/system/config/recon-formula/${id}/rollback`,
    method: 'post',
    data
  })
}

/** 试算（不落库），允许草稿表达式 */
export function trialReconFormula(data: ReconFormulaTrialPayload) {
  return request<ReconFormulaTrial>({
    url: '/v1/system/config/recon-formula/trial',
    method: 'post',
    data
  })
}
