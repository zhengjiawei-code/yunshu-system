import request from '@/utils/request'
import type {
  GrossFormula,
  GrossFormulaRollbackPayload,
  GrossFormulaSavePayload,
  GrossFormulaTrial
} from '@/types/transport'

/** 读取运单毛利公式 + 候选变量 + 变更历史（#38） */
export function getGrossFormula() {
  return request<GrossFormula>({ url: '/v1/system/config/gross-formula', method: 'get' })
}

/** 保存运单毛利公式（#39）：版本自增，history 保留 20 版 */
export function saveGrossFormula(data: GrossFormulaSavePayload) {
  return request<GrossFormula>({
    url: '/v1/system/config/gross-formula',
    method: 'put',
    data
  })
}

/** 回滚到历史版本：以目标版本公式生成新版本 */
export function rollbackGrossFormula(data: GrossFormulaRollbackPayload) {
  return request<GrossFormula>({
    url: '/v1/system/config/gross-formula/rollback',
    method: 'post',
    data
  })
}

/** 单票试算（#40，不落库） */
export function trialGrossFormula(data: {
  formula?: GrossFormulaSavePayload
  tripWaybillId?: number
  waybillId?: number
  tripId?: number
}) {
  return request<GrossFormulaTrial>({
    url: '/v1/system/config/gross-formula/trial',
    method: 'post',
    data
  })
}
